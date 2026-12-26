# syntax=docker/dockerfile:1

# ---- build stage -------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Resolve dependencies first so that source-only changes reuse the cached layer.
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline

# Tests run in CI, not in the image build: copy only the main sources and skip
# test compilation entirely (-DskipTests would still compile them).
COPY src/main ./src/main
RUN mvn -B -q clean package -Dmaven.test.skip=true

# ---- runtime stage -----------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# git          : clone GIT_REPO projects before building them.
# docker-cli   : drive the optional nginx container (docker exec ... nginx -s reload).
# cloudflared  : public tunnel feature.
ARG CLOUDFLARED_VERSION=2024.12.2
ARG TARGETARCH=amd64
RUN apk add --no-cache git docker-cli wget ca-certificates \
    && wget -q -O /usr/local/bin/cloudflared \
       "https://github.com/cloudflare/cloudflared/releases/download/${CLOUDFLARED_VERSION}/cloudflared-linux-${TARGETARCH}" \
    && chmod +x /usr/local/bin/cloudflared

# Run as a non-root user. Access to the host Docker socket is granted at runtime
# by adding the socket's group id (DOCKER_GID) with `group_add` in docker-compose.
# The directories below back named volumes; creating them here with the right
# owner makes Docker initialise those volumes writable for this user.
RUN addgroup -S -g 10001 hybrick \
    && adduser -S -D -H -u 10001 -G hybrick hybrick \
    && mkdir -p /app/data /var/cache/hybrick /etc/nginx/conf.d \
    && chown -R hybrick:hybrick /app /var/cache/hybrick /etc/nginx/conf.d

COPY --from=build --chown=hybrick:hybrick /build/target/hybrick-control-plane.jar app.jar

USER hybrick

VOLUME ["/app/data"]
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
