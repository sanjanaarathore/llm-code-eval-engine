FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S -g 1001 evalengine \
    && adduser -S -u 1001 -G evalengine evalengine
COPY --from=build /build/target/llm-code-eval-engine-1.0.0.jar /app/engine.jar
USER 1001:1001
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=25s --retries=4 \
    CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-Xmx512m", "-jar", "/app/engine.jar"]
