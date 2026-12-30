# syntax=docker/dockerfile:1

# One parameterised backend image: pass SERVICE and SERVICE_PORT as build args.
ARG MAVEN_IMAGE=maven:3.9.12-eclipse-temurin-21-noble
ARG JRE_IMAGE=eclipse-temurin:21.0.9_10-jre-noble

# Stage 1: resolve Maven dependencies from the poms and wrapper only.
FROM ${MAVEN_IMAGE} AS deps
ARG SERVICE
WORKDIR /workspace

COPY pom.xml ./
COPY auth-service/pom.xml auth-service/pom.xml
COPY recipe-service/pom.xml recipe-service/pom.xml
COPY interaction-service/pom.xml interaction-service/pom.xml
COPY .mvn/ .mvn/
COPY mvnw ./

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -pl "${SERVICE}" -am dependency:go-offline

# Stage 2: compile and package only the requested module, without tests.
FROM deps AS build
ARG SERVICE
COPY "${SERVICE}/src" "${SERVICE}/src"
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -pl "${SERVICE}" -am -Dmaven.test.skip=true package \
    && cp "${SERVICE}/target/${SERVICE}-"*.jar /workspace/app.jar

# Stage 3: extract the Spring Boot layered jar into ordered layers.
FROM ${JRE_IMAGE} AS layers
WORKDIR /workspace
COPY --from=build /workspace/app.jar /workspace/app.jar
RUN java -Djarmode=tools -jar /workspace/app.jar extract --layers --destination /workspace/extracted

# Final stage: minimal JRE runtime, non-root user, layered application.
FROM ${JRE_IMAGE} AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 recipehub \
    && useradd --uid 10001 --gid recipehub --home-dir /app --shell /usr/sbin/nologin recipehub

WORKDIR /app

# Least frequently changed layers first; only application changes per code edit.
COPY --link --from=layers --chown=10001:10001 /workspace/extracted/dependencies/ ./
COPY --link --from=layers --chown=10001:10001 /workspace/extracted/spring-boot-loader/ ./
COPY --link --from=layers --chown=10001:10001 /workspace/extracted/snapshot-dependencies/ ./
COPY --link --from=layers --chown=10001:10001 /workspace/extracted/application/ ./

ARG SERVICE_PORT=8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError" \
    HEALTHCHECK_PORT=${SERVICE_PORT}

USER recipehub
EXPOSE ${SERVICE_PORT}

HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=12 \
    CMD curl -fsS "http://127.0.0.1:${HEALTHCHECK_PORT}/actuator/health" || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
