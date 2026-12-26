# Polyglot Deployment Guide

HyBrick detects the language of a project from the files in its source path, renders a
Dockerfile from a template for that language, and runs the result in a container. You
can override every part of that by shipping your own Dockerfile.

- [How detection works](#how-detection-works)
- [Language recipes](#language-recipes)
  - [Node.js](#nodejs)
  - [Python](#python)
  - [Go](#go)
  - [Java (Maven)](#java-maven)
  - [Java (Gradle)](#java-gradle)
  - [Ruby](#ruby)
  - [PHP](#php)
  - [Rust](#rust)
  - [Static sites](#static-sites)
- [Custom Dockerfiles](#custom-dockerfiles)
- [Build timeouts](#build-timeouts)
- [Monorepos and multi-service projects](#monorepos-and-multi-service-projects)
- [End-to-end walkthrough](#end-to-end-walkthrough)

---

## How detection works

The detector walks the project's source path and looks for marker files. The first
match wins, in the order the detector checks them:

| Detected language | Marker files looked for | Default internal port |
| --- | --- | --- |
| Node.js | `package.json` | `3000` |
| Python | `requirements.txt`, `pyproject.toml`, `Pipfile`, `setup.py`, `poetry.lock` | `8000` |
| Go | `go.mod`, `go.sum` | `8080` |
| Java (Maven) | `pom.xml` | `8080` |
| Java (Gradle) | `build.gradle`, `build.gradle.kts` | `8080` |
| Ruby | `Gemfile`, `Gemfile.lock` | `3000` |
| PHP | `composer.json`, `composer.lock` | `80` |
| Rust | `Cargo.toml`, `Cargo.lock` | `8080` |
| Static site | `index.html` | `80` |
| Unknown | *(no marker matched)* | `8080` |

Detection happens when the project is created. If you create a project without
specifying a language, HyBrick inspects the source path and stores the result. You can
override it at any time with `PATCH /api/v1/projects/{id}` and a different `language`
value.

When no marker file matches, the language is `unknown` and HyBrick generates a
placeholder Dockerfile that keeps the container alive without starting anything. That
is a safe default rather than a failure: supply your own Dockerfile (see
[Custom Dockerfiles](#custom-dockerfiles)) or add the marker file for your stack.

The language only selects the Dockerfile template and the default port. Everything else
about the project (port override, CPU and memory limits, environment variables) comes
from the project record.

> **Current implementation status** — the detector's marker precedence and default ports
> in this document match the implementation exactly (`package.json` → node / `3000`,
> `requirements.txt` → python / `8000`, `go.mod` → go / `8080`, `pom.xml` → java /
> `8080`, `Gemfile` → ruby / `3000`, `composer.json` → php / `80`, `Cargo.toml` → rust /
> `8080`, `index.html` → static / `80`, no marker → unknown / `8080`). The generated
> Dockerfiles in this version are minimal single-stage forms that declare `EXPOSE` for
> the configured port; the multi-stage "shape" illustrations in each recipe are the
> target form as the build templates mature. Language detection itself is wired into
> the project API but is not yet consumed by a deployment worker, so detected stacks are
> not yet used to build images.

---

## Language recipes

### Node.js

**Detected by:** `package.json`

**Default port:** `3000`

**Generated Dockerfile shape:**

```dockerfile
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build || true

FROM node:22-alpine
WORKDIR /app
ENV NODE_ENV=production
COPY --from=build /app/node_modules ./node_modules
COPY --from=build /app/dist ./dist
COPY --from=build /app/package.json ./
EXPOSE 3000
CMD ["node", "dist/server.js"]
```

**Minimal project layout:**

```text
my-node-app/
  package.json
  server.js
```

`package.json`:

```json
{
  "name": "my-node-app",
  "version": "1.0.0",
  "private": true,
  "scripts": {
    "build": "echo 'no build step'",
    "start": "node server.js"
  },
  "dependencies": {}
}
```

`server.js`:

```javascript
const http = require('http');

const port = Number(process.env.PORT || 3000);

http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'application/json' });
  res.end(JSON.stringify({ status: 'ok', app: 'my-node-app' }));
}).listen(port, '0.0.0.0', () => {
  console.log(`listening on ${port}`);
});
```

Notes:

- The application must listen on `0.0.0.0`, not `127.0.0.1`, or the container will
  appear healthy but unreachable.
- Honour `process.env.PORT` so the port can be overridden later without editing code.
- `npm ci` requires a lockfile. If your project has only `package.json`, generate
  `package-lock.json` locally and commit it.
- For a Next.js app, `npm run build` produces `.next`; the default template copies
  `dist`, so use a custom Dockerfile (see below) or set `output: 'standalone'` and
  point the command at the standalone server.

### Python

**Detected by:** `requirements.txt`, `pyproject.toml`, `Pipfile`, or `setup.py`

**Default port:** `8000`

**Generated Dockerfile shape:**

```dockerfile
FROM python:3.12-slim
WORKDIR /app
ENV PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1
COPY requirements.txt ./
RUN pip install --no-cache-dir -r requirements.txt
COPY . .
EXPOSE 8000
CMD ["python", "-m", "uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
```

**Minimal project layout:**

```text
my-python-app/
  requirements.txt
  main.py
```

`requirements.txt`:

```text
fastapi==0.115.6
uvicorn[standard]==0.34.0
```

`main.py`:

```python
import os

from fastapi import FastAPI

app = FastAPI()
port = int(os.environ.get("PORT", "8000"))


@app.get("/")
def root():
    return {"status": "ok", "app": "my-python-app", "port": port}
```

Run it with the ASGI server; the generated command assumes `main:app`. If your app is
a Flask app, use `gunicorn --bind 0.0.0.0:8000 main:app` and ship a custom
Dockerfile.

Notes:

- `PYTHONUNBUFFERED=1` keeps logs flowing immediately to the SSE log stream instead of
  arriving in chunks.
- A `pyproject.toml`-only project has no `requirements.txt`; the template falls back to
  installing the project itself with `pip install .`. Use a custom Dockerfile for
  Poetry, PDM, or uv projects.
- Set the project's internal port to `8000` to match; the template does not read
  `PORT` for the uvicorn invocation.

### Go

**Detected by:** `go.mod`

**Default port:** `8080`

**Generated Dockerfile shape:**

```dockerfile
FROM golang:1.23-alpine AS build
WORKDIR /src
COPY go.mod go.sum ./
RUN go mod download
COPY . .
RUN CGO_ENABLED=0 GOOS=linux go build -o /out/app .

FROM gcr.io/distroless/static-debian12
WORKDIR /app
COPY --from=build /out/app ./app
EXPOSE 8080
CMD ["/app/app"]
```

**Minimal project layout:**

```text
my-go-app/
  go.mod
  main.go
```

`go.mod`:

```text
module example.com/my-go-app

go 1.23
```

`main.go`:

```go
package main

import (
	"fmt"
	"net/http"
	"os"
)

func main() {
	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}

	http.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		fmt.Fprintf(w, `{"status":"ok","app":"my-go-app"}`)
	})

	fmt.Println("listening on", port)
	if err := http.ListenAndServe(":"+port, nil); err != nil {
		fmt.Println("server error:", err)
		os.Exit(1)
	}
}
```

Notes:

- The build stage is cached on `go.mod`/`go.sum`, so dependency-only changes rebuild
  fast.
- `CGO_ENABLED=0` produces a static binary that runs on the distroless base image. If
  your code needs cgo, use `golang:1.23-alpine` as the runtime base instead.
- The runtime base image is intentionally minimal: there is no shell inside the
  container.

### Java (Maven)

**Detected by:** `pom.xml`

**Default port:** `8080`

**Generated Dockerfile shape:**

```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY . .
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

**Minimal project layout:**

```text
my-java-app/
  pom.xml
  src/main/java/com/example/App.java
```

`App.java`:

```java
package com.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class App {
    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }
}
```

Notes:

- The final image contains only a JRE, not Maven, so the runtime attack surface is
  small.
- `mvn dependency:go-offline` warms the Maven cache before the source copy, which
  keeps repeat builds fast.
- A multi-module Maven project works as long as the runnable artifact ends up in
  `target/`; point the project at the module directory or use a custom Dockerfile.

### Java (Gradle)

**Detected by:** `build.gradle` or `build.gradle.kts`

**Default port:** `8080`

**Generated Dockerfile shape:**

```dockerfile
FROM gradle:8.10-jdk21 AS build
WORKDIR /src
COPY build.gradle build.gradle.kts settings.gradle settings.gradle.kts ./
RUN gradle --no-daemon dependencies || true
COPY . .
RUN gradle --no-daemon bootJar -x test

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
```

**Minimal project layout:**

```text
my-gradle-app/
  build.gradle
  settings.gradle
  src/main/java/com/example/App.java
```

`build.gradle`:

```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.5.0'
    id 'io.spring.dependency-management' version '1.1.7'
}

group = 'com.example'
version = '0.0.1-SNAPSHOT'

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-web'
}

tasks.named('bootJar') {
    archiveFileName = 'app.jar'
}
```

Notes:

- The template targets a Spring Boot `bootJar`. For a plain library or a non-Spring
  fat jar, use a custom Dockerfile.
- If your build needs the Gradle wrapper, replace the `gradle` command with
  `./gradlew` in a custom Dockerfile and make sure the wrapper JAR is committed.

### Ruby

**Detected by:** `Gemfile`

**Default port:** `3000`

**Generated Dockerfile shape:**

```dockerfile
FROM ruby:3.3-slim AS build
WORKDIR /app
COPY Gemfile Gemfile.lock ./
RUN bundle config set --local without 'development test' && \
    bundle install --jobs 4 --retry 3

FROM ruby:3.3-slim
WORKDIR /app
COPY --from=build /usr/local/bundle /usr/local/bundle
COPY . .
ENV RACK_ENV=production \
    PORT=3000
EXPOSE 3000
CMD ["bundle", "exec", "rackup", "--host", "0.0.0.0", "--port", "3000"]
```

**Minimal project layout:**

```text
my-ruby-app/
  Gemfile
  config.ru
  app.rb
```

`Gemfile`:

```ruby
source 'https://rubygems.org'

gem 'rack', '~> 3.1'
gem 'puma', '~> 6.4'
```

`config.ru`:

```ruby
require_relative 'app'

run App
```

`app.rb`:

```ruby
class App
  def self.call(_env)
    [200, { 'Content-Type' => 'application/json' }, ['{"status":"ok","app":"my-ruby-app"}']]
  end
end
```

Notes:

- For a Rails app, use a custom Dockerfile with `rails assets:precompile` and
  `bin/rails server -b 0.0.0.0`.
- The image installs gems into `/usr/local/bundle` so the runtime stage can copy them
  without re-running Bundler.

### PHP

**Detected by:** `composer.json`

**Default port:** `80`

**Generated Dockerfile shape:**

```dockerfile
FROM composer:2 AS vendor
WORKDIR /app
COPY composer.json composer.lock ./
RUN composer install --no-dev --no-scripts --no-interaction --prefer-dist

FROM php:8.3-apache
WORKDIR /var/www/html
COPY --from=vendor /app/vendor ./vendor
COPY . .
EXPOSE 80
CMD ["apache2-foreground"]
```

**Minimal project layout:**

```text
my-php-app/
  composer.json
  public/index.php
```

`composer.json`:

```json
{
  "name": "example/my-php-app",
  "require": {
    "php": ">=8.2"
  }
}
```

`public/index.php`:

```php
<?php

header('Content-Type: application/json');

echo json_encode([
    'status' => 'ok',
    'app' => 'my-php-app',
]);
```

Notes:

- The generated image uses Apache with `mod_php`. For PHP-FPM behind nginx, use a
  custom Dockerfile.
- `public/` is the document root. Files outside it are not served over HTTP.
- The detector's PHP recipe is minimal by design; real frameworks need their own
  Dockerfile.

### Rust

**Detected by:** `Cargo.toml`

**Default port:** `8080`

**Generated Dockerfile shape:**

```dockerfile
FROM rust:1.83 AS build
WORKDIR /src
COPY Cargo.toml Cargo.lock ./
RUN mkdir src && echo 'fn main() {}' > src/main.rs && \
    cargo build --release && rm -rf src

COPY . .
RUN touch src/main.rs && cargo build --release

FROM debian:bookworm-slim
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates && \
    rm -rf /var/lib/apt/lists/*
COPY --from=build /src/target/release/app ./app
EXPOSE 8080
CMD ["/app/app"]
```

**Minimal project layout:**

```text
my-rust-app/
  Cargo.toml
  src/main.rs
```

`Cargo.toml`:

```toml
[package]
name = "my-rust-app"
version = "0.1.0"
edition = "2021"

[dependencies]
axum = "0.7"
tokio = { version = "1", features = ["full"] }
```

`src/main.rs`:

```rust
use axum::{routing::get, Router};

#[tokio::main]
async fn main() {
    let app = Router::new().route("/", get(|| async { "{\"status\":\"ok\"}" }));
    let listener = tokio::net::TcpListener::bind("0.0.0.0:8000").await.unwrap();
    axum::serve(listener, app).await.unwrap();
}
```

Notes:

- The dependency pre-build trick with a dummy `main.rs` keeps the expensive dependency
  compilation out of the layer that changes most often.
- The runtime base is Debian slim rather than distroless so that TLS root
  certificates are available for outbound calls.
- Rust builds are the slowest of the recipes; expect longer build phases and set a
  generous build timeout (see below).

### Static sites

**Detected by:** `index.html` in the source root

**Default port:** `80`

**Generated Dockerfile shape:**

```dockerfile
FROM nginx:1.27-alpine
COPY . /usr/share/nginx/html
EXPOSE 80
```

If your static site is generated by a tool such as Vite, Hugo, or Jekyll, ship your own
Dockerfile that performs the build. See [Custom Dockerfiles](#custom-dockerfiles).

**Minimal project layout:**

```text
my-static-site/
  index.html
```

`index.html`:

```html
<!doctype html>
<html lang="en">
  <head>
    <meta charset="utf-8" />
    <title>HyBrick static demo</title>
  </head>
  <body>
    <h1>It works.</h1>
    <p>Served from a Docker container by HyBrick.</p>
  </body>
</html>
```

Notes:

- The template tries `dist`, then `build`, then `public` for the generated output, so
  it works with Vite, Create React App, and plain HTML projects.
- For a hand-written HTML-only project with no `package.json`, the build stage is
  skipped and `index.html` is served as-is.
- The static recipe serves the site from its own nginx inside the container. The
  HyBrick reverse proxy still fronts it for the public hostname.

---

## Custom Dockerfiles

If the generated template does not fit, put a `Dockerfile` in the project's source
path. HyBrick detects its presence, switches the project to the custom recipe, and
builds with your Dockerfile instead of a generated one.

**Layout:**

```text
my-custom-app/
  Dockerfile
  app.sh
```

**Example `Dockerfile`:**

```dockerfile
FROM python:3.12-slim
WORKDIR /app
COPY . .
RUN pip install --no-cache-dir -r requirements.txt
ENV PORT=8080
EXPOSE 8080
CMD ["python", "main.py"]
```

Rules and recommendations:

- The Dockerfile must be named exactly `Dockerfile` and must live in the source root
  that you configured on the project.
- You are responsible for the port: it must match the project's internal port. Set the
  port explicitly on the project record rather than relying on the default.
- Bind to `0.0.0.0` inside the container.
- Keep `EXPOSE` accurate; HyBrick uses the project's internal port for routing, but a
  matching `EXPOSE` keeps the image self-documenting.
- The build still runs inside the Docker daemon, so paths in `COPY` are relative to the
  build context that HyBrick sends. Put everything the build needs inside the source
  path.
- A `.dockerignore` file in the source root is honoured, which keeps `node_modules`,
  `.git`, and build output out of the build context.

**Setting the port and limits on the project:**

```bash
curl -X PATCH http://localhost:8080/api/v1/projects/$PROJECT_ID \
  -H 'Content-Type: application/json' \
  -d '{"language":"go","port":8080,"cpuCores":1.0,"memoryLimitMb":512}'
```

---

## Build timeouts

A build that never finishes blocks a worker slot, so builds are bounded by a timeout.
When a build exceeds it, the build is aborted, the Docker build is cancelled, and the
deployment transitions to `FAILED` with a timeout reason.

Practical guidance:

- Budget roughly one minute for a Node or Python install, two to three minutes for a
  Maven or Gradle build on a cold cache, and five or more minutes for a large Rust or
  Go build.
- The build cache volume shared between deployments is what keeps repeat builds fast.
  If a rebuild suddenly takes as long as the first one, the cache volume was probably
  removed (for example by a `docker compose down -v`).
- A build timeout is not a failure of your application. Split the build from the run
  if you need more control, or reduce dependencies.
- Image pulls count toward the build window. A first-time pull of a large base image
  can dominate the duration.

Check the outcome of a timed-out build through the deployment record:

```bash
curl -s http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID
```

The response contains `state: "FAILED"` and an `errorMessage` describing the timeout.

---

## Monorepos and multi-service projects

A HyBrick project maps to exactly one source path, one image, and one container. That
is the unit of deployment.

**One service per project.** In a monorepo, create one HyBrick project per service and
point each project's source path at its own subdirectory:

```text
monorepo/
  services/
    api/        -> project slug "monorepo-api", sourcePath ".../services/api"
    worker/     -> project slug "monorepo-worker", sourcePath ".../services/worker"
    web/        -> project slug "monorepo-web", sourcePath ".../services/web"
```

```bash
curl -X POST http://localhost:8080/api/v1/projects \
  -H 'Content-Type: application/json' \
  -d '{
    "name": "monorepo-api",
    "slug": "monorepo-api",
    "language": "python",
    "port": 8000,
    "sourcePath": "/srv/monorepo/services/api"
  }'
```

Caveats:

- **Shared build context.** Each project builds only its own directory, so shared
  libraries must either be published to a package registry or copied into each service
  directory before the build.
- **Shared database access.** A service that talks to a database in another project
  should use the published host and port of that project, not a container name.
- **One port per container.** If two services listen on the same port, only one can be
  exposed through the host at a time. Give each service its own internal port.
- **Independent deployments.** Services are deployed and versioned independently.
  There is no multi-service release unit; coordinate rollouts in your own CI.
- **Relative paths.** `COPY` in a Dockerfile is relative to the build context root,
  which is the project's source path. A Dockerfile that expects `../shared` will fail
  because the parent directory is not in the context.

If you really need several containers in one deployment, ship a `docker-compose.yml`
inside the project and run it with a custom entrypoint, or run one HyBrick project per
container and keep the orchestration outside HyBrick.

---

## End-to-end walkthrough

The example below deploys the Node.js app from a directory on the Docker host.

```bash
# 1. Create the project.
PROJECT_ID=$(curl -s -X POST http://localhost:8080/api/v1/projects \
  -H 'Content-Type: application/json' \
  -d '{
    "name": "my-node-app",
    "slug": "my-node-app",
    "language": "node",
    "port": 3000,
    "cpuCores": 0.5,
    "memoryLimitMb": 256,
    "sourcePath": "/srv/apps/my-node-app"
  }' | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

echo "project id: $PROJECT_ID"

# 2. Set environment variables.
curl -s -X PUT "http://localhost:8080/api/v1/projects/$PROJECT_ID/env-vars" \
  -H 'Content-Type: application/json' \
  -d '[
    {"key": "LOG_LEVEL", "value": "info", "secret": false},
    {"key": "API_TOKEN", "value": "s3cr3t", "secret": true}
  ]'

# 3. Confirm that the secret is masked on read.
curl -s "http://localhost:8080/api/v1/projects/$PROJECT_ID/env-vars"

# 4. Enqueue a deployment.
DEPLOYMENT_ID=$(curl -s -X POST "http://localhost:8080/api/v1/projects/$PROJECT_ID/deployments" \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

echo "deployment id: $DEPLOYMENT_ID"

# 5. Poll the deployment status.
watch -n 2 "curl -s http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID"

# 6. Follow the logs.
curl -N "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID/logs"

# 7. Open a public demo link (requires HYBRICK_TUNNEL_ENABLED=true).
curl -s -X POST "http://localhost:8080/api/v1/projects/$PROJECT_ID/tunnel"

# 8. Stop the deployment.
curl -s -X POST "http://localhost:8080/api/v1/deployments/$DEPLOYMENT_ID/stop"
```
