package com.kahen.pingpong.acceptance

import spock.lang.Specification
import spock.lang.TempDir

import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class NativeProcessAcceptanceIT extends Specification {

    private static final int PING_PROCESS_COUNT = 3
    private static final Duration STARTUP_TIMEOUT = Duration.ofSeconds(25)
    private static final Duration OBSERVATION_TIME = Duration.ofSeconds(7)
    private static final Pattern ATTEMPT_PATTERN = Pattern.compile(
            /window=(\d+) event=ping_attempt .*outcome=([A-Z_]+) permit=(\d+)\/(\d+) /)
    private static final Pattern PONG_REQUEST_PATTERN = Pattern.compile(
            /window=(\d+) event=pong_request outcome=([A-Z_]+) /)

    @TempDir
    Path tempDir

    private final List<Process> processes = []

    def cleanup() {
        processes.reverseEach { stop(it) }
    }

    def "separate Ping JVMs enforce the shared outbound limit and expose all required outcomes"() {
        given:
        Path root = Path.of(System.getProperty("project.root")).toAbsolutePath().normalize()
        Path pongJar = root.resolve("pong-service/target/pong-service.jar")
        Path pingJar = root.resolve("ping-service/target/ping-service.jar")
        assert Files.isRegularFile(pongJar)
        assert Files.isRegularFile(pingJar)

        int pongPort = freePort()
        Path pongConsoleLog = tempDir.resolve("pong-console.log")
        Process pong = startJava(pongJar, pongConsoleLog,
                "--server.port=${pongPort}")
        awaitHealth(pong, pongPort, pongConsoleLog)

        Path sharedState = tempDir.resolve("shared/rate-limit.state")
        assert sharedState.absolute
        def pingProcesses = (1..PING_PROCESS_COUNT).collect { index ->
            String instanceId = "ping-${index}"
            int port = freePort()
            Path consoleLog = tempDir.resolve("ping-${index}-console.log")
            Path instanceLog = tempDir.resolve("ping-${index}.log")
            Process process = startJava(pingJar, consoleLog,
                    "--server.port=${port}",
                    "--ping.instance-id=${instanceId}",
                    "--ping.pong-base-url=http://127.0.0.1:${pongPort}",
                    "--ping.rate-limit.state-file=${sharedState}",
                    "--ping.scheduler-offset=100ms",
                    "--logging.file.name=${instanceLog}")
            [process: process, instanceId: instanceId, port: port,
             consoleLog: consoleLog, instanceLog: instanceLog]
        }
        pingProcesses.each { awaitHealth(it.process as Process, it.port as int, it.consoleLog as Path) }

        when:
        long observationStart = Instant.now().epochSecond + 1
        Thread.sleep(OBSERVATION_TIME.toMillis())
        long observationEnd = Instant.now().epochSecond - 1
        def attempts = pingProcesses.collectMany { parseAttempts(it.instanceLog as Path) }
        def pongRequests = parsePongRequests(pongConsoleLog)
        def stableWindows = (observationStart..observationEnd).toList()
        def stableAttempts = attempts.findAll { it.window in stableWindows }
        def stablePongRequests = pongRequests.findAll { it.window in stableWindows }

        then:
        processes*.pid().toSet().size() == PING_PROCESS_COUNT + 1
        pingProcesses.every { entry ->
            Path instanceLog = entry.instanceLog as Path
            Files.isRegularFile(instanceLog)
                    && Files.size(instanceLog) > 0
                    && Files.readString(instanceLog).contains("instance=${entry.instanceId}")
        }
        stableWindows.size() >= 3
        stableWindows.every { window -> stableAttempts.count { it.window == window } == PING_PROCESS_COUNT }
        stableWindows.every { window ->
            stableAttempts.count { it.window == window && it.outcome != "LOCAL_RATE_LIMITED" } == 2
        }
        stableWindows.every { window ->
            stableAttempts.count { it.window == window && it.outcome == "PONG_RESPONDED" } == 1
        }
        stableWindows.every { window ->
            stableAttempts.count { it.window == window && it.outcome == "PONG_THROTTLED" } == 1
        }
        stableWindows.every { window ->
            stableAttempts.count { it.window == window && it.outcome == "LOCAL_RATE_LIMITED" } == 1
        }
        stableWindows.every { window ->
            stableAttempts.findAll { it.window == window }*.permitLimit.toSet() == ([2] as Set)
        }
        stableWindows.every { window ->
            stableAttempts.findAll { it.window == window }*.usedPermits.sort() == [1, 2, 2]
        }
        stableWindows.every { window ->
            stableAttempts.findAll { it.window == window && it.outcome != "LOCAL_RATE_LIMITED" }
                    *.usedPermits.toSet() == ([1, 2] as Set)
        }
        stableWindows.every { window -> stablePongRequests.count { it.window == window } == 2 }
        stableWindows.every { window ->
            stablePongRequests.count { it.window == window && it.outcome == "RESPONDED" } == 1
        }
        stableWindows.every { window ->
            stablePongRequests.count { it.window == window && it.outcome == "THROTTLED" } == 1
        }
        stableAttempts*.outcome.toSet().containsAll([
                "PONG_RESPONDED", "LOCAL_RATE_LIMITED", "PONG_THROTTLED"
        ])
        !stableAttempts*.outcome.contains("LOCAL_LIMITER_ERROR")
        !stableAttempts*.outcome.contains("FAILED")
    }

    private Process startJava(Path jar, Path consoleLog, String... arguments) {
        Files.createDirectories(consoleLog.parent)
        def command = [javaExecutable(), "-jar", jar.toString(), *arguments]
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(consoleLog.toFile())
                .start()
        processes << process
        process
    }

    private static void awaitHealth(Process process, int port, Path log) {
        def client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build()
        def request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:${port}/actuator/health"))
                .timeout(Duration.ofSeconds(1))
                .GET()
                .build()
        long deadline = System.nanoTime() + STARTUP_TIMEOUT.toNanos()
        Throwable lastFailure = null
        while (System.nanoTime() < deadline) {
            if (!process.isAlive()) {
                throw new AssertionError("JVM exited before becoming healthy with code ${process.exitValue()}: "
                        + logTail(log))
            }
            try {
                def response = client.send(request, HttpResponse.BodyHandlers.discarding())
                if (response.statusCode() == 200) {
                    return
                }
            } catch (IOException | InterruptedException exception) {
                lastFailure = exception
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw exception
                }
            }
            Thread.sleep(100)
        }
        throw new AssertionError("Service on port ${port} did not become healthy: ${logTail(log)}", lastFailure)
    }

    private static List<Map<String, Object>> parseAttempts(Path log) {
        Files.readAllLines(log).collectMany { line ->
            def matcher = ATTEMPT_PATTERN.matcher(line)
            matcher.find()
                    ? [[window: matcher.group(1) as long, outcome: matcher.group(2),
                        usedPermits: matcher.group(3) as int, permitLimit: matcher.group(4) as int]]
                    : []
        }
    }

    private static List<Map<String, Object>> parsePongRequests(Path log) {
        Files.readAllLines(log).collectMany { line ->
            def matcher = PONG_REQUEST_PATTERN.matcher(line)
            matcher.find()
                    ? [[window: matcher.group(1) as long, outcome: matcher.group(2)]]
                    : []
        }
    }

    private static String logTail(Path log) {
        if (!Files.exists(log)) {
            return "log-not-created"
        }
        def lines = Files.readAllLines(log)
        lines.drop(Math.max(0, lines.size() - 20)).join(System.lineSeparator())
    }

    private static int freePort() {
        new ServerSocket(0).withCloseable { it.localPort }
    }

    private static String javaExecutable() {
        Path.of(System.getProperty("java.home"), "bin", "java").toString()
    }

    private static void stop(Process process) {
        if (!process.isAlive()) {
            return
        }
        process.destroy()
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
        }
    }
}
