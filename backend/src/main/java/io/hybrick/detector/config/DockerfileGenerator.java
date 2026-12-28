package io.hybrick.detector.config;

import io.hybrick.project.config.ProjectLanguage;
import org.springframework.stereotype.Component;

/**
 * Generates a minimal {@code Dockerfile} for a detected project language and container port.
 *
 * <p>Every language produces a non-empty Dockerfile that declares an {@code EXPOSE} directive for
 * the given port. Unknown languages emit a comment noting that the language could not be detected.
 */
@Component
public class DockerfileGenerator {

    /**
     * Generates a Dockerfile for the given language and container port.
     *
     * @param language the detected project language
     * @param port     the HTTP port the application listens on inside the container
     * @return a Dockerfile as a string, never blank
     */
    public String generate(ProjectLanguage language, int port) {
        return switch (language) {
            case NODE -> nodeDockerfile(port);
            case PYTHON -> pythonDockerfile(port);
            case GO -> goDockerfile(port);
            case JAVA -> javaDockerfile(port);
            case RUBY -> rubyDockerfile(port);
            case PHP -> phpDockerfile(port);
            case RUST -> rustDockerfile(port);
            case STATIC -> staticDockerfile(port);
            case UNKNOWN -> unknownDockerfile(port);
        };
    }

    private static String nodeDockerfile(int port) {
        return """
            FROM node:22-alpine
            WORKDIR /app
            COPY package.json package-lock.json ./
            RUN npm ci
            COPY . .
            EXPOSE %d
            CMD ["node", "index.js"]
            """.formatted(port);
    }

    private static String pythonDockerfile(int port) {
        return """
            FROM python:3.12-slim
            WORKDIR /app
            COPY requirements.txt .
            RUN pip install --no-cache-dir -r requirements.txt
            COPY . .
            EXPOSE %d
            CMD ["python", "app.py"]
            """.formatted(port);
    }

    private static String goDockerfile(int port) {
        return """
            FROM golang:1.23-alpine AS builder
            WORKDIR /src
            COPY . .
            RUN go build -o /app .
            FROM alpine:3.21
            COPY --from=builder /app /app
            EXPOSE %d
            CMD ["/app"]
            """.formatted(port);
    }

    private static String javaDockerfile(int port) {
        return """
            FROM maven:3.9-eclipse-temurin-21 AS builder
            WORKDIR /build
            COPY pom.xml .
            RUN mvn -q -DskipTests dependency:go-offline
            COPY src ./src
            RUN mvn -q -DskipTests package
            FROM eclipse-temurin:21-jre-alpine
            WORKDIR /app
            COPY --from=builder /build/target/*.jar /app/app.jar
            EXPOSE %d
            CMD ["java", "-jar", "/app/app.jar"]
            """.formatted(port);
    }

    private static String rubyDockerfile(int port) {
        return """
            FROM ruby:3.3-alpine
            WORKDIR /app
            COPY Gemfile Gemfile.lock ./
            RUN bundle install
            COPY . .
            EXPOSE %d
            CMD ["ruby", "app.rb"]
            """.formatted(port);
    }

    private static String phpDockerfile(int port) {
        return """
            FROM php:8.3-apache
            WORKDIR /var/www/html
            COPY composer.json composer.lock ./
            RUN composer install --no-dev
            COPY . .
            EXPOSE %d
            CMD ["apache2-foreground"]
            """.formatted(port);
    }

    private static String rustDockerfile(int port) {
        return """
            FROM rust:1.78-alpine AS builder
            WORKDIR /src
            COPY Cargo.toml Cargo.lock ./
            RUN cargo build --release
            COPY src ./src
            RUN cargo build --release
            FROM alpine:3.21
            COPY --from=builder /src/target/release/app /app
            EXPOSE %d
            CMD ["/app"]
            """.formatted(port);
    }

    private static String staticDockerfile(int port) {
        return """
            FROM nginx:1.27-alpine
            COPY . /usr/share/nginx/html
            EXPOSE %d
            CMD ["nginx", "-g", "daemon off;"]
            """.formatted(port);
    }

    private static String unknownDockerfile(int port) {
        return """
            FROM alpine:3.21
            # could not detect the language; no buildpack applied
            EXPOSE %d
            CMD ["sh"]
            """.formatted(port);
    }
}
