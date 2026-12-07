# End-to-end module on java-test-automation-template Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn `modules/springless-integration-testng` into a standalone Gradle project generated from `quokkify/java-test-automation-template` v2.0.2, with all existing tests moved to the template layout and still running in the same three sets.

**Architecture:** Copier generates the project skeleton into the module directory; the module leaves the root Gradle build and gets its own wrapper, version catalog and scripts. Framework code moves to the template packages under `io.starter`, TestNG groups are replaced by package-based Gradle filters, and CI runs the module's own wrapper under the unchanged job names.

**Tech Stack:** Copier 9.18.2+, Gradle 9.9.3 (module wrapper), Java 25, q4j 0.17.0 (`config`, `testng`, `rest-assured`, `selenide`), TestNG, ArchGate 0.4.0, TDLight, Selenide 7.19.3, Allure.

**Spec:** `docs/superpowers/specs/2026-12-07-e2e-module-template-design.md`

## Global Constraints

- Start from `main` only after PRs #1158 and #1160 are merged; merge `main` into `refactor/e2e-module-template` first.
- This is a refactor: no test scenario, assertion or user-visible message changes. Fail-fast hint texts stay byte-identical.
- Never lower a gate: no removed ArchGate rule, no `failOn` below `ERROR`, no skipped Checkstyle/SpotBugs task, no `-Parchgate.skip`.
- `gradle/allure.gradle` in the module stays byte-identical to the template file at `v2.0.2`.
- No `System.getenv` / `System.getProperty` in Java code under `src/main`; settings come from Owner configs through `ConfigRegistry`.
- No TestNG groups anywhere (`groups =`, `includeGroups`, `excludeGroups`).
- Public repository: no secrets, machine paths or personal names in code, docs or commit messages.
- CI job names (`integration / Build`, `integration / Test`) and artifact paths (`modules/springless-integration-testng/build/...`) do not change.
- Module commands below run in `modules/springless-integration-testng` with JDK 25 unless a step says "root".
- Conventional Commits; one commit per task.

## Review Focus

1. Default `test` must not start a browser or a TDLight client: with no `E2E_TELEGRAM_*` variables set, `./gradlew test` passes (Task 4 adds `BaseStepsConstructionTest`).
2. A Telegram task run with a required setting missing still fails before any browser/client starts, with today's hint text (existing `TelegramUiSettingsTest` cases, moved in Task 3 and kept green in Task 4).
3. A test class left in a package that no Gradle task includes would silently never run (Task 5 compares the per-task test lists with the Task 1 baseline).
4. Interactive login prompts must stay visible under `JavaExec` after the switch from console output to a logger (Task 5, manual check recorded in the ledger).
5. Root `./gradlew check` must still pass once the module is gone from `settings.gradle` (Task 2).

---

### Task 1: Measure the baseline

**Files:** none committed; outputs go to the plan workspace.

**Interfaces:**
- Produces: `baseline-test.txt`, `baseline-ui.txt`, `baseline-e2e.txt` — sorted `Class > method` lists of what each task runs today.

- [ ] **Step 1:** Root: `./gradlew :modules:springless-integration-testng:test --console=plain` against a running local stack; save the `PASSED|FAILED|SKIPPED` lines, sorted, as `baseline-test.txt`.
  Expected: build succeeds; the list is written. If it contains Telegram UI/E2E tests, record `Ruling:` in the ledger — the target for `test` is still "health + offline checks only" (spec, Verification).
- [ ] **Step 2:** Same for `telegramUiTest` (needs the saved Telegram Web profile and the stand) → `baseline-ui.txt`.
  Expected: `TelegramWebChatTest` (3 methods) and `StaleReplyKeyboardTest` (1 method) pass.
- [ ] **Step 3:** `telegramE2eTest` needs the owner's `TG_API_ID`/`TG_API_HASH`. Do not run it; write the expected list (`StartCommandTest` methods, read from the source) to `baseline-e2e.txt` and note in the ledger that it is from source.

### Task 2: Generate the project and make the build standalone

**Files:**
- Move aside: `modules/springless-integration-testng/build.gradle` → workspace copy (not committed).
- Create (by Copier): `.copier-answers.yml`, `AGENTS.md`, `README.md`, `docs/agents/*`, `build.gradle`, `settings.gradle`, `gradlew*`, `gradle/**`, `tools/**`, `.gitignore`, `.gitattributes`, starter sources.
- Modify: generated `gradle/compilation.gradle`, `gradle/libs.versions.toml`, `gradle/dependencies.gradle`, `gradle/tests.gradle`, `build.gradle`.
- Modify (root): `settings.gradle`, `build.gradle`, `gradle/dependencies.gradle`.

**Interfaces:**
- Produces: module tasks `test`, `telegramE2eTest`, `telegramUiTest`, `telegramLogin`, `telegramWebLogin`; catalog aliases `libs.q4j.rest.assured`, `libs.q4j.selenide`, `libs.selenide`, `libs.tdlight.bom`, `libs.tdlight.java`, `libs.assertj`, `libs.allure.selenide`.

- [ ] **Step 1:** Save the current README as `docs/running.md` draft source in the workspace (Task 6 uses it), move the old `build.gradle` aside, then run
  `copier copy --vcs-ref v2.0.2 --overwrite -d project_name=springless-integration-testng -d package_root=io -d package_name=starter gh:quokkify/java-test-automation-template .`
  Expected: `.copier-answers.yml` has `_commit: v2.0.2`; `build.gradle` applies `libs.plugins.archgate` with `rootPackage = 'io.starter'`.
- [ ] **Step 2:** `gradle/compilation.gradle`: toolchain 25. `gradle/libs.versions.toml`: `q4j = "0.17.0"`; add versions `selenide = "7.19.3"`, `tdlight = "3.5.9+td.1.8.68"`, `assertj = "3.27.7"`, `allure-selenide = "3.1.1"` and the libraries listed under Interfaces (`q4j-rest-assured` = `dev.quokkify:rest-assured`, `q4j-selenide` = `dev.quokkify:selenide`, `tdlight-bom` = `it.tdlight:tdlight-java-bom`, `tdlight-java` = `it.tdlight:tdlight-java` without version).
- [ ] **Step 3:** `gradle/dependencies.gradle`: add the `exclusiveContent` repository `https://mvn.mchv.eu/repository/mchv` for group `it.tdlight`; `implementation` for `libs.q4j.rest.assured`, `libs.q4j.selenide`, `libs.selenide`, `platform(libs.tdlight.bom)`, `libs.tdlight.java`; `runtimeOnly "it.tdlight:tdlight-natives::<classifier>"` with the OS/arch choice from the old `build.gradle`; `testImplementation` for `libs.assertj`, `libs.allure.selenide`. No `compileOnly dev.quokkify:testng`.
- [ ] **Step 4:** `gradle/tests.gradle`: add `jvmArgs '-ea', '-Xmx512m'`; drop the `TEST_MESSAGE` forwarding with the starter files. `build.gradle`: port the four custom tasks from the old file unchanged for now (still group-based; Task 5 replaces the filters).
- [ ] **Step 5:** Root: remove `include ':modules:springless-integration-testng'` from `settings.gradle`, the `project.path != ...` conditions from `build.gradle` and `gradle/dependencies.gradle` (the Spring/Owner lines become unconditional), and the `q4j`, `tdlight`, `selenide`, `allureSelenide` versions plus the `it.tdlight` repository block if no remaining module uses them (`git grep` each name first).
- [ ] **Step 6:** Module: `./gradlew assemble testClasses checkstyleMain checkstyleTest spotbugsMain spotbugsTest --console=plain`.
  Expected: `BUILD SUCCESSFUL`. Checkstyle/SpotBugs differences between the root config and the template's `tools/` configs are fixed in code, not suppressed. `archgateCheck` is not required green until Task 5.
- [ ] **Step 7:** Module `./gradlew test` against the stand; root `./gradlew check --console=plain`.
  Expected: module list equals `baseline-test.txt` plus `StarterTest > readsConfiguration`; root `BUILD SUCCESSFUL`.
- [ ] **Step 8:** Commit `refactor(e2e): generate the module from the test automation template`.

### Task 3: Move code to the template layout

**Files:** every Java file of the module, moved per the mapping table in the spec ("Code layout"); delete `StarterTest`, `StarterConfig`, `StarterConfiguration`, `starter.properties`; delete the module's `src/test/resources/allure.properties`; modify `build.gradle` (`mainClass` of the two login tasks).

**Interfaces:**
- Produces: `io.starter.step.BaseSteps` with `protected final HealthSteps healthSteps`, `protected final TelegramBotSteps telegramBotSteps`, `protected final TelegramWebChatSteps telegramWebChatSteps`; `io.starter.test.BaseTest extends BaseSteps`; `io.starter.helper.ChatScreenshots`; main classes `io.starter.service.telegram.TelegramLogin`, `io.starter.service.telegram.web.TelegramWebLogin`.

- [ ] **Step 1:** Move files with `git mv` per the spec table (packages `service`, `step`, `verification`, `model.telegram`, `service.telegram`, `service.telegram.web`, `helper`, `test.health`, `test.telegram.e2e`, `test.telegram.ui`, `test.framework`), fix `package`/`import` lines only. Config classes and settings records keep their current names and stay as they are (Task 4).
- [ ] **Step 2:** Fill `BaseSteps` with the three fields; tests use the fields instead of constructing steps. Where a steps constructor does work today (browser start, client login, settings validation), move that work into an explicit `open()`/existing lifecycle method called from the test class's `@BeforeClass`, keeping messages unchanged. `TelegramBotSteps` extends q4j `AbstractSteps`.
- [ ] **Step 3:** Move helpers out of test classes (AGENTS rule 1): `ChatScreenshots` to `helper`; any nested/private helper class in a test to `src/main`.
- [ ] **Step 4:** Write `test.framework.BaseStepsConstructionTest`:
  ```java
  @Test
  public void stepsAreCreatedWithoutTelegramSettings() {
    assertThat(healthSteps).isNotNull();
    assertThat(telegramBotSteps).isNotNull();
    assertThat(telegramWebChatSteps).isNotNull();
  }
  ```
  Run `./gradlew test --tests '*BaseStepsConstructionTest'` with no `E2E_TELEGRAM_*`/`TG_*` variables set.
  Expected: PASS, no browser or TDLight start in the log. If it fails on construction, fix Step 2, not the test.
- [ ] **Step 5:** `./gradlew assemble testClasses checkstyleMain checkstyleTest spotbugsMain spotbugsTest test`.
  Expected: `BUILD SUCCESSFUL`; test list equals `baseline-test.txt` (new package names) plus the new test, minus `StarterTest`.
- [ ] **Step 6:** Commit `refactor(e2e): move framework code and tests to the template packages`.

### Task 4: Configuration through ConfigRegistry

**Files:** `src/main/java/io/starter/config/*`, `src/main/resources/*.properties`, callers of `TelegramSettings` / `TelegramUiSettings`, their tests in `test.framework`.

**Interfaces:**
- Produces: package-private Owner interfaces `AppConfiguration`, `TelegramE2eConfiguration`, `TelegramUiConfiguration`; public final `AppConfig`, `TelegramE2eConfig`, `TelegramUiConfig` read through `dev.quokkify` `ConfigRegistry`. Telegram configs expose a `require…()`-style validation method called from the Telegram lifecycle, never from a static initialiser.

- [ ] **Step 1:** Adapt the existing settings tests in `test.framework` to the new entry classes first (same cases, same expected messages), run them.
  Expected: compile failure or FAIL on the missing classes.
- [ ] **Step 2:** Implement the `*Configuration` + `*Config` pairs; Owner sources `system:properties`, `system:env`, then a module properties file whose name differs from q4j's files. Remove every `System.getenv` / `System.getProperty` read from `src/main`; fold `TelegramSettings` / `TelegramUiSettings` into the config classes, keeping a record in `model.telegram` only where a test builds settings by hand.
- [ ] **Step 3:** Tests that used `java.io.tmpdir` switch to `Files.createTempDirectory`.
- [ ] **Step 4:** `grep -rnE 'System\.(getenv|getProperty)' src/main` → no output. `./gradlew check -x archgateCheck`.
  Expected: `BUILD SUCCESSFUL`; settings tests PASS with unchanged message assertions; `BaseStepsConstructionTest` still PASS.
- [ ] **Step 5:** Commit `refactor(e2e): read settings through ConfigRegistry`.

### Task 5: Package-based test sets and the architecture gate

**Files:** test classes under `test.telegram.*`, `build.gradle`, the two login classes, any class ArchGate reports.

- [ ] **Step 1:** Remove `groups = ...` from every `@Test`, `@BeforeClass`, `@AfterClass`; keep `@Sequential`. In `build.gradle`: `test` gets `exclude '**/test/telegram/e2e/**', '**/test/telegram/ui/**'`; `telegramE2eTest` gets `include '**/test/telegram/e2e/**'`; `telegramUiTest` gets `include '**/test/telegram/ui/**'`; delete the group variables and `useTestNG { includeGroups/excludeGroups }` blocks.
- [ ] **Step 2:** `grep -rnE 'groups *=' src` and `grep -rnE 'includeGroups|excludeGroups' build.gradle gradle` → no output.
- [ ] **Step 3:** Run `test` and `telegramUiTest` against the stand; compare with the baselines.
  Expected: `test` = health + `test.framework` tests only, names under `Default suite > Concurrency >` / `Sequential >`; `telegramUiTest` = exactly the four methods of `baseline-ui.txt`; `./gradlew telegramE2eTest --dry-run` succeeds and `./gradlew telegramE2eTest --tests '*StartCommandTest' --test-dry-run` lists the methods of `baseline-e2e.txt`.
- [ ] **Step 4:** `./gradlew archgateCheck`. Fix each finding in code. The login classes replace console printing with a logger whose output shows under `JavaExec`; start `./gradlew telegramWebLogin`, confirm the first prompt is visible, stop it before entering anything, and record that in the ledger.
  Expected: `Gate PASSED: 6 rules, no findings`.
- [ ] **Step 5:** `./gradlew check`; `./gradlew check --dry-run | grep archgateCheck`.
  Expected: `BUILD SUCCESSFUL`; the task is listed.
- [ ] **Step 6:** Commit `refactor(e2e): split test sets by package and pass the architecture gate`.

### Task 6: Documentation and ignore rules

**Files:**
- Create: `modules/springless-integration-testng/docs/running.md`, `docs/telegram-checks.md`, `AGENTS.project.md`.
- Modify: module `.gitignore` (add `.telegram-session/`, `.telegram-web-profile/`), root `.gitignore` (remove the two module lines), any file that links the old module README.

- [ ] **Step 1:** Split the old README content: stack/health instructions → `docs/running.md`; Telegram E2E and UI manual procedures and the known limit → `docs/telegram-checks.md`. Update commands to the module wrapper and package names.
- [ ] **Step 2:** `AGENTS.project.md`: the two project rules from the spec (non-HTTP clients in `service.telegram[.web]`; offline checks in `test.framework`), Java 25 and q4j 0.17.0 as deliberate differences from the template, links to the two docs.
- [ ] **Step 3:** Root: `git grep -n 'springless-integration-testng/README'` → update each hit. `git status --short` in a tree containing both Telegram session directories shows neither.
- [ ] **Step 4:** Commit `docs(e2e): move module instructions next to the template files`.

### Task 7: CI

**Files:** `.github/workflows/test.yml`.

- [ ] **Step 1:** `build` matrix: the `integration` entry stops using a Gradle path; its step runs in `modules/springless-integration-testng`:
  `./gradlew assemble testClasses checkstyleMain checkstyleTest spotbugsMain spotbugsTest archgateCheck --no-daemon --warning-mode all --console=plain` (through `gradle-retry` with a `cd` or the action's working-directory input, whichever the pinned ci-kit version supports — read the action before choosing).
- [ ] **Step 2:** `integration-tests`: "Run integration tests" runs `./gradlew test --no-daemon --warning-mode all --console=plain` in the module directory. Paths for JUnit and Allure stay as they are.
- [ ] **Step 3:** `warm-gradle-cache`: add a step that resolves the module's dependencies with the module wrapper, so restore-mode jobs find them. Read `setup-java-gradle` at the pinned SHA to confirm which paths its cache key hashes; if the nested `libs.versions.toml`/wrapper are not part of the key, record a `Ruling:` and add them through the action's inputs, not by editing a managed file.
- [ ] **Step 4:** Check without editing managed files: Renovate dry reasoning — the `gradle/default` preset matches nested `libs.versions.toml` and `gradle-wrapper.properties` (confirm from the preset source); CodeQL `java-kotlin` build mode — if it builds only the root, note it in the PR description as a known coverage change for test code.
- [ ] **Step 5:** `actionlint .github/workflows/test.yml` if available; otherwise `python3 -c "import yaml,sys; yaml.safe_load(open('.github/workflows/test.yml'))"`.
  Expected: no errors.
- [ ] **Step 6:** Commit `ci: run the end-to-end module with its own Gradle wrapper`.

### Task 8: Whole-branch verification

- [ ] **Step 1:** Module `./gradlew clean check` against the stand → `BUILD SUCCESSFUL`.
- [ ] **Step 2:** A `build/allure-results/*-result.json` of `HealthCheckTest` has a non-empty `steps` array.
- [ ] **Step 3:** `diff gradle/allure.gradle <template v2.0.2 file>` → identical.
- [ ] **Step 4:** `copier update --vcs-ref v2.0.2 --defaults` in the module → no file changes (`git status --short` empty).
- [ ] **Step 5:** Root `./gradlew check` → `BUILD SUCCESSFUL`.
- [ ] **Step 6:** `telegramUiTest` on the stand → 4/4.
- [ ] **Step 7:** After push (only when the owner asks): `Tests` workflow green and the Allure report lists the integration tests.
