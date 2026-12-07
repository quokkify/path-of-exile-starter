# First Telegram E2E Test Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A TestNG test in `springless-integration-testng` that, as a Telegram test-environment user, sends `/start` to the test bot and checks the greeting and reply keyboard.

**Architecture:** TDLight Java (TDLib) user client on the test datacenter, opened only from a saved session that a one-time interactive Gradle task creates. A thin `TelegramUserClient` sends a text to a bot and waits for the bot's next message; pure helpers turn TDLib messages into a `BotReply`. The test lives in TestNG group `telegram-e2e`, excluded from the default `test` task and run by a separate `telegramE2eTest` task.

**Tech Stack:** Java 25, Gradle, TestNG 7.12 + q4j 0.17.0 listeners, Allure, TDLight Java `3.5.9+td.1.8.68` (BOM `it.tdlight:tdlight-java-bom`), AssertJ.

**Spec:** `docs/superpowers/specs/2026-12-06-telegram-e2e-first-test-design.md`

## Global Constraints

- Public repository: no secret, phone number, session file, `api_id`/`api_hash` or machine path committed.
- The existing `integration / Test` CI job (`:modules:springless-integration-testng:test`) keeps its behavior and needs no new environment variables.
- Tests never log in interactively and never wait for a login code; missing or invalid session → fail fast.
- TDLight is not on Maven Central: repository `https://mvn.mchv.eu/repository/mchv`, restricted with `includeGroup 'it.tdlight'`.
- Natives: `tdlight-natives` classifiers `macos_arm64` and `linux_amd64_gnu_ssl3`, `runtimeOnly`.
- Configuration keys (env or system property): `TG_API_ID`, `TG_API_HASH`, `TG_SESSION_DIR` (default `.telegram-session`, relative to the module directory, git-ignored), `E2E_TELEGRAM_BOT_USERNAME`, `TG_REPLY_TIMEOUT_SECONDS` (default `30`).
- Expected bot copy (from `Constants.General.WELCOME` and `MessageState`): text contains `Greetings, Exile` and the user's first name; keyboard labels contain `Start`, `Settings`, `Feedback` (labels carry emoji prefixes; match by substring).
- Spike decision (planner's call): the throwaway spike from the spec is folded into Task 1 as a hard gate — its code would be identical to the login task. If the Task 1 gate fails, stop and report; do not continue to Task 2.

## Review Focus

1. Stale messages: the chat already holds earlier bot replies; only a bot message sent after our `/start` counts (Task 2 test `ignoresMessagesOlderThanSent`).
2. Our own outgoing message arrives as `UpdateNewMessage` too; it must not count as the reply (Task 2 test `ignoresOutgoingMessages`).
3. Bot silent or webhook down: the wait ends at the timeout with an error naming the bot and the timeout, not a hang (Task 3, manual check with the stack stopped).
4. Missing or expired session: `TelegramUserClient.open` fails within seconds with a message that names `telegramLogin` (Task 3, manual check with an empty `TG_SESSION_DIR`).
5. Default `test` task without any `TG_*` variables still passes and does not touch TDLib (Task 3 step "default test unaffected").

---

### Task 1: TDLight dependency, configuration and one-time login (gate)

**Files:**
- Modify: `gradle/dependencies.gradle` (add `tdlight = '3.5.9+td.1.8.68'` to `ext`)
- Modify: `modules/springless-integration-testng/build.gradle`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/config/TelegramE2EConfiguration.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/TelegramSettings.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/TelegramLogin.java`
- Modify: `.gitignore` (add `modules/springless-integration-testng/.telegram-session/`)

**Interfaces:**
- Produces: `TelegramE2EConfiguration` (owner `Config`, sources `system:env`, `system:properties`, `LoadType.MERGE`) with `int apiId()`, `String apiHash()`, `String sessionDir()`, `String botUsername()`, `int replyTimeoutSeconds()`.
- Produces: `TelegramSettings.create(TelegramE2EConfiguration config) -> it.tdlight.client.TDLibSettings` — `APIToken(apiId, apiHash)`, `setUseTestDatacenter(true)`, database dir `<sessionDir>/data`, downloads dir `<sessionDir>/downloads`.
- Produces: Gradle task `telegramLogin` (`JavaExec`, main class `io.starter.telegram.TelegramLogin`, `standardInput = System.in`, `workingDir` = module dir, `jvmArgs '--enable-native-access=ALL-UNNAMED'`).

- [ ] **Step 1: Add the repository and dependencies** in the module `build.gradle`: `repositories { maven { url = 'https://mvn.mchv.eu/repository/mchv'; content { includeGroup 'it.tdlight' } } }`; `implementation platform("it.tdlight:tdlight-java-bom:$tdlight")`, `implementation 'it.tdlight:tdlight-java'`, `runtimeOnly` `it.tdlight:tdlight-natives` with classifiers `macos_arm64` and `linux_amd64_gnu_ssl3`; `testImplementation("org.assertj:assertj-core:$assertJ")`.
- [ ] **Step 2: Resolve** — Run: `./gradlew :modules:springless-integration-testng:dependencies --configuration runtimeClasspath | grep tdlight` — Expected: `tdlight-java` and both `tdlight-natives` resolved, no FAILED.
- [ ] **Step 3: Implement** `TelegramE2EConfiguration`, `TelegramSettings.create(...)` and `TelegramLogin.main(String[] args)`. `TelegramLogin`: `Init.init()`, build a client from `SimpleTelegramClientFactory().builder(TelegramSettings.create(config))` with `AuthenticationSupplier.consoleLogin()`, wait for `getMeAsync()` (5 minutes), print only `Logged in as <firstName> (id <id>)`, close. Never print the phone number. `consoleLogin()` is taken from the TDLight README and not yet verified against `3.5.9`; if it is absent, use the console-interactive `AuthenticationSupplier` that the library provides in that version.
- [ ] **Step 4: Register `telegramLogin`** in the module `build.gradle` as in Interfaces.
- [ ] **Step 5: Static checks** — Run: `./gradlew :modules:springless-integration-testng:check -x :modules:springless-integration-testng:test` — Expected: BUILD SUCCESSFUL (checkstyle, spotbugs clean).
- [ ] **Step 6: GATE — owner logs in on Java 25 / macOS arm64.** The owner runs, in their own terminal with `TG_API_ID`/`TG_API_HASH` exported: `./gradlew :modules:springless-integration-testng:telegramLogin --console=plain`, enters the phone of the test-environment account and the code from the "Telegram" service chat of the logged-in test client (no notification, no SMS). Expected: `Logged in as …`; `.telegram-session/data` exists. Then rerun the same command — Expected: `Logged in as …` without any prompt (session reused). If the native library fails to load or login fails: stop and report the exact error.
- [ ] **Step 7: Confirm the session is ignored** — Run: `git status --short` — Expected: no `.telegram-session` entry.
- [ ] **Step 8: Commit** — `git add gradle/dependencies.gradle modules/springless-integration-testng .gitignore && git commit -m "test: add TDLight test-environment login for Telegram E2E"`

### Task 2: Bot reply model and matching (unit-tested)

**Files:**
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/BotReply.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/BotReplies.java`
- Test: `modules/springless-integration-testng/src/test/java/io/starter/tests/telegram/BotRepliesTest.java`

**Interfaces:**
- Produces: `record BotReply(String text, List<String> buttons)`.
- Produces: `BotReplies.isReplyFrom(TdApi.Message message, long botChatId, long afterMessageId) -> boolean` — true only when `message.chatId == botChatId`, `!message.isOutgoing`, `message.id > afterMessageId`.
- Produces: `BotReplies.toReply(TdApi.Message message) -> BotReply` — text from `MessageText.text.text` (empty string for other content); buttons from `ReplyMarkupShowKeyboard.rows[][].text` and `ReplyMarkupInlineKeyboard.rows[][].text`, row-major; empty list when no markup.

- [ ] **Step 1: Write the failing tests** (plain TestNG, no group, build `TdApi` objects in code):
  - `acceptsIncomingBotMessageAfterSent`: chat 42, incoming, id 11, after 10 → `true`.
  - `ignoresMessagesOlderThanSent`: id 9, after 10 → `false`.
  - `ignoresOutgoingMessages`: `isOutgoing = true`, id 11 → `false`.
  - `ignoresOtherChats`: chat 43 → `false`.
  - `extractsTextAndReplyKeyboard`: `MessageText("👋\nGreetings, Exile Yaraslau!")` + `ReplyMarkupShowKeyboard` rows `[["🎗 Start","⚙ Settings"],["Feedback"]]` → `new BotReply("👋\nGreetings, Exile Yaraslau!", List.of("🎗 Start","⚙ Settings","Feedback"))`.
  - `extractsInlineKeyboard`: `ReplyMarkupInlineKeyboard` with one row `["Skills","Vendor recipes"]` → buttons `["Skills","Vendor recipes"]`.
  - `nonTextMessageHasEmptyTextAndNoButtons`: `MessagePhoto` content, no markup → `new BotReply("", List.of())`.
- [ ] **Step 2: Run to verify they fail** — Run: `./gradlew :modules:springless-integration-testng:test --tests '*BotRepliesTest'` — Expected: compilation failure (`BotReplies` missing).
- [ ] **Step 3: Implement** `BotReply` and `BotReplies` per Interfaces.
- [ ] **Step 4: Run to verify they pass** — same command — Expected: 7 passed. If constructing `TdApi` objects requires the native library, call `it.tdlight.Init.init()` in a `@BeforeClass` and note it.
- [ ] **Step 5: Commit** — `git commit -m "test: map TDLib messages to bot replies"`

### Task 3: User client, steps and `/start` E2E test

**Files:**
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/TelegramUserClient.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/steps/TelegramBotSteps.java`
- Create: `modules/springless-integration-testng/src/test/java/io/starter/tests/telegram/StartCommandTest.java`
- Modify: `modules/springless-integration-testng/build.gradle` (test task groups, `telegramE2eTest`)
- Modify: `modules/springless-integration-testng/README.md`

**Interfaces:**
- Consumes: `TelegramE2EConfiguration`, `TelegramSettings.create`, `BotReply`, `BotReplies` (Tasks 1–2).
- Produces: `TelegramUserClient implements AutoCloseable`:
  - `static TelegramUserClient open(TelegramE2EConfiguration config)` — builds the client with an `AuthenticationSupplier` whose future fails with `IllegalStateException("No Telegram session in <sessionDir>; run ./gradlew :modules:springless-integration-testng:telegramLogin")`; also fails the same way if `UpdateAuthorizationState` reaches `AuthorizationStateWaitPhoneNumber`/`WaitCode`; waits for `AuthorizationStateReady` at most 30 s. Registers the `UpdateNewMessage` handler before `build(...)` and buffers messages in a `LinkedBlockingQueue`.
  - `TdApi.User me()`.
  - `BotReply sendAndAwaitReply(String botUsername, String text, Duration timeout)` — `SearchPublicChat(botUsername)`, `sendMessage(req, true)` (returns the final sent message id), then poll the queue until `BotReplies.isReplyFrom(...)`; on timeout throw `AssertionError("No reply from @<bot> within <n>s")`.
- Produces: `TelegramBotSteps(TelegramUserClient client, String botUsername, Duration timeout)` with `@Step("Send \"{text}\" to the bot") BotReply send(String text)`.
- Produces: Gradle: default `test` → `useTestNG { excludeGroups 'telegram-e2e' }`; `telegramE2eTest` (`Test`, test source set classes/classpath, `useTestNG { includeGroups 'telegram-e2e' }`, `jvmArgs '--enable-native-access=ALL-UNNAMED'`, `outputs.upToDateWhen { false }`, `environment 'RETRY_COUNT', System.getenv('RETRY_COUNT') ?: '0'`).

- [ ] **Step 1: Write the E2E test** `StartCommandTest` (`@Epic("Telegram")`, `@Feature("/start")`, `groups = "telegram-e2e"`), client opened in `@BeforeClass`, closed in `@AfterClass(alwaysRun = true)`:
  ```java
  @Test(groups = "telegram-e2e", description = "/start greets the user and shows the main menu")
  void startGreetsUserWithMainMenu() {
    BotReply reply = steps.send("/start");
    assertThat(reply.text()).contains("Greetings, Exile").contains(client.me().firstName);
    assertThat(reply.buttons()).anySatisfy(b -> assertThat(b).contains("Start"))
        .anySatisfy(b -> assertThat(b).contains("Settings"))
        .anySatisfy(b -> assertThat(b).contains("Feedback"));
  }
  ```
- [ ] **Step 2: Implement** `TelegramUserClient`, `TelegramBotSteps` and the Gradle task changes per Interfaces.
- [ ] **Step 3: Default test unaffected** — Run, with no `TG_*` variables set: `./gradlew :modules:springless-integration-testng:test --tests '*BotRepliesTest'` — Expected: 7 passed, `StartCommandTest` not executed.
- [ ] **Step 4: Run E2E against the running stand** (stack up with the test bot token `…/test` and ngrok, as in the README section of this task). Run: `TG_API_ID=… TG_API_HASH=… E2E_TELEGRAM_BOT_USERNAME=poe_testing_bot ./gradlew :modules:springless-integration-testng:telegramE2eTest` — Expected: `startGreetsUserWithMainMenu PASSED`; bot log shows `Telegram has catch message`.
- [ ] **Step 5: Failure modes (Review Focus 3–4)** — (a) `TG_SESSION_DIR=/nonexistent-empty-dir` → fails within ~30 s with the `telegramLogin` message; (b) stop `spring-telegram-webhook` → fails after 30 s with `No reply from @poe_testing_bot within 30s`. Restart the service afterwards.
- [ ] **Step 6: README** — add a "Telegram E2E (manual)" section: what it checks; prerequisites (test-environment account, test bot, `api_id`/`api_hash` from my.telegram.org, never log out of the last test session in the app); stack start with `TELEGRAM_BOT_TOKEN=<token>/test` and the ngrok URL; one-time `telegramLogin`; run `telegramE2eTest`; configuration table with the five keys and defaults.
- [ ] **Step 7: Full module check** — Run: `./gradlew :modules:springless-integration-testng:check -x :modules:springless-integration-testng:test` — Expected: BUILD SUCCESSFUL.
- [ ] **Step 8: Scan for leaks and placeholders** — Run: `git diff origin/main --stat && git diff origin/main | grep -nE '[0-9]{6,}:[A-Za-z0-9_-]{30,}|api_hash *=|\+[0-9]{10,}|/Users/|TODO|FIXME|\.only|@Ignore|enabled *= *false'` — Expected: no matches.
- [ ] **Step 9: Commit** — `git commit -m "test: add Telegram /start end-to-end test on the test environment"`
