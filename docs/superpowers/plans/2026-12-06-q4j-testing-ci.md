# q4j testing CI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restructure the `Tests` workflow the q4j way (warm cache → build → per-module tests → gate), build service jars on the runner in CI, add a webhook health endpoint, and rebuild `springless-integration-testng` on q4j.

**Architecture:** One `test.yml` with a static module matrix and ci-kit `v4.4.0` cache modes (`warm` once, `restore` everywhere else). Docker images take a runner-built `app.jar` in CI through a build-arg-selected stage; local builds keep the in-Docker Gradle build. The integration module uses q4j `rest-assured`/`testng`/`config` from Maven Central.

**Tech Stack:** GitHub Actions, quokkify/ci-kit actions, Gradle, Java 25, Spring Boot WebFlux, TestNG, Allure, q4j `0.16.0`, Docker Compose.

**Spec:** `docs/superpowers/specs/2026-12-06-q4j-testing-ci-design.md`

## Global Constraints

- All jobs `runs-on: ubuntu-latest`; no `detect-runner`.
- ci-kit actions pinned `quokkify/ci-kit/actions/<name>@5dfe365ece51f6dc33599e4b6ca2e321b0c3f3a4 # v4.4.0`.
- `java-version: "25"` everywhere.
- q4j version variable `q4j = '0.16.0'` in `gradle/dependencies.gradle`.
- Aggregate job name stays exactly `Validation pipeline complete` (required by ruleset `main`).
- Artifact prefix `allure-results-` (consumed by template-managed `allure-report.yml`, not edited).
- `RETRY_COUNT=0` for integration tests in CI.
- Local `docker compose up` (no CI override) must behave as today.
- Public repo: no internal URLs, tokens, machine paths. Commits: Conventional Commits, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. Renovate PR changing only `gradle/dependencies.gradle` → warm job saves a new key on the PR ref; restore jobs hit it (check the "Cache restored from key" line in logs). Verified in Task 4 Step 5 on the PR run.
2. Developer ran `./gradlew build` locally (creates a `-plain.jar`) then `docker compose up` → image still gets exactly one jar. Pinned by Task 2 (`app.jar` fixed name) Step 2.
3. Integration test fails → job is red, not retried green. Pinned by Task 3 Step 6 (temporary wrong status check).
4. Webhook still starting when tests begin → CI waits on both `/health/ping` URLs. Task 4 compose-up `wait-urls`.
5. Test count parity: every test `gradle check` ran before runs in exactly one job. Task 4 Step 5 compares JUnit totals with the last `main` run.

---

### Task 1: Webhook `/health/ping`

**Files:**
- Create: `modules/spring-telegram-webhook/src/main/java/io/starter/controller/HealthCheckController.java`
- Create: `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/controller/HealthCheckControllerTest.java`
- Modify: `tools/docker/docker-compose.yml` (`spring-telegram-webhook` service: add `healthcheck`)

**Interfaces:**
- Produces: `GET http://<host>:5050/health/ping` → `200`, body `ok`.

- [ ] **Step 1: Write the failing test** (TestNG, no Spring context)

```java
@Test
void pingReturnsOk() {
  WebTestClient.bindToController(new HealthCheckController()).build()
      .get().uri("/health/ping").exchange()
      .expectStatus().isOk()
      .expectBody(String.class).isEqualTo("ok");
}
```

If `spring-boot-starter-test`/`spring-test` is not on the webhook test classpath, add `testImplementation("org.springframework:spring-test")` (version from Spring dependency management).

- [ ] **Step 2: Run it, expect compile failure** — `./gradlew :modules:spring-telegram-webhook:test --tests '*HealthCheckControllerTest'`
- [ ] **Step 3: Implement** `@RestController @RequestMapping("/health") class HealthCheckController` with `@GetMapping("/ping") Mono<ResponseEntity<String>> ping()` returning `ResponseEntity.ok("ok")`. No readiness gating (webhook has no `StartupReadiness`).
- [ ] **Step 4: Run test, expect PASS.**
- [ ] **Step 5: Add compose healthcheck** to `spring-telegram-webhook` mirroring the aggregator's (`busybox wget -q -O /dev/null http://localhost:5050/health/ping`, interval 5s, timeout 5s, retries 60). Check `docker compose -f tools/docker/docker-compose.yml -f tools/docker/docker-compose.override.yml config -q` exits 0.
- [ ] **Step 6: Commit** — `feat: add webhook health endpoint`

### Task 2: CI-only Docker build from runner jar

**Files:**
- Modify: `gradle/compilation.gradle` (bootJar `archiveFileName = 'app.jar'`)
- Modify: `tools/docker/Dockerfile`
- Create: `tools/docker/docker-compose.ci.yml`

**Interfaces:**
- Produces: build arg `JAR_STAGE` (`builder` default | `prebuilt`); file `tools/docker/docker-compose.ci.yml` setting `JAR_STAGE: prebuilt` for `spring-webflux-aggregator` and `spring-telegram-webhook`. Task 4 passes it as a third compose file.
- Runner prerequisite for `prebuilt`: `modules/<MODULE>/build/libs/app.jar` exists (`./gradlew :modules:<MODULE>:bootJar`).

- [ ] **Step 1: Fix the boot jar name** — in `compilation.gradle`, inside the `bootJar` configure block, `archiveFileName = 'app.jar'`. Run `./gradlew :modules:spring-webflux-aggregator:bootJar` → `modules/spring-webflux-aggregator/build/libs/app.jar` exists.
- [ ] **Step 2: Dockerfile** — add global `ARG JAR_STAGE=builder` before the first `FROM`; builder stage unchanged except it now produces `app.jar`; add `FROM scratch AS prebuilt` + `ARG MODULE` + `COPY modules/${MODULE}/build/libs/app.jar /app/modules/${MODULE}/build/libs/app.jar`; add `FROM ${JAR_STAGE} AS jar`; runtime stage `COPY --from=jar /app/modules/${MODULE}/build/libs/app.jar /app/app.jar`. Both paths copy one named file, so a stray `-plain.jar` cannot break the build.
- [ ] **Step 3: Verify both paths build**
  - `docker build -f tools/docker/Dockerfile --build-arg MODULE=spring-webflux-aggregator --build-arg PORT=8080 .` → success (builder path).
  - `./gradlew :modules:spring-webflux-aggregator:jar :modules:spring-webflux-aggregator:bootJar && docker build -f tools/docker/Dockerfile --build-arg MODULE=spring-webflux-aggregator --build-arg PORT=8080 --build-arg JAR_STAGE=prebuilt .` → success, and the log shows no Gradle run.
- [ ] **Step 4: Create `docker-compose.ci.yml`** with `build.args.JAR_STAGE: prebuilt` for both services; `docker compose -f …yml -f …override.yml -f …ci.yml config` shows the arg.
- [ ] **Step 5: Commit** — `ci: build service images from runner jars in CI`

### Task 3: Integration module on q4j

**Files:**
- Modify: `gradle/dependencies.gradle` (add `q4j = '0.16.0'`; skip the root `owner` dependency for `:modules:springless-integration-testng`)
- Modify: `modules/springless-integration-testng/build.gradle`
- Delete: `src/main/java/io/starter/services/ApiService.java`, `services/a8r/A8rService.java`, `services/a8r/A8rHealthService.java`, `services/a8r/steps/A8rServiceSteps.java`, `config/AppConfig.java` (all under `modules/springless-integration-testng/`)
- Rewrite: `config/AppConfiguration.java`
- Create: `services/HealthService.java`, `steps/HealthSteps.java`
- Rewrite: `src/test/java/io/starter/BaseTest.java`, `tests/a8r/HealthCheckTest.java` → `tests/health/HealthCheckTest.java`
- Modify: `src/test/resources/META-INF/services/org.testng.ITestNGListener`, `README.md`

**Interfaces:**
- `AppConfiguration extends org.aeonbits.owner.Config` (owner arrives via `dev.quokkify:config` `api`), loaded with `dev.quokkify.config.ConfigRegistry.get(AppConfiguration.class)`; sources `system:env`, `system:properties`; keys `A8R_BASE_URL` default `http://localhost:8080`, `WEBHOOK_URL` default `http://localhost:5050`. No other keys.
- `HealthService extends dev.quokkify.service.ApiService`: ctor `HealthService(String baseUrl)`; `ValidatableResponse getPing()` = `get(getRequestSpecification(baseUrl, ContentType.JSON), "/health/ping")`.
- `HealthSteps extends dev.quokkify.step.ApiSteps<dev.quokkify.verification.ApiVerifier>`: ctor `HealthSteps(String baseUrl)` sets `verification = new ApiVerifier()`; `@Step("GET /health/ping") ValidatableResponse getPing()`.

- [ ] **Step 1: Dependencies** — module `build.gradle`: `implementation("dev.quokkify:rest-assured:$q4j")`, `implementation("dev.quokkify:config:$q4j")`, `testImplementation("dev.quokkify:testng:$q4j")`; remove REST Assured, `httpcore5`, awaitility (unless still used), `slf4j-simple`. In root `dependencies.gradle`, wrap the `owner` line in `if (project.path != ':modules:springless-integration-testng')`. Delete the now-unused `restAssured`, `httpcore5`, `awaitility` version entries only if nothing else references them (`grep`). Run `./gradlew :modules:springless-integration-testng:dependencies --configuration testRuntimeClasspath` and confirm one TestNG version and one `allure-testng` version resolve.
- [ ] **Step 2: Write the tests first**

```java
@Epic("Health")
public class HealthCheckTest extends BaseTest {
  @Feature("Aggregator GET /health/ping")
  @Test(description = "Aggregator is healthy")
  void aggregatorIsHealthy() {
    aggregatorSteps.verify().verifyResponseStatusCode(aggregatorSteps.getPing(), 200);
  }

  @Feature("Webhook GET /health/ping")
  @Test(description = "Webhook is healthy")
  void webhookIsHealthy() {
    webhookSteps.verify().verifyResponseStatusCode(webhookSteps.getPing(), 200);
  }
}
```

`BaseTest` holds `protected static final AppConfiguration CONFIG` and `aggregatorSteps = new HealthSteps(CONFIG.a8rBaseUrl())`, `webhookSteps = new HealthSteps(CONFIG.webhookUrl())`.
- [ ] **Step 3: Run, expect compile failure** — `./gradlew :modules:springless-integration-testng:compileTestJava`.
- [ ] **Step 4: Implement** the interfaces above; delete the listed files; SPI file lists `dev.quokkify.listener.lifecycle.SuiteListener` and `dev.quokkify.listener.retry.RetryListener` (one per line). Ensure Allure's TestNG listener is registered once — it already comes from `gradle/tests.gradle`, so do not add it to SPI.
- [ ] **Step 5: Run against a local stack** — `docker compose -f tools/docker/docker-compose.yml -f tools/docker/docker-compose.override.yml --profile mock up -d --build mock-server spring-webflux-aggregator spring-telegram-webhook` (needs Task 1), wait for both `/health/ping`, then `RETRY_COUNT=0 ./gradlew :modules:springless-integration-testng:test` → 2 passed; `build/allure-results` contains exactly 2 `*-result.json` (no double reporting). Compose `down --volumes` afterwards. If the webhook needs Telegram env to start, set dummy `TELEGRAM_BOT_TOKEN`/`TELEGRAM_BOT_WEBHOOK` values and record them for Task 4.
- [ ] **Step 6: Prove failures stay red** — temporarily expect `201` in one test, run with `RETRY_COUNT=0` → task fails with 1 failure, no retry attempt in the log; revert.
- [ ] **Step 7: `./gradlew :modules:springless-integration-testng:check -x :modules:springless-integration-testng:test`** passes (checkstyle, spotbugs). Update module README (one paragraph: q4j-based, env keys, how to run locally).
- [ ] **Step 8: Commit** — `test: rebuild integration module on q4j`

### Task 4: `test.yml` on the q4j pipeline shape

**Files:**
- Rewrite: `.github/workflows/test.yml`

**Interfaces:**
- Consumes: Task 2 `docker-compose.ci.yml` + `app.jar`; Task 1 webhook health URL; Task 3 module test task.

- [ ] **Step 1: Write the workflow**
  - Keep triggers, `permissions: contents: read`, concurrency group.
  - `warm-gradle-cache`: checkout (`persist-credentials: false`), `setup-java-gradle` (id `java`, `java-version: "25"`, `dependency-cache-mode: warm`, `dependency-cache-save: always`), `gradle-retry` with `${{ steps.java.outputs.resolve-dependencies-command }}`.
  - `build` (needs warm): matrix `include` of 5 entries `{name, module, slug, results_path}` — `aggregator :modules:spring-webflux-aggregator`, `webhook :modules:spring-telegram-webhook`, `integration :modules:springless-integration-testng`, `shared-api :shared:api`, `shared-database :shared:database`; `fail-fast: false`; restore cache; `<module>:check -x <module>:test --no-daemon --warning-mode all --console=plain`.
  - `unit-tests` (needs build): matrix aggregator + webhook; `<module>:test`; then the per-job artifact steps below.
  - `integration-tests` (needs build): env as today's `java` job plus `RETRY_COUNT: "0"` and any dummy Telegram env recorded in Task 3; `bootJar` for both services; `compose-up` with compose files `docker-compose.yml`, `docker-compose.override.yml`, `docker-compose.ci.yml`, today's services/profile/`build: "true"`/`--quiet-pull`, `wait-urls` = mock dashboard + `http://localhost:8080/health/ping` + `http://localhost:5050/health/ping`, `timeout-seconds: "600"`; `:modules:springless-integration-testng:test`; `always()` compose logs to `logs/` uploaded as `docker-logs-integration`; `always()` compose down `--volumes --remove-orphans`.
  - Per test job (`always()`): write `Module=<name>` to `<results_path>/build/allure-results/ci-env-fragment.properties`; stage to `allure-artifact/<results_path>/build/allure-results`; upload `allure-results-<slug>` (`if-no-files-found: error`, 14 days); upload `test-report-<slug>` (`**/build/reports`, `**/build/test-results`); `junit-step-summary` over `<results_path>/build/test-results/**/TEST-*.xml`.
  - `tests-complete`, name `Validation pipeline complete`, needs all four jobs, `if: always()`, q4j's jq check over `toJSON(needs)`.
- [ ] **Step 2: `actionlint .github/workflows/test.yml`** → no output.
- [ ] **Step 3: Check every `uses: quokkify/ci-kit` line** is the v4.4.0 SHA: `grep -n 'quokkify/ci-kit' .github/workflows/test.yml`.
- [ ] **Step 4: Commit** — `ci: split tests into warm, build, unit and integration jobs`
- [ ] **Step 5: CI evidence (after the PR is opened at branch finish)** — on the PR run: all jobs green; `Validation pipeline complete` reported; integration job log shows no Gradle dependency download inside `docker build`; sum of JUnit totals across jobs ≥ last `main` run (+2 new tests: webhook unit + webhook integration); Allure report comment lists all three modules; restore jobs log a cache hit on the PR key.

### Task 5: Docs

**Files:**
- Modify: `README.md` "Features"/testing lines only if they describe the old single job; `docs/` pages that mention the test workflow (`grep -rn "test.yml\|springless" docs README.md`).

- [ ] **Step 1: Update the found references** (one line each; no new pages).
- [ ] **Step 2: Commit** — `docs: describe q4j-based testing pipeline`
