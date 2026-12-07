# Running the stack checks

Integration tests that run against the started service stack (aggregator, webhook, MockServer).
This folder is a standalone Gradle project generated from
[java-test-automation-template](https://github.com/quokkify/java-test-automation-template): it has its own
wrapper and is not part of the repository's root build. The test infrastructure comes from
[q4j](https://github.com/quokkify/q4j); its version is `q4j` in `gradle/libs.versions.toml`.

The default `test` task runs the health checks of the aggregator and the webhook and the offline checks of
the framework code (`test.health`, `test.framework`). The Telegram sets are separate tasks: see
[telegram-checks.md](telegram-checks.md).

## Configuration

| Variable       | Default                 | Purpose                              |
| -------------- | ----------------------- | ------------------------------------ |
| `A8R_BASE_URL` | `http://localhost:8080` | Aggregator base URL                  |
| `WEBHOOK_URL`  | `http://localhost:5050` | Webhook base URL                     |
| `RETRY_COUNT`  | `2` (q4j)               | Retries of failed tests; CI sets `0` |

## Run locally

From the repository root, build the service jars and start the stack:

```bash
./gradlew :modules:spring-webflux-aggregator:bootJar :modules:spring-telegram-webhook:bootJar
docker compose -f tools/docker/docker-compose.yml -f tools/docker/docker-compose.override.yml \
  -f tools/docker/docker-compose.ci.yml --profile mock \
  up -d --build --wait mock-server spring-webflux-aggregator spring-telegram-webhook
```

Then, in this folder (JDK 25):

```bash
RETRY_COUNT=0 ./gradlew test
```

Drop `docker-compose.ci.yml` and the `bootJar` step to build the jars inside Docker instead.
