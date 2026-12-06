# Testing CI and integration module on q4j — design

Date: 2026-12-06
Status: awaiting owner approval

## Intent

Bring `path-of-exile-starter` testing in line with the current quokkify standard set by
[q4j](https://github.com/quokkify/q4j):

1. The `Tests` workflow follows the q4j pipeline shape: a dependency-cache warm-up, a build
   stage separated from the test stage, per-module test jobs, per-module Allure artifacts, and
   one aggregate gate.
2. The integration-test module `modules/springless-integration-testng` uses q4j exclusively for
   its test infrastructure (HTTP client, steps, TestNG lifecycle, configuration).
3. Renovate dependency-update PRs get a pre-warmed Gradle dependency cache, so the build and
   test jobs of such a PR do not each download the new dependency graph.

## Current state

- `.github/workflows/test.yml` is project-owned (the copier bot only bumps ci-kit refs in it).
  It has a single `java` job: `setup-java-gradle` (default `shared` cache mode, ci-kit
  `v4.3.7` by tag) → `compose-up` of `mock-server`, `spring-webflux-aggregator`,
  `spring-telegram-webhook` (profile `mock`, built from the PR) → `gradle check` over the
  whole repository → one `allure-results-java` artifact → compose down. A
  `validation-complete` job gates on it.
- `.github/workflows/allure-report.yml` (template-managed) runs on `workflow_run` of
  `Tests` and collects every artifact with prefix `allure-results-` (min 1, max 50).
- Gradle modules: `:modules:spring-webflux-aggregator` (unit tests),
  `:modules:spring-telegram-webhook` (unit tests), `:modules:springless-integration-testng`
  (integration tests against the running stack), `:shared:api`, `:shared:database` (no tests).
- `gradle/tests.gradle` runs every `Test` task on TestNG with the Allure TestNG listener and
  the AspectJ agent.
- `springless-integration-testng` is a stub ("In progress"): one `HealthCheckTest` calling
  aggregator `GET /health/ping`, a hand-written `ApiService` over REST Assured, `A8rService`/
  `A8rHealthService`/`A8rServiceSteps`, and `AppConfig` on `org.aeonbits.owner` reading env
  (`A8R_BASE_URL`, `WEBHOOK_URL`, `ACCOUNT_PHONE`, `BOT_USERNAME`).
- Only the aggregator exposes a health endpoint (`HealthCheckController`, `/health/ping`); the
  webhook has none and no compose healthcheck.

## Goals

- `test.yml` restructured per approach A below.
- Gradle dependency cache handled the q4j way: one warm job (`dependency-cache-mode: warm`,
  `dependency-cache-save: always`, runs `resolve-dependencies-command`), all other jobs
  `dependency-cache-mode: restore`. On a Renovate PR the changed build files produce a new
  cache key; the warm job fills it once on the PR ref, other jobs restore it, and the
  restore-key fallback to the `main` cache covers the first miss.
- ci-kit actions in `test.yml` moved to `v4.4.0` (needed for `dependency-cache-mode` and
  `resolve-dependencies-command`), pinned by commit SHA with a `# v4.4.0` comment as q4j does.
- `springless-integration-testng` rebuilt on q4j artifacts from Maven Central
  (`dev.quokkify:*`, currently `0.16.0`), keeping the aggregator health check green.
- Allure report keeps working with no change to the template-managed `allure-report.yml`.

## Non-goals

(Note: the webhook `/health/ping` endpoint and a CI-only prebuilt-jar Docker build are in scope,
by owner decision.)

- New integration scenarios (poe.ninja refresh via MockServer, webhook calls). Separate tasks.
- Migrating unit tests of the Spring modules to q4j.
- Self-hosted runners / q4j `detect-runner`. Everything runs on `ubuntu-latest`; it can be
  added later if the org gets runners.
- q4j `reusable-module-pipeline.yml` / `reusable-module-matrices.yml`.
- Changes to template-managed workflows (`validate.yml`, `allure-report.yml`, etc.).

## Anti-goals

- A green pipeline that silently runs fewer tests than today: every test that `gradle check`
  runs now must still run in exactly one job.
- Integration tests running against images not built from the PR's code.
- Any hand-written HTTP/config/listener layer left in the integration module next to q4j.

## Constraints

- Project builds on Java 25 (`setup-java-gradle` `java-version: "25"`); q4j is published for
  Java 21, which is compatible.
- Public repository: no internal URLs, tokens or machine paths.
- q4j version is pinned in `gradle/dependencies.gradle` next to the other versions so the
  Renovate `java` preset updates it.
- POSIX-friendly shell in workflow steps.

## Approaches

- **A. One `test.yml`, q4j-shaped jobs, static matrix — chosen.** Jobs inline in one file;
  the module list is a literal matrix. Mirrors q4j's flow (warm → build → per-module tests →
  gate) without its reuse layers. Cost: a new module must be added to the matrix by hand.
- **B. Full q4j copy** (`reusable-module-pipeline.yml` + github-script module matrices).
  Identical structure to q4j, but three files and scripting for five modules and one compose
  stack; that reuse pays off at q4j's scale, not here. Rejected.
- **C. Keep the single job, only add the warm cache.** Smallest diff, but no build/test split
  or per-module jobs, so it does not meet goal 1. Rejected.

The owner picked A.

## Design

### Workflow `test.yml`

Triggers, `permissions: contents: read` and the concurrency group stay as today.

```
warm-gradle-cache
   └─► build (matrix: all 5 Gradle modules; `<module>:check -x <module>:test`)
          ├─► unit-tests (matrix: aggregator, webhook; `<module>:test`, no compose)
          └─► integration-tests (compose stack → `:modules:springless-integration-testng:test`)
                 └─► tests-complete (fails unless every `needs` result is success)
```

- **warm-gradle-cache:** checkout, `setup-java-gradle` (`java-version: "25"`,
  `dependency-cache-mode: warm`, `dependency-cache-save: always`), then `gradle-retry` with
  `${{ steps.<id>.outputs.resolve-dependencies-command }}`.
- **build / unit-tests / integration-tests:** `setup-java-gradle` with
  `dependency-cache-mode: restore`; Gradle via `gradle-retry`, `--no-daemon --console=plain
  --warning-mode all`. Matrix entries carry `name`, `module` (Gradle path), `slug`
  (artifact-safe), `results_path` (module dir), as in q4j's `common_modules`.
  `fail-fast: false`.
- **integration-tests:** first runs `:modules:spring-webflux-aggregator:bootJar` and
  `:modules:spring-telegram-webhook:bootJar` on the runner (restored warm cache), then
  `compose-up` with today's env (`COMPOSE_PROFILES=mock`, `*_USE_MOCK_SERVER_AS_PROXY`,
  `MOCK_SERVER_*`) and inputs (services, `build: "true"`), adding a CI compose override that
  selects the prebuilt-jar image build (below). Wait URLs: mock-server dashboard, aggregator
  `http://localhost:8080/health/ping`, webhook `http://localhost:5050/health/ping`. Compose down
  in an `always()` step; compose logs uploaded as `docker-logs-integration`.

### Docker images from runner-built jars (CI only)

Today `tools/docker/Dockerfile` builds the jar with Gradle inside Docker, which cannot see the
runner's warmed cache, so every Renovate PR re-downloads the whole graph there. The owner
chose to build jars on the runner in CI:

- Dockerfile gains a stage that takes the jar from the build context
  (`modules/${MODULE}/build/libs/*.jar`) as an alternative to the Gradle `builder` stage. The
  runtime stage copies from whichever is selected by a build arg (e.g. a global
  `ARG JAR_STAGE=builder` and `FROM ${JAR_STAGE} AS jar`). Default stays `builder`, so local
  `docker compose up` behaves exactly as today.
- New `tools/docker/docker-compose.ci.yml` sets the arg to the prebuilt stage for both services;
  only the integration job uses it.
- Both modules must produce exactly one jar in `build/libs` for the glob (disable the plain
  `jar` task or narrow the glob to the boot jar) — the builder verifies.
- The image tests the same code as the PR: the jar comes from the same checkout, built in the
  same job.

### Webhook health endpoint

The owner chose to add one. `spring-telegram-webhook` (WebFlux) gets `GET /health/ping`
returning 200 `ok`, modelled on the aggregator's `HealthCheckController` (readiness gating only
if the webhook has an equivalent startup step; otherwise plain 200). Compose gets a matching
`busybox wget` healthcheck for the webhook, as the aggregator has. Covered by a unit test in the
webhook module and by the integration test.
- **Artifacts per test job:** `allure-results-<slug>` (staged as
  `allure-artifact/<results_path>/build/allure-results`, `if-no-files-found: error`), an
  `ci-env-fragment.properties` with `Module=<name>` written into the results dir,
  `test-report-<slug>` (`**/build/reports`, `**/build/test-results`), and the
  `junit-step-summary` step per job. Retention as today (14 days) unless the builder has a
  reason to change it.
- **tests-complete:** replaces `validation-complete`; `needs` all jobs above; fails listing any
  `needs` entry whose result is not `success` (q4j's jq check). The repository ruleset `main`
  requires the check `Validation pipeline complete`, so the job keeps that exact name.
- **Allure:** `.github/allure/allurerc.mjs` groups by epic/feature/story, not by `Module`, so
  per-module artifacts and `Module=<name>` fragments do not change the report layout.
- Shared modules `:shared:api` and `:shared:database` are in the build matrix only (no tests).

### Integration module on q4j

- Dependencies: replace REST Assured, `httpcore5`, `owner` and direct TestNG/Allure wiring with
  `dev.quokkify:rest-assured`, `dev.quokkify:testng`, `dev.quokkify:config` (and `core` if the
  others need it), version variable `q4j = '0.16.0'` in `gradle/dependencies.gradle`.
  Awaitility only if still used (prefer `dev.quokkify:awaitility` if a wait is needed).
- Delete `io.starter.services.ApiService`, `A8rService`, `A8rHealthService`, `A8rServiceSteps`,
  `AppConfig`/`AppConfiguration`; rebuild on q4j `ApiService`/`ApiSteps`/`ApiVerifier` and q4j
  configuration, keeping env-driven base URLs (`A8R_BASE_URL` default `http://localhost:8080`;
  webhook URL likewise).
- TestNG listeners from `dev.quokkify:testng` registered the way q4j documents it;
  the current `META-INF/services/org.testng.ITestNGListener` is replaced accordingly.
- Tests: aggregator `GET /health/ping` and webhook `GET /health/ping` return 200.
- `gradle/tests.gradle` and the root `build.gradle` exclusion for this module stay unless q4j
  requires a change; if so the builder records why.
- Calls made by the designer (owner may override):
  - CI runs integration tests with q4j retries off (`RETRY_COUNT=0`) so a flaky failure stays
    red; thread count left at q4j default (the suite is a health check).
  - Version conflicts: the Spring modules keep the root pins (`testng`, `allure-testng`,
    `restAssured`); for the integration module q4j's transitive versions win, and root test
    dependencies are excluded there if they conflict. The Allure TestNG listener must be
    registered once (no double reporting); verify with a local run.
  - Java 21 (q4j) on Java 25 (project) is asserted, not proven: the first build/test run is the
    proof, and a failure there is a blocker to report, not to work around.
  - Config keeps only what the tests use: `A8R_BASE_URL` (default `http://localhost:8080`) and,
    `WEBHOOK_URL` (default `http://localhost:5050`).
    `ACCOUNT_PHONE` and `BOT_USERNAME` are dropped; no key without a default may be required.

## Left to the builder

- Exact q4j class names and wiring, taken from q4j `v0.16.0` sources/README.
- Step names and emoji style (match q4j or keep current plain names — pick one consistently).
- Whether `junit-step-summary` runs per job or once in `tests-complete` over downloaded reports.
