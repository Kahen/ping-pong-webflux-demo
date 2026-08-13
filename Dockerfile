FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY service-contract/pom.xml service-contract/pom.xml
COPY ping-service/pom.xml ping-service/pom.xml
COPY pong-service/pom.xml pong-service/pom.xml
COPY audit-service/pom.xml audit-service/pom.xml
COPY acceptance-tests/pom.xml acceptance-tests/pom.xml
COPY config/ config/
COPY service-contract/src/ service-contract/src/
COPY ping-service/src/ ping-service/src/
COPY pong-service/src/ pong-service/src/
COPY audit-service/src/ audit-service/src/

RUN ./mvnw -B -pl ping-service,pong-service,audit-service -am package \
    -Dmaven.test.skip=true -Djacoco.skip=true

FROM eclipse-temurin:21-jre-jammy AS runtime-base

ARG APP_UID=10001
ARG APP_GID=10001

RUN apt-get update \
    && apt-get install --no-install-recommends --yes curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid "${APP_GID}" app \
    && useradd --uid "${APP_UID}" --gid app --create-home --shell /usr/sbin/nologin app

WORKDIR /app
USER app:app
EXPOSE 8080

FROM runtime-base AS ping-runtime
COPY --from=build --chown=app:app /workspace/ping-service/target/ping-service.jar /app/application.jar
ENTRYPOINT ["java", "-jar", "/app/application.jar"]

FROM runtime-base AS pong-runtime
COPY --from=build --chown=app:app /workspace/pong-service/target/pong-service.jar /app/application.jar
ENTRYPOINT ["java", "-jar", "/app/application.jar"]

FROM runtime-base AS audit-runtime
COPY --from=build --chown=app:app /workspace/audit-service/target/audit-service.jar /app/application.jar
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
