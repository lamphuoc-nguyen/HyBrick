# syntax=docker/dockerfile:1

# ---- build stage -------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Resolve dependencies first so that source-only changes reuse the cached layer.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q clean package -DskipTests

# ---- runtime stage -----------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# The Docker CLI is used to reload nginx inside the reverse proxy container.
# cloudflared provides the public tunnel feature.
ARG CLOUDFLARED_VERSION=2024.12.2
RUN apk add --no-cache docker-cli wget ca-certificates \
    && mkdir -p /var/run/docker.sock /app/data

RUN wget -q -O /usr/local/bin/cloudflared \
       "https://github.com/cloudflare/cloudflared/releases/download/${CLOUDFLARED_VERSION}/cloudflared-linux-amd64" \
    && chmod +x /usr/local/bin/cloudflared \
    || echo "warning: cloudflared could not be downloaded; the tunnel feature will be unavailable"

VOLUME ["/app/data"]

COPY --from=build /build/target/hybrick-control-plane.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
