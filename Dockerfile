# Temurin offers Java 17 on Alpine only for amd64, and this image also has to run on ARM servers.
# The result is the same for every architecture, so this runs on the one of the computer that builds.
FROM --platform=$BUILDPLATFORM eclipse-temurin:17-jdk-noble@sha256:e1023fefc4dc08fe5d48911edd23a43534c131cd06565857761a6485c59066c4 AS build
WORKDIR /workspace
COPY gradlew build.gradle.kts settings.gradle.kts gradle.properties gradle.lockfile buildscript-gradle.lockfile ./
COPY gradle gradle
COPY src/main src/main
# Only a release has it.
ARG VERSION
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon --quiet bootJar ${VERSION:+"-Pversion=$VERSION"}
RUN java -Djarmode=tools -jar build/libs/*.jar extract --layers --application-filename guardian-server.jar --destination /extracted

# No RUN below, because that would need emulation for the other architecture.
FROM eclipse-temurin:17-jre-noble@sha256:f6a19c1962bad247c71c7a265ea3bd4798a09791fd09b5b43ef91cca6c70902e
LABEL org.opencontainers.image.title="guardian-server" \
      org.opencontainers.image.description="Control plane of Guardian" \
      org.opencontainers.image.source="https://github.com/Prottay-Ray/guardian-server" \
      org.opencontainers.image.licenses="Apache-2.0"
WORKDIR /app
# The libraries change less often than the application, so an update downloads only the last layer.
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
# A number, so that Kubernetes can check that it is not root.
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=3 \
  CMD ["wget", "--quiet", "--spider", "http://127.0.0.1:8080/actuator/health/readiness"]
# After running out of memory, a restart is safer than carrying on. JAVA_TOOL_OPTIONS adds further options.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "guardian-server.jar"]
