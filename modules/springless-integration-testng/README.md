# springless-integration-testng

Integration tests that run against the started service stack (aggregator, webhook, MockServer).
The test infrastructure comes from [q4j](https://github.com/quokkify/q4j): `dev.quokkify:rest-assured`
for HTTP services, steps and verification, `dev.quokkify:config` for configuration and
`dev.quokkify:testng` for TestNG listeners. The q4j version is `q4j` in `gradle/dependencies.gradle`.

## Configuration

| Variable       | Default                 | Purpose                              |
| -------------- | ----------------------- | ------------------------------------ |
| `A8R_BASE_URL` | `http://localhost:8080` | Aggregator base URL                  |
| `WEBHOOK_URL`  | `http://localhost:5050` | Webhook base URL                     |
| `RETRY_COUNT`  | `2` (q4j)               | Retries of failed tests; CI sets `0` |

## Run locally

```bash
./gradlew :modules:spring-webflux-aggregator:bootJar :modules:spring-telegram-webhook:bootJar
docker compose -f tools/docker/docker-compose.yml -f tools/docker/docker-compose.override.yml \
  -f tools/docker/docker-compose.ci.yml --profile mock \
  up -d --build --wait mock-server spring-webflux-aggregator spring-telegram-webhook
RETRY_COUNT=0 ./gradlew :modules:springless-integration-testng:test
```

Drop `docker-compose.ci.yml` and the `bootJar` step to build the jars inside Docker instead.
