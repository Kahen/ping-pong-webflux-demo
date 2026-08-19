package com.kahen.pingpong.ping.ratelimit;

import com.kahen.pingpong.ping.constant.RateLimitConstants;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public final class FileLockRateLimiter implements RateLimiter {

    private static final ConcurrentHashMap<Path, ReentrantLock> PROCESS_LOCKS = new ConcurrentHashMap<>();

    private final Path stateFile;
    private final int limit;
    private final Clock clock;
    private final ReentrantLock processLock;

    public FileLockRateLimiter(Path stateFile, int limit, Clock clock) {
        this.stateFile = Objects.requireNonNull(stateFile, RateLimitConstants.STATE_FILE_REQUIRED)
                .toAbsolutePath().normalize();
        this.clock = Objects.requireNonNull(clock, RateLimitConstants.CLOCK_REQUIRED);
        if (limit < 1) {
            throw new IllegalArgumentException(RateLimitConstants.LIMIT_POSITIVE);
        }
        this.limit = limit;
        this.processLock = PROCESS_LOCKS.computeIfAbsent(this.stateFile, ignored -> new ReentrantLock(true));
    }

    @Override
    public PermitDecision tryAcquire() {
        processLock.lock();
        try {
            Files.createDirectories(stateFile.getParent());
            boolean newlyCreated = createStateFileIfMissing();
            try (FileChannel channel = FileChannel.open(stateFile,
                    StandardOpenOption.READ, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                return updateLocked(channel, clock.instant().getEpochSecond(), newlyCreated);
            }
        } catch (OverlappingFileLockException exception) {
            throw new LimiterException(RateLimitConstants.OVERLAPPING_LOCK, exception);
        } catch (IOException exception) {
            throw new LimiterException(RateLimitConstants.STATE_IO_FAILED, exception);
        } finally {
            processLock.unlock();
        }
    }

    private boolean createStateFileIfMissing() throws IOException {
        try {
            Files.createFile(stateFile);
            return true;
        } catch (FileAlreadyExistsException ignored) {
            return false;
        }
    }

    private PermitDecision updateLocked(FileChannel channel, long now,
                                        boolean newlyCreated) throws IOException {
        WindowState current = readState(channel);
        if (current == null) {
            if (!newlyCreated) {
                throw new LimiterException(RateLimitConstants.EMPTY_EXISTING_STATE);
            }
            return persistAllowed(channel, now, 1);
        }
        if (now > current.epochSecond()) {
            return persistAllowed(channel, now, 1);
        }
        if (now < current.epochSecond()) {
            throw new LimiterException(RateLimitConstants.CLOCK_ROLLBACK);
        }
        if (current.usedPermits() >= limit) {
            return PermitDecision.denied(now, current.usedPermits(), limit);
        }
        return persistAllowed(channel, now, current.usedPermits() + 1);
    }

    private PermitDecision persistAllowed(FileChannel channel, long now, int usedPermits) throws IOException {
        writeState(channel, new WindowState(now, usedPermits));
        return PermitDecision.allowed(now, usedPermits, limit);
    }

    private WindowState readState(FileChannel channel) throws IOException {
        long size = channel.size();
        if (size == 0) {
            return null;
        }
        if (size > RateLimitConstants.MAXIMUM_STATE_BYTES) {
            throw new LimiterException(RateLimitConstants.STATE_TOO_LARGE);
        }

        ByteBuffer buffer = channel.map(FileChannel.MapMode.READ_ONLY, 0, size);
        String raw = StandardCharsets.UTF_8.decode(buffer).toString().trim();
        String[] parts = raw.split(RateLimitConstants.FIELD_SEPARATOR_PATTERN, -1);
        if (parts.length != RateLimitConstants.EXPECTED_FIELD_COUNT
                || !RateLimitConstants.FORMAT_VERSION.equals(parts[0])) {
            throw new LimiterException(RateLimitConstants.UNSUPPORTED_FORMAT);
        }

        try {
            long epochSecond = Long.parseLong(parts[1]);
            int usedPermits = Integer.parseInt(parts[2]);
            if (usedPermits < 1 || usedPermits > limit) {
                throw new LimiterException(RateLimitConstants.INVALID_PERMIT_COUNT);
            }
            return new WindowState(epochSecond, usedPermits);
        } catch (NumberFormatException exception) {
            throw new LimiterException(RateLimitConstants.NON_NUMERIC_VALUES, exception);
        }
    }

    private static void writeState(FileChannel channel, WindowState state) throws IOException {
        byte[] bytes = (RateLimitConstants.FORMAT_VERSION
                + RateLimitConstants.FIELD_SEPARATOR + state.epochSecond()
                + RateLimitConstants.FIELD_SEPARATOR + state.usedPermits()
                + RateLimitConstants.RECORD_TERMINATOR)
                .getBytes(StandardCharsets.UTF_8);
        channel.truncate(0);
        channel.position(0);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
        channel.force(true);
    }

    private record WindowState(long epochSecond, int usedPermits) {
    }
}
