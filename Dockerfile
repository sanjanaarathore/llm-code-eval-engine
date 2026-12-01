FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress package

FROM eclipse-temurin:21-jdk-alpine AS runtime
WORKDIR /app
RUN addgroup -S evalengine && adduser -S -G evalengine evalengine
COPY --from=build /build/target/llm-code-eval-engine-0.0.1-SNAPSHOT.jar /app/engine.jar
USER evalengine
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/engine.jar"]
