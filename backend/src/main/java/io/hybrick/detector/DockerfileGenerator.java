package io.hybrick.detector;

import io.hybrick.project.ProjectLanguage;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Generates a starter Dockerfile for a detected language.
 *
 * <p>The generated files are deliberately simple and conventional: they install dependencies in a
 * separate layer from the application source so that Docker's layer cache stays effective across
 * code-only changes. Users are expected to edit the generated file or ship their own.
 */
@Component
public class DockerfileGenerator {

    /** Placeholder replaced by the container port in every template. */
    private static final String PORT_PLACEHOLDER = "{port}";

    private static final Map<ProjectLanguage, String> TEMPLATES = Map.of(
            ProjectLanguage.NODE, """
                    # syntax=docker/dockerfile:1
                    FROM node:22-alpine AS builder
                    WORKDIR /app
                    COPY package*.json ./
                    RUN npm ci || npm install
                    COPY . .
                    RUN npm run build || true

                    FROM node:22-alpine
                    WORKDIR /app
                    ENV NODE_ENV=production
                    COPY --from=builder /app/node_modules ./node_modules
                    COPY --from=builder /app/package.json ./
                    COPY --from=builder /app/dist ./dist
                    COPY --from=builder /app/server.js ./
                    EXPOSE {port}
                    CMD ["node", "server.js"]
                    """,
            ProjectLanguage.PYTHON, """
                    # syntax=docker/dockerfile:1
                    FROM python:3.12-slim
                    WORKDIR /app
                    ENV PYTHONUNBUFFERED=1 \\
                        PIP_NO_CACHE_DIR=1
                    COPY requirements.txt ./
                    RUN pip install --no-cache-dir -r requirements.txt
                    COPY . .
                    EXPOSE {port}
                    CMD ["python", "-m", "uvicorn", "main:app", "--host", "0.0.0.0", "--port", "{port}"]
                    """,
            ProjectLanguage.GO, """
                    # syntax=docker/dockerfile:1
                    FROM golang:1.23-alpine AS builder
                    WORKDIR /src
                    COPY go.mod go.sum ./
                    RUN go mod download
                    COPY . .
                    RUN CGO_ENABLED=0 GOOS=linux go build -o /out/app .

                    FROM gcr.io/distroless/static-debian12
                    WORKDIR /app
                    COPY --from=builder /out/app ./app
                    EXPOSE {port}
                    CMD ["/app/app"]
                    """,
            ProjectLanguage.JAVA, """
                    # syntax=docker/dockerfile:1
                    FROM maven:3.9-eclipse-temurin-21 AS builder
                    WORKDIR /src
                    COPY pom.xml ./
                    RUN mvn -B -q dependency:go-offline
                    COPY . .
                    RUN mvn -B -q package -DskipTests

                    FROM eclipse-temurin:21-jre
                    WORKDIR /app
                    COPY --from=builder /src/target/*.jar app.jar
                    EXPOSE {port}
                    CMD ["java", "-jar", "/app/app.jar"]
                    """,
            ProjectLanguage.RUBY, """
                    # syntax=docker/dockerfile:1
                    FROM ruby:3.3-slim AS builder
                    WORKDIR /app
                    COPY Gemfile Gemfile.lock ./
                    RUN bundle config set --local without 'development test' \\
                        && bundle install

                    FROM ruby:3.3-slim
                    WORKDIR /app
                    COPY --from=builder /usr/local/bundle /usr/local/bundle
                    COPY . .
                    ENV RACK_ENV=production \\
                        BUNDLE_WITHOUT=development:test
                    EXPOSE {port}
                    CMD ["bundle", "exec", "ruby", "app.rb"]
                    """,
            ProjectLanguage.PHP, """
                    # syntax=docker/dockerfile:1
                    FROM composer:2 AS vendor
                    WORKDIR /app
                    COPY composer.json composer.lock ./
                    RUN composer install --no-dev --no-scripts --no-interaction --prefer-dist

                    FROM php:8.3-apache
                    WORKDIR /var/www/html
                    COPY --from=vendor /app/vendor ./vendor
                    COPY . .
                    EXPOSE {port}
                    CMD ["apache2-foreground"]
                    """,
            ProjectLanguage.RUST, """
                    # syntax=docker/dockerfile:1
                    FROM rust:1.83 AS builder
                    WORKDIR /src
                    COPY Cargo.toml Cargo.lock ./
                    RUN mkdir src && echo 'fn main() {}' > src/main.rs \\
                        && cargo build --release \\
                        && rm -rf src
                    COPY . .
                    RUN touch src/main.rs && cargo build --release

                    FROM debian:bookworm-slim
                    WORKDIR /app
                    RUN apt-get update \\
                        && apt-get install -y --no-install-recommends ca-certificates \\
                        && rm -rf /var/lib/apt/lists/*
                    COPY --from=builder /src/target/release/app ./app
                    EXPOSE {port}
                    CMD ["/app/app"]
                    """,
            ProjectLanguage.STATIC, """
                    # syntax=docker/dockerfile:1
                    FROM nginx:1.27-alpine
                    COPY . /usr/share/nginx/html
                    EXPOSE {port}
                    """,
            ProjectLanguage.UNKNOWN, """
                    # HyBrick could not detect the language of this project.
                    # Replace this file with a Dockerfile appropriate for your application.
                    FROM alpine:3.20
                    WORKDIR /app
                    COPY . .
                    EXPOSE {port}
                    CMD ["/bin/sh", "-c", "echo 'No start command configured' && sleep infinity"]
                    """);

    /**
     * Renders a Dockerfile for the given language and port.
     *
     * @param language target language
     * @param port     port the application listens on inside the container
     * @return Dockerfile source
     */
    public String generate(ProjectLanguage language, int port) {
        String template = TEMPLATES.getOrDefault(language, TEMPLATES.get(ProjectLanguage.UNKNOWN));
        return template.replace(PORT_PLACEHOLDER, String.valueOf(port));
    }
}
