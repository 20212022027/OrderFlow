
# Stage 1: Build the application

FROM eclipse-temurin:21-jdk AS builder

WORKDIR /workspace

COPY . .

RUN sed -i 's/\r$//' gradlew \
    && chmod +x gradlew

RUN ./gradlew installDist --no-daemon

RUN mkdir -p /distribution \
    && cp -a build/install/*/. /distribution/


# Stage 2: Run the application

FROM eclipse-temurin:21-jre

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

RUN groupadd --system orderflow \
    && useradd --system \
        --gid orderflow \
        --no-create-home orderflow

COPY --from=builder --chown=orderflow:orderflow \
    /distribution/ /app/

USER orderflow

EXPOSE 8080

ENTRYPOINT ["java", "-cp", "/app/lib/*", "com.orderflow.MainKt"]
