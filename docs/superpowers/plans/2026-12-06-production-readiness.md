# Production Readiness Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Make path-of-exile-starter safe to run on the owner's VPS: hardened webhook and config (PR 1), versioned images and a production compose (PR 2), deploy/backup scripts and a runbook (PR 3).

**Architecture:** Two Spring Boot services (aggregator, Telegram webhook) and MariaDB in Docker Compose. Only the webhook is published, on `127.0.0.1:5050`, behind the host's Caddy. Images are built in CI on a release tag and pulled by `deploy.sh` on the server. Backups are dumped on the host and copied off-site through an encrypted rclone remote.

**Tech Stack:** Java 25, Spring Boot 4.1 (WebFlux + JPA), TestNG + Mockito + AssertJ + WebTestClient, `owner` config library, MariaDB 11.4, Flyway, Docker Compose, GitHub Actions, GHCR, bash, rclone.

**Spec:** `docs/superpowers/specs/2026-12-06-production-readiness-design.md`

## Global Constraints

- Three PRs, in order, each targeting `main` after `feat/q4j-testing-ci` has merged: PR 1 = Tasks 1–6, PR 2 = Tasks 7–10, PR 3 = Tasks 11–14. Branches: `feat/prod-hardening`, `feat/prod-packaging`, `feat/prod-operations` (this design branch `feat/production-readiness` carries only the spec and plan and merges first or with PR 1).
- Conventional Commits; every commit ends with the `Co-Authored-By` line given by the session.
- Never commit secrets, server IPs or machine paths: the repository is public.
- Do not edit template-managed files (`release.yml`, `allure-report.yml`, `codeql.yml`, `gitleaks.yml`, `copier-update.yml`, `docs.yml`, `pr-contract.yml`, `validate.yml`). `test.yml` is project-owned and may be edited.
- Environment variable names are fixed:
  `TELEGRAM_BOT_TOKEN`, `TELEGRAM_BOT_WEBHOOK`, `TELEGRAM_BOT_SECRET_TOKEN`, `TELEGRAM_BASE_URL`,
  `DATABASE_HOST`, `DATABASE_PORT`, `DATABASE_USER`, `DATABASE_PASSWORD`,
  `MARIADB_ROOT_PASSWORD`, `MARIADB_DATABASE` (=`mariadb`), `MARIADB_USER`, `MARIADB_PASSWORD`,
  `BACKUP_DB_USER`, `BACKUP_DB_PASSWORD`, `HTTP_CONNECT_TIMEOUT_MS` (default 5000),
  `HTTP_RESPONSE_TIMEOUT_MS` (default 30000), `APP_VERSION`, `A8R_MEM_LIMIT` (1g),
  `WEBHOOK_MEM_LIMIT` (512m), `MARIADB_MEM_LIMIT` (512m), `BACKUP_DIR`, `BACKUP_RCLONE_REMOTE`,
  `BACKUP_RCLONE_PATH`, `BACKUP_LOCAL_RETENTION_DAYS` (14), `BACKUP_REMOTE_RETENTION_DAYS` (30),
  `BACKUP_HEARTBEAT_URL` (optional).
- Telegram secret token format: `^[A-Za-z0-9_-]{1,256}$` (Telegram Bot API rule).
- Webhook request body limit: 256 KB.
- Image names: `ghcr.io/quokkify/path-of-exile-starter/{spring-webflux-aggregator,spring-telegram-webhook,migrations}:<tag>`, tags `vX.Y.Z`, platforms `linux/amd64,linux/arm64`.
- No token, secret, password or full Telegram `Update` in logs or exception messages.
- Shell scripts: `bash` with `set -euo pipefail`, must pass `shellcheck`.
- Existing local dev databases must be recreated once (`docker compose down -v`); say so in PR 1 and PR 2 descriptions (`## Migration` section required by `pr-contract.yml`).

## Review Focus

- A secret header that differs only by case, has trailing whitespace, or is empty must be rejected with 401; an empty or malformed configured secret must stop startup (Task 1 tests).
- Registration errors and logs must not leak the bot token even though the token is part of the Telegram URL path (Task 2 test `registrationFailureDoesNotLeakToken`).
- The webhook URL in `setWebhook` must arrive exactly as configured, including `?`/`&` characters, so send it in a JSON body rather than a hand-formatted query string (Task 2 test `sendsUrlAndSecretInJsonBody`).
- Init scripts run only on an empty volume: a developer with an old volume gets no runtime user and a Flyway checksum error. The PR descriptions and runbook must state `down -v` (Task 6 verification runs from an empty volume).
- An unreachable off-site remote must fail `backup.sh` without deleting any local dump, and retention must never remove the newest verified dump (Task 11 smoke checks).

---

## PR 1 — Application hardening (`feat/prod-hardening`)

### Task 1: Webhook secret token check, body limit, no full-update logging

**Files:**
- Create: `modules/spring-telegram-webhook/src/main/java/io/starter/security/WebhookSecret.java`
- Modify: `modules/spring-telegram-webhook/src/main/java/io/starter/controller/WebhookController.java`
- Modify: `modules/spring-telegram-webhook/src/main/java/io/starter/config/BotConfiguration.java`, `BotConfig.java`, `AppSpringConfig.java`
- Modify: `modules/spring-telegram-webhook/src/main/resources/application.yaml` (`spring.codec.max-in-memory-size: 256KB`)
- Test: `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/security/WebhookSecretTest.java`, `.../tests/units/controller/WebhookControllerTest.java`

**Interfaces:**
- Produces: `public final class WebhookSecret { public static WebhookSecret of(String raw); public boolean matches(String header); public String value(); }`. `of` throws `IllegalStateException("TELEGRAM_BOT_SECRET_TOKEN is missing or malformed")` for null, blank, or anything not matching the format; `matches` uses `MessageDigest.isEqual` on UTF-8 bytes and returns false for null; `toString()` does not reveal the value.
- Produces: `BotConfig.SECRET_TOKEN` (`String`, key `TELEGRAM_BOT_SECRET_TOKEN`); Spring bean `WebhookSecret webhookSecret()` in `AppSpringConfig`, built from `BotConfig.SECRET_TOKEN`.
- Produces: `WebhookController(Telegram telegram, ObjectMapper telegramObjectMapper, WebhookSecret webhookSecret)`, handler `ResponseEntity<BotApiMethod<?>> onUpdateReceived(@RequestHeader(name = "X-Telegram-Bot-Api-Secret-Token", required = false) String secret, @RequestBody byte[] payload)`.

- [ ] **Step 1: Write failing tests**

`WebhookSecretTest`: `acceptsValidToken` (`of("abc_DEF-123").matches("abc_DEF-123")` is true); `rejectsWrongCaseAndWhitespace` (`matches("ABC_def-123")`, `matches("abc_DEF-123 ")` are false); `rejectsNullHeader`; `rejectsBlankOrMalformedConfig` (`of(null)`, `of("")`, `of("has space")`, `of("x".repeat(257))` throw `IllegalStateException`); `toStringHidesValue` (`toString()` does not contain the value).

`WebhookControllerTest` (WebTestClient `bindToController(controller)` with `.httpMessageCodecs(c -> c.defaultCodecs().maxInMemorySize(256 * 1024))`; `Telegram` mocked with Mockito, `consumeUpdate` returns `null`):
- `missingSecretIs401`: POST `/` with a valid update JSON and no header → 401; `verifyNoInteractions(telegram)`.
- `wrongSecretIs401`: header `wrong` → 401, no interaction.
- `validSecretPassesUpdateToBot`: correct header and a message update `{"update_id":1,"message":{"message_id":2,"date":0,"chat":{"id":3,"type":"private"}}}` → 200; `verify(telegram).consumeUpdate(argThat(u -> u.getUpdateId() == 1))`.
- `oversizedBodyIs413`: correct header, body of 256 × 1024 + 1 bytes → 413, no interaction.

- [ ] **Step 2: Run them and confirm they fail**

Run: `./gradlew :modules:spring-telegram-webhook:test --tests '*WebhookSecretTest' --tests '*WebhookControllerTest'`
Expected: compilation failure (`WebhookSecret` does not exist).

- [ ] **Step 3: Implement**

Add `WebhookSecret`, the config key and the bean. In the controller, check the secret first and return `ResponseEntity.status(401).build()` with a `warn` log that has no header value. Map `DataBufferLimitException` to 413 with an `@ExceptionHandler` in the controller if WebFlux does not already answer 413. Replace `log.warn("... {}", update)` with a log of `update.getUpdateId()` only. Malformed JSON keeps the current behavior (log without payload, empty 200).

- [ ] **Step 4: Run tests, expect PASS**

Run: the command from Step 2, then `./gradlew :modules:spring-telegram-webhook:check`.

- [ ] **Step 5: Commit**

`git commit -m "feat(telegram): verify webhook secret token and limit update size"`

### Task 2: Fail-fast webhook registration

**Files:**
- Create: `modules/spring-telegram-webhook/src/main/java/io/starter/service/WebhookRegistrationException.java`, `modules/spring-telegram-webhook/src/main/java/io/starter/component/WebhookRegistrar.java`
- Modify: `modules/spring-telegram-webhook/src/main/java/io/starter/service/WebhookService.java`, `.../config/AppSpringConfig.java`
- Test: `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/service/WebhookServiceTest.java`

**Interfaces:**
- Consumes: `WebhookSecret` (Task 1); `HttpTimeouts` (Task 3) only for the Spring constructor's `WebClient`. If Task 3 is not merged yet, use `Duration.ofSeconds(30)` and switch when it lands.
- Produces: `WebhookService(WebClient client, String botToken, String webhookUrl, WebhookSecret secret, Duration timeout)` (test constructor) plus a Spring constructor `WebhookService(WebhookSecret secret)` that builds from `TelegramConfig.BASE_URL`, `BotConfig.TOKEN`, `BotConfig.WEBHOOK`; `public void register()` throws `WebhookRegistrationException extends IllegalStateException`.
- Produces: `WebhookRegistrar implements ApplicationRunner` that calls `register()`. A thrown exception aborts Spring Boot startup. `AppSpringConfig.springWebhookBot` passes `() -> { }` as the `Runnable`, so registration happens exactly once, in `WebhookRegistrar`.

- [ ] **Step 1: Write failing tests**

Build the `WebClient` with `WebClient.builder().exchangeFunction(request -> …)` that records the request and returns a canned `ClientResponse` (no network, no new dependency). Token `123:SECRET-TOKEN`.
- `sendsUrlAndSecretInJsonBody`: response 200 `{"ok":true,"result":true}`; assert method POST, path `/bot123:SECRET-TOKEN/setWebhook`, and a JSON body with `url` = `https://example.test/hook?a=1&b=2` and `secret_token` = the secret.
- `non2xxFails`: 401 `{"ok":false,"description":"Unauthorized"}` → `WebhookRegistrationException` whose message contains `Unauthorized`.
- `okFalseFails`: 200 `{"ok":false,"description":"bad webhook"}` → exception.
- `timeoutFails`: exchange returns `Mono.never()`, timeout `Duration.ofMillis(200)` → exception within 2 s.
- `registrationFailureDoesNotLeakToken`: for each failing case, `exception.getMessage()` and the message of every chained cause do not contain `SECRET-TOKEN`.

- [ ] **Step 2: Run, expect FAIL**

Run: `./gradlew :modules:spring-telegram-webhook:test --tests '*WebhookServiceTest'`

- [ ] **Step 3: Implement** `register()` as `client.post().uri("/bot{token}/setWebhook", botToken).bodyValue(Map.of("url", webhookUrl, "secret_token", secret.value()))…block(timeout)`. Parse `ok` and `description`. Wrap failures with a message that contains no token; drop the original cause where it would carry the URL. Remove `assignToken()` and the `setWebhook()` helper that returned `null`.

- [ ] **Step 4: Run tests and `:modules:spring-telegram-webhook:check`, expect PASS**

- [ ] **Step 5: Commit** `git commit -m "fix(telegram): fail startup when webhook registration fails"`

### Task 3: Outbound HTTP timeouts

**Files:**
- Create: `shared/api/src/main/java/io/starter/client/HttpTimeouts.java`, `shared/api/src/main/java/io/starter/config/HttpTimeoutConfiguration.java`
- Modify: `shared/api/src/main/java/io/starter/client/AbstractWebClientService.java:121`, `modules/spring-telegram-webhook/src/main/java/io/starter/service/A8rService.java`, `WebhookService.java` (Spring constructor)
- Test: `shared/api/src/test/java/io/starter/client/HttpTimeoutsTest.java` (add `testImplementation` for TestNG/AssertJ in `shared/api/build.gradle` if the subproject defaults do not cover it)

**Interfaces:**
- Produces: `HttpTimeoutConfiguration extends Config` (`@Sources("system:env")`), keys `HTTP_CONNECT_TIMEOUT_MS` default `5000` and `HTTP_RESPONSE_TIMEOUT_MS` default `30000`.
- Produces: `public final class HttpTimeouts { public static HttpClient apply(HttpClient client, Duration connect, Duration response); public static HttpClient defaults(); public static Duration responseTimeout(); }`. `defaults()` is `apply(HttpClient.create(), <config values>)`.

- [ ] **Step 1: Failing test** `appliesConnectAndResponseTimeouts`: `apply(HttpClient.create(), ofSeconds(5), ofSeconds(30))`; assert `configuration().options().get(ChannelOption.CONNECT_TIMEOUT_MILLIS)` equals `5000` and `configuration().responseTimeout()` equals `ofSeconds(30)`. `defaultsMatchSpec`: `defaults()` gives the same values with no env set.
- [ ] **Step 2: Run** `./gradlew :shared:api:test`, expect FAIL.
- [ ] **Step 3: Implement**, then replace `HttpClient.create()` with `HttpTimeouts.defaults()` in `AbstractWebClientService`, and give `A8rService` and `WebhookService` a `ReactorClientHttpConnector(HttpTimeouts.defaults())`.
- [ ] **Step 4: Run** `./gradlew :shared:api:test :modules:spring-webflux-aggregator:check :modules:spring-telegram-webhook:check`, expect PASS.
- [ ] **Step 5: Commit** `git commit -m "fix: add connect and response timeouts to outbound HTTP clients"`

### Task 4: Mock fallback off by default; log swallowed exceptions

**Files:**
- Modify: `modules/spring-webflux-aggregator/src/main/java/io/starter/config/NinjaConfiguration.java`, `PathOfExileConfiguration.java` (`@DefaultValue("false")` on `*_USE_MOCK_SERVER_AS_FALLBACK`)
- Modify: `tools/docker/docker-compose.override.yml` (fallback defaults `:-true` stay, so dev behavior is unchanged)
- Modify: `modules/spring-telegram-webhook/src/main/java/io/starter/service/MessageAnswerService.java:71`, `.../dao/UserDao.java:95` (`log.warn` with context: user id, league or stored value; keep the return values)
- Test: `modules/spring-webflux-aggregator/src/test/java/io/starter/units/config/MockFallbackDefaultsTest.java`

- [ ] **Step 1: Failing test** `fallbackIsOffByDefault`: `ConfigFactory.create(NinjaConfiguration.class).useMockServerAsFallback()` and the same for `PathOfExileConfiguration` are `false`.
- [ ] **Step 2: Run** `./gradlew :modules:spring-webflux-aggregator:test --tests '*MockFallbackDefaultsTest'`, expect FAIL.
- [ ] **Step 3: Implement** the defaults and the two log lines.
- [ ] **Step 4: Run both modules' `check`, expect PASS.**
- [ ] **Step 5: Commit** `git commit -m "fix: disable MockServer fallback by default and log swallowed errors"`

### Task 5: Aggregator health checks the database

**Files:**
- Create: `modules/spring-webflux-aggregator/src/main/java/io/starter/component/DatabaseHealthProbe.java`
- Modify: `modules/spring-webflux-aggregator/src/main/java/io/starter/controller/HealthCheckController.java` (drop the `TODO`)
- Modify: `modules/spring-webflux-aggregator/build.gradle` (`testImplementation("org.springframework:spring-test")`, as in the webhook module)
- Test: `modules/spring-webflux-aggregator/src/test/java/io/starter/units/controller/HealthCheckControllerTest.java`

**Interfaces:**
- Produces: `DatabaseHealthProbe(JdbcTemplate jdbcTemplate)`, `public Mono<Boolean> isAvailable()`. Runs `SELECT 1` on `Schedulers.boundedElastic()` with a 2 s timeout; any error gives `false`.
- Produces: `HealthCheckController(StartupReadiness startupReadiness, DatabaseHealthProbe databaseHealthProbe)`.

- [ ] **Step 1: Failing tests** (mocked readiness and probe, WebTestClient): `notReadyIs503Starting` (body `starting`); `databaseDownIs503` (ready, probe `false` → 503, body `database unavailable`); `readyAndDatabaseUpIs200Ok` (body `ok`).
- [ ] **Step 2: Run** `./gradlew :modules:spring-webflux-aggregator:test --tests '*HealthCheckControllerTest'`, expect FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run module `check`, expect PASS.**
- [ ] **Step 5: Commit** `git commit -m "feat(a8r): include database connectivity in health ping"`

### Task 6: Database users, credentials from env, dev and CI wiring

**Files:**
- Modify: `tools/environment/migrations/V1_1__grant_access.sql` → `SELECT 1;` plus one comment line pointing to the design doc
- Create: `tools/deploy/initdb/10-runtime-user.sh` (creates `DATABASE_USER` with `SELECT, INSERT, UPDATE, DELETE ON mariadb.*` and `BACKUP_DB_USER` with `SELECT, LOCK TABLES, SHOW VIEW, EVENT, TRIGGER ON mariadb.*`, using the `mariadb` client as root over the local socket; fails if any variable is empty)
- Modify: `modules/*/src/main/resources/application.yaml` (`username: ${DATABASE_USER}`, `password: ${DATABASE_PASSWORD}`, no defaults)
- Modify: `tools/docker/docker-compose.override.yml`:
  - MariaDB: `MARIADB_ROOT_PASSWORD`, `MARIADB_USER`, `MARIADB_PASSWORD`, `DATABASE_USER`, `DATABASE_PASSWORD`, `BACKUP_DB_*` as `${VAR:-dev-value}`; mount `../deploy/initdb` to `/docker-entrypoint-initdb.d:ro`.
  - Flyway: `FLYWAY_USER`/`FLYWAY_PASSWORD` take the `MARIADB_USER` values.
  - Apps: `DATABASE_USER`/`DATABASE_PASSWORD`.
  - Webhook: `TELEGRAM_BOT_SECRET_TOKEN: ${TELEGRAM_BOT_SECRET_TOKEN:-local-dev-secret}`.
- Modify: `tools/docker/docker-compose.ci.yml`: webhook gets `TELEGRAM_BASE_URL: http://mock-server:1080` and `TELEGRAM_BOT_TOKEN: "0:ci"`.
- Create: `tools/environment/mock/expectations/telegram/set_webhook.json` (POST, path regex `/bot.*/setWebhook` → 200 `{"ok":true,"result":true}`), in the same JSON format as `path_of_exile/get_leagues.json`.

- [ ] **Step 1: Confirm the CI failure the change prevents.** Run Tasks 1–5 through the dev stack without this task: `cd tools/docker && docker compose down -v && docker compose --profile mock up -d --build --wait spring-telegram-webhook`. Expected: the webhook exits with `WebhookRegistrationException` (no real token).
- [ ] **Step 2: Implement** the files above.
- [ ] **Step 3: Verify a fresh local stack in CI mode.** From `tools/docker`: `docker compose down -v`, then `docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.ci.yml --profile mock up -d --build --wait mock-server spring-webflux-aggregator spring-telegram-webhook`. Expected: all services healthy; `curl -s localhost:8080/health/ping` gives `ok`, and `curl -s localhost:5050/health/ping` gives `ok`.
- [ ] **Step 4: Verify the privileges.** `docker compose exec mariadb mariadb -u"$DATABASE_USER" -p… mariadb -e "CREATE TABLE t(x int)"` fails with `CREATE command denied`; the same user can `SELECT` from `users`; `SELECT user,host FROM mysql.user` as root lists no `root@'%'` created by migrations.
- [ ] **Step 5: Run the integration tests** `./gradlew :modules:springless-integration-testng:test`, expect PASS; then `docker compose down -v`.
- [ ] **Step 6: Commit** `git commit -m "fix!: run apps as a least-privilege database user"`. The PR description has a `## Migration` section: recreate local volumes with `docker compose down -v`; new required env vars listed.

**PR 1 gate:** push the branch, open the PR (body follows `pull-request-authoring`), CI `Tests` green.

---

## PR 2 — Packaging and images (`feat/prod-packaging`)

### Task 7: Hardened runtime image and MariaDB LTS

**Files:**
- Modify: `tools/docker/Dockerfile`:
  - Runtime stage: `RUN groupadd --system app && useradd --system --gid app --uid 10001 app`, `USER 10001`.
  - `ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"`.
- Create: `.dockerignore` (`.git`, `**/local_resources/`, `**/*.env`, `.gradle`, `.omc`, `.superpowers`, `docs`). It must not exclude `modules/*/build/libs/app.jar`.
- Modify: `tools/docker/docker-compose.yml`: MariaDB image becomes `mariadb:11.4.x` pinned by digest (latest 11.4 patch; resolve the digest with `docker buildx imagetools inspect`).

- [ ] **Step 1: Build both images in CI mode.** Run `./gradlew :modules:spring-webflux-aggregator:bootJar :modules:spring-telegram-webhook:bootJar`, then `docker compose -f … -f docker-compose.ci.yml build`. Expected: success.
- [ ] **Step 2: Verify non-root and options.** `docker run --rm --entrypoint id <aggregator-image>` prints `uid=10001`; `docker run --rm --entrypoint sh <image> -c 'echo $JAVA_TOOL_OPTIONS'` shows both flags.
- [ ] **Step 3: Verify the build context excludes secrets.** Create a throwaway `modules/spring-telegram-webhook/src/main/resources/local_resources/bot.properties` with `TELEGRAM_BOT_TOKEN=canary` and build with `JAR_STAGE=builder`. Then `unzip -p` the jar from the image (`docker cp`) and confirm no file contains `canary`. Delete the throwaway file.
- [ ] **Step 4: Bring the Task 6 stack up again from an empty volume on MariaDB 11.4, expect healthy.**
- [ ] **Step 5: Commit** `git commit -m "build: run services as non-root on MariaDB 11.4 LTS"`

### Task 8: Migrations image

**Files:**
- Create: `tools/docker/Dockerfile.migrations`: `FROM flyway/flyway:<same pinned digest as compose>`, `COPY tools/environment/migrations /flyway/sql`, `ENV FLYWAY_LOCATIONS=filesystem:/flyway/sql`, `CMD ["migrate"]`.

- [ ] **Step 1: Build** `docker build -f tools/docker/Dockerfile.migrations -t poe-migrations:local .`
- [ ] **Step 2: Verify against a scratch MariaDB:** run it with `FLYWAY_URL`, `FLYWAY_USER` and `FLYWAY_PASSWORD` set to the migration user. Expected: `Successfully applied 13 migrations` on the first run, `Schema is up to date` on the second.
- [ ] **Step 3: Commit** `git commit -m "build: package Flyway migrations as an image"`

### Task 9: Production compose and env template

**Files:**
- Create: `tools/deploy/compose.prod.yml`, `tools/deploy/.env.example`

Content follows spec PR 2 item 4:
- Services: `mariadb` (named volume `mariadb_data`, `./initdb:/docker-entrypoint-initdb.d:ro`, `--innodb-buffer-pool-size=256M`), `migrations` (`service_completed_successfully` gate), `spring-webflux-aggregator`, `spring-telegram-webhook` (`127.0.0.1:5050:5050`).
- `restart: unless-stopped` on the long-running services.
- `mem_limit` from `${A8R_MEM_LIMIT:-1g}`, `${WEBHOOK_MEM_LIMIT:-512m}`, `${MARIADB_MEM_LIMIT:-512m}`.
- `logging: {driver: json-file, options: {max-size: 10m, max-file: "3"}}` on every service.
- Healthchecks copied from `tools/docker/docker-compose.yml`.
- The image tag is `${APP_VERSION:?APP_VERSION is required}`, and every secret uses `${VAR:?…}` so a missing value aborts `docker compose`.
- `.env.example` lists every variable from Global Constraints, each with a one-line comment and an empty or placeholder value, plus a generation hint (`openssl rand -base64 32 | tr -d '/+='`; for the secret token, `openssl rand -hex 32`).

- [ ] **Step 1: Static check.** `docker compose -f tools/deploy/compose.prod.yml --env-file tools/deploy/.env.example config` fails, naming `APP_VERSION`. With a filled local `.env` (not committed), `config` succeeds.
- [ ] **Step 2: Run against locally built images.** Tag the Task 7 and Task 8 images as `ghcr.io/…:v0.0.0-local`, set `APP_VERSION=v0.0.0-local`, point `TELEGRAM_BASE_URL` at a throwaway mock-server container, and run `docker compose -f tools/deploy/compose.prod.yml up -d --wait`. Expected: healthy.
- [ ] **Step 3: Verify exposure.** `docker compose ps --format '{{.Publishers}}'` shows only `127.0.0.1:5050`.
- [ ] **Step 4: Measure memory.** During the aggregator's full startup load against real upstreams (`START_UP_LOADER_ENABLED=true`, mock fallback off), record peak `docker stats` usage and check `docker inspect --format '{{.State.OOMKilled}}'`. If it was OOM-killed or the peak is above 90 % of 1 GB, set the default `A8R_MEM_LIMIT` to `1536m`. Record the measured numbers in the PR description.
- [ ] **Step 5: Commit** `git commit -m "feat(deploy): add production compose and env template"`

### Task 10: Image publishing workflow

**Files:**
- Create: `.github/workflows/images.yml`

Behavior (spec PR 2 item 6):
- Triggers: `workflow_run: {workflows: ["Release Please"], types: [completed]}`, and `workflow_dispatch` with a required `tag` input.
- Job `resolve`: on `workflow_run`, continue only when `conclusion == success` and `git tag --points-at <head_sha>` contains a tag matching `^v[0-9]+\.[0-9]+\.[0-9]+$`; on dispatch, verify the tag exists.
- Job `publish` (`permissions: {contents: read, packages: write}`):
  - Check out the tag; build the jars with the `setup-java-gradle` and `gradle-retry` actions pinned like in `test.yml`.
  - Run `docker/setup-qemu-action` and `docker/setup-buildx-action`, then `docker/login-action` to GHCR with `GITHUB_TOKEN`.
  - Run `docker/build-push-action` three times: two services with `JAR_STAGE=prebuilt` and the migrations image, all for `linux/amd64,linux/arm64`, tagged `<tag>`.
  - Pin every third-party action by commit SHA, like the rest of the repo.

- [ ] **Step 1: Lint** with `actionlint .github/workflows/images.yml` (or the repo's `validate.yml` locally if it runs actionlint). Expected: no findings.
- [ ] **Step 2: After the PR merges, dispatch it with `tag: v0.2.0`.** Expected: three packages under the repo in GHCR, each with an `amd64` and an `arm64` manifest (`docker buildx imagetools inspect`). This is the post-merge verification; record it in the PR as a follow-up check.
- [ ] **Step 3: Commit** `git commit -m "ci: publish service and migration images to GHCR on release"`

**PR 2 gate:** CI green; `## Migration` section (MariaDB 11.4 needs `down -v` locally).

---

## PR 3 — Operations (`feat/prod-operations`)

### Task 11: Backup script

**Files:**
- Create: `tools/deploy/backup.sh`, `tools/deploy/test/minio-compose.yml`, `tools/deploy/test/backup-smoke.sh`

**Interfaces:**
- Produces: `backup.sh [--local-only]`. Reads `tools/deploy/.env` next to the script, exits 0 on success and non-zero with a message on failure. Writes `${BACKUP_DIR}/mariadb-<UTC yyyymmddTHHMMSSZ>.sql.gz` with a `.sha256` file and `${BACKUP_DIR}/last-success`. `--local-only` skips upload and remote retention (used by `deploy.sh`).

Behavior is the spec's PR 3 item 2, in this order:
1. Disk check.
2. Dump as `BACKUP_DB_USER` (password through `MYSQL_PWD` in `docker compose exec -e`, never argv) into `*.partial`.
3. `gzip -t`, sha256, rename.
4. Unless `--local-only`: `rclone copy` to `${BACKUP_RCLONE_REMOTE}:${BACKUP_RCLONE_PATH}`, then `rclone cryptcheck`.
5. Prune local files older than the retention period, excluding the file just written; prune the remote with `rclone delete --min-age ${BACKUP_REMOTE_RETENTION_DAYS}d`.
6. Write `last-success`; if `BACKUP_HEARTBEAT_URL` is set, `curl -fsS` it.

- [ ] **Step 1: Write `backup-smoke.sh`** against the PR 2 local prod stack and a MinIO from `minio-compose.yml`, with a throwaway rclone config defining an S3 remote and a `crypt` remote over it. It asserts:
  - `happyPath`: exit 0, one `.sql.gz` with a valid `.sha256`, the object exists in MinIO, and its content is not plaintext (no `CREATE TABLE` in the raw object).
  - `remoteDown`: with MinIO stopped, exit non-zero, and the count of local dumps is not lower than before.
  - `retentionKeepsNewest`: with `BACKUP_LOCAL_RETENTION_DAYS=0` and two old dumps (`touch -d`), after a successful run only the new dump remains, and it is still there.
  - `corruptDumpDetected`: truncate a dump; `gzip -t` on it fails (used by the restore drill).
- [ ] **Step 2: Run** `tools/deploy/test/backup-smoke.sh`, expect FAIL (no `backup.sh`).
- [ ] **Step 3: Implement `backup.sh`.**
- [ ] **Step 4: Run** the smoke script and `shellcheck tools/deploy/*.sh tools/deploy/test/*.sh tools/deploy/initdb/*.sh`, expect PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(deploy): add encrypted off-site MariaDB backups"`

### Task 12: Deploy script

**Files:**
- Create: `tools/deploy/deploy.sh`

**Interfaces:**
- Consumes: `backup.sh --local-only` (Task 11), `compose.prod.yml` (Task 9).
- Produces: `deploy.sh <tag>`. The tag must match `^v[0-9]+\.[0-9]+\.[0-9]+$`. The script runs a local backup (skipped with a notice when the `mariadb` service is not running yet, i.e. the first deploy), runs `APP_VERSION=<tag> docker compose -f compose.prod.yml pull`, then `up -d --wait`, writes the tag to `.deployed-version`, and prints `docker compose ps`. The previous tag is kept in `.deployed-version.previous` so rollback is `deploy.sh "$(cat .deployed-version.previous)"`.

- [ ] **Step 1: Verify locally** with the PR 2 locally tagged images, tagging a second copy `v0.0.1-local`. Expected:
  - The first deploy of `v0.0.0-local` comes up healthy.
  - Deploying `v0.0.1-local` takes a local dump first.
  - The rollback command returns to `v0.0.0-local`.
  - `deploy.sh 1.0` and `deploy.sh` exit non-zero with a usage message.
- [ ] **Step 2: Run** `shellcheck`, expect PASS.
- [ ] **Step 3: Commit** `git commit -m "feat(deploy): add tag-based deploy and rollback script"`

### Task 13: Runbook and Caddy snippet

**Files:**
- Create: `docs/guides/deployment.md` (add it to the docs navigation in `zensical.toml` if the navigation is explicit there)

Sections (spec PR 3 items 3, 4, 6):
1. Prerequisites and directory layout: copy `tools/deploy/` at the release tag to the server.
2. First-time setup:
   - Firewall: allow 22, 80 and 443 only.
   - Docker, then `.env` from `.env.example` with generated secrets, and `chmod 600`.
   - rclone S3 and crypt remotes. Store the crypt passwords outside the VPS.
   - Make the three GHCR packages public.
   - Caddy block, then `systemctl reload caddy`.
3. The Caddy block, verbatim:

   ```
   poe.quokkify.dev {
       @telegram {
           method POST
           path /
       }
       @health {
           method GET
           path /health/ping
       }
       handle @telegram {
           reverse_proxy 127.0.0.1:5050
       }
       handle @health {
           reverse_proxy 127.0.0.1:5050
       }
       handle {
           respond 404
       }
   }
   ```
4. First deploy, cron entry (`15 3 * * * /opt/poe/backup.sh >> /opt/poe/backup.log 2>&1`, path given as an example), and the external uptime check on `/health/ping`.
5. Deploy, rollback, and rollback across a migration (restore the pre-deploy dump).
6. Restore, from local and from off-site.
7. Restore drill, with a table to record the measured time and size; RPO 24 h and RTO 30 min targets.
8. Rotating the bot token, the secret token (redeploy re-registers) and DB passwords (`ALTER USER`).
9. Known gaps, linking #958 and #1064.

- [ ] **Step 1: Write the runbook** using only commands that were actually run in Tasks 6–12.
- [ ] **Step 2: Validate the Caddy block** with `caddy validate --adapter caddyfile --config <file>` (in the `caddy:2` container if Caddy is not installed locally). Expected: `Valid configuration`.
- [ ] **Step 3: Build the docs** with the project's docs build (`zensical build`, as `docs.yml` does), expect success.
- [ ] **Step 4: Commit** `git commit -m "docs: add VPS deployment and restore runbook"`

### Task 14: Issue bookkeeping (needs the owner's go-ahead for every GitHub write)

- [ ] **Step 1: Draft the comments.** For #958, tick items 1–5 and the timeout part of item 6, and link the PRs. For #1064, tick items 1–2 and the body-size part of item 5. Show the drafts to the owner.
- [ ] **Step 2: Post them** after approval.
- [ ] **Step 3: Close #144** after the owner's go-live restore drill is recorded in the runbook; a follow-up PR updates `.github/project-status.yml`.

---

## Self-review notes

- Spec coverage: PR 1 items 1–10 map to Tasks 1–6, PR 2 items 1–6 to Tasks 7–10, PR 3 items 1–7 to Tasks 11–14. Goal 10 (split users) is Task 6; #144 is Tasks 11 and 13.
- Go-live on the VPS is owner work after PR 3 and is described in the runbook (Task 13); it is not a task here.
