FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress package

FROM eclipse-temurin:21-jdk-alpine AS runtime
WORKDIR /app
RUN addgroup -S -g 1001 sandbox \
    && adduser -S -u 1001 -G sandbox -h /tmp sandbox \
    && mkdir -p /work \
    && chown 1001:1001 /work
COPY --from=build /build/target/sandbox-worker-1.0.0.jar /app/worker.jar
USER 1001:1001
ENV WORKER_PORT=8090 \
    WORKER_WORK_DIR=/work \
    WORKER_MAX_CONCURRENCY=4 \
    WORKER_COMPILE_TIMEOUT_SECONDS=5 \
    WORKER_EXEC_TIMEOUT_SECONDS=5 \
    WORKER_MAX_OUTPUT_BYTES=65536
EXPOSE 8090
HEALTHCHECK --interval=15s --timeout=3s --start-period=10s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8090/health || exit 1
ENTRYPOINT ["java", "-Xmx192m", "-XX:+UseSerialGC", "-jar", "/app/worker.jar"]
