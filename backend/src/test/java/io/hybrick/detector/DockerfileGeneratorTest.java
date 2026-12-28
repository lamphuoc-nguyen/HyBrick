package io.hybrick.detector;

import static org.assertj.core.api.Assertions.assertThat;

import io.hybrick.detector.config.DockerfileGenerator;
import io.hybrick.project.config.ProjectLanguage;
import org.junit.jupiter.api.Test;

class DockerfileGeneratorTest {

    private final DockerfileGenerator generator = new DockerfileGenerator();

    @Test
    void generatesANodeDockerfileWithTheGivenPort() {
        String dockerfile = generator.generate(ProjectLanguage.NODE, 3000);

        assertThat(dockerfile).contains("FROM node:22-alpine");
        assertThat(dockerfile).contains("EXPOSE 3000");
        assertThat(dockerfile).contains("npm ci");
    }

    @Test
    void generatesAPythonDockerfileWithTheGivenPort() {
        String dockerfile = generator.generate(ProjectLanguage.PYTHON, 8000);

        assertThat(dockerfile).contains("FROM python:3.12-slim");
        assertThat(dockerfile).contains("EXPOSE 8000");
        assertThat(dockerfile).contains("pip install");
    }

    @Test
    void generatesAMultiStageGoDockerfile() {
        String dockerfile = generator.generate(ProjectLanguage.GO, 8080);

        assertThat(dockerfile).contains("FROM golang:1.23-alpine AS builder");
        assertThat(dockerfile).contains("go build");
        assertThat(dockerfile).contains("EXPOSE 8080");
    }

    @Test
    void generatesAJavaDockerfile() {
        String dockerfile = generator.generate(ProjectLanguage.JAVA, 8080);

        assertThat(dockerfile).contains("FROM maven:3.9-eclipse-temurin-21 AS builder");
        assertThat(dockerfile).contains("EXPOSE 8080");
    }

    @Test
    void generatesAStaticSiteDockerfile() {
        String dockerfile = generator.generate(ProjectLanguage.STATIC, 80);

        assertThat(dockerfile).contains("FROM nginx:1.27-alpine");
        assertThat(dockerfile).contains("EXPOSE 80");
    }

    @Test
    void unknownLanguagesStillProduceAUsableFile() {
        String dockerfile = generator.generate(ProjectLanguage.UNKNOWN, 8080);

        assertThat(dockerfile).contains("EXPOSE 8080");
        assertThat(dockerfile).contains("could not detect the language");
    }

    @Test
    void everyLanguageProducesANonEmptyDockerfile() {
        for (ProjectLanguage language : ProjectLanguage.values()) {
            assertThat(generator.generate(language, 3000))
                    .as("Dockerfile for %s", language)
                    .isNotBlank()
                    .contains("EXPOSE");
        }
    }
}
