# syntax=docker/dockerfile:1
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn -B -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN groupadd --system appgroup && useradd --system --gid appgroup appuser
COPY --from=build /app/target/bharatair-backend-*.jar app.jar
RUN mkdir -p /app/data && chown -R appuser:appgroup /app

ENV BHARATAIR_H2_PATH=/app/data/bharatair_db \
    BHARATAIR_SEED_IF_EMPTY=true

USER appuser
EXPOSE 8000

ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS:--XX:MaxRAMPercentage=75.0} -Dserver.port=${PORT:-8000} -jar app.jar"]
