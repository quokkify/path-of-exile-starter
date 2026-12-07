# Telegram UI checks Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** UI checks of the bot through Telegram Web K in the test environment (three scenarios, screenshots in Allure) plus the bold-name fix in the bot's greeting.

**Architecture:** In `modules/springless-integration-testng`, `src/main` holds the config, the browser setup on a persistent Chrome profile, the one-time `TelegramWebLogin` and the q4j page object / steps / verification for the Web K chat. `src/test` holds offline unit tests for the pure parts and `TelegramWebChatTest` in group `telegram-ui`, run only by `telegramUiTest`. The bot fix is a one-line constant change in `spring-telegram-webhook` with a unit test.

**Tech Stack:** Java 25, Gradle, TestNG, q4j 0.17.0 (`dev.quokkify:selenide`, `config`, `testng`), Selenide 7.19.3, Allure 2.35.5 (`allure-selenide`), AssertJ, owner config.

**Spec:** `docs/superpowers/specs/2026-12-06-telegram-ui-checks-design.md`

## Global Constraints

- Default `test` task excludes groups `telegram-e2e` and `telegram-ui`; the `integration / Test` CI job keeps its behavior and needs no new secrets.
- Nothing machine- or account-specific is committed: no profile, phone, first name, session or absolute path. `.telegram-web-profile/` is git-ignored.
- A test never logs in: no session leads to a fail with `No Telegram Web session in <dir>; run ./gradlew :modules:springless-integration-testng:telegramWebLogin`.
- Session check waits up to 30 s; `telegramWebLogin` waits up to 5 min.
- Config keys: `TG_WEB_PROFILE_DIR` (default `.telegram-web-profile`), `TG_WEB_URL` (default `https://web.telegram.org/k/?test=1`), `TG_WEB_HEADLESS` (default `false`), `E2E_TELEGRAM_USER_FIRST_NAME` (required, fail fast naming the key), plus the existing `E2E_TELEGRAM_BOT_USERNAME` and `TG_REPLY_TIMEOUT_SECONDS`.
- Exact bot copy: `Greetings, Exile`, `What options do you want to choose ?`, reply buttons `Start`, `Settings`, `Feedback`, inline buttons `Skills` (prefix; may read `Skills (1 div = N c)`), `Vendor Recipes`, `Divination Recipes`.
- Every scenario sends its own `/start` and asserts only on messages newer than its own outgoing message; no ordering between scenarios; history is not cleared.
- PR #1158's branch is not modified; this branch is stacked on it. The owner runs anything that needs the stand or a login.
- Checkstyle of the project applies (unused locals, indentation); match the module's 2-space style.

## Review Focus

1. A slow Web K load must not be reported as "no session": only the login screen yields the `telegramWebLogin` hint; nothing within 30 s yields `Telegram Web did not load`. Pinned by `WebSessionStateTest` (Task 1).
2. A relative `TG_WEB_PROFILE_DIR` must resolve against the module directory, identically for `telegramWebLogin` and `telegramUiTest` (both use the module as working dir); otherwise login writes one profile and tests read another. Pinned by `TelegramBrowserTest.profileDirIsAbsolute` (Task 1).
3. Unset `E2E_TELEGRAM_USER_FIRST_NAME` must fail before a browser opens, with the key name in the message. Pinned by `TelegramUiSettingsTest` (Task 1).
4. Stale history: a previous run's greeting or keyboard must not satisfy a check. Covered by anchoring on the sent message's `data-mid` (Task 2); reviewer checks it deliberately, since it only runs live.
5. The bold check must fail on a plain name and on visible asterisks, not only pass on bold. Covered by running scenario 1 red against the unfixed stand (Task 2, step 6).

---

### Task 1: Build, config and browser session

**Files:**
- Modify: `modules/springless-integration-testng/build.gradle`
- Modify: `.gitignore` (add `modules/springless-integration-testng/.telegram-web-profile/`)
- Create: `modules/springless-integration-testng/src/main/java/io/starter/config/TelegramUiConfiguration.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/web/TelegramUiSettings.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/web/WebSessionState.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/web/TelegramBrowser.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/web/TelegramWebLogin.java`
- Test: `modules/springless-integration-testng/src/test/java/io/starter/tests/telegram/web/WebSessionStateTest.java`, `TelegramBrowserTest.java`, `TelegramUiSettingsTest.java`

**Interfaces:**
- Produces:
  - `interface TelegramUiConfiguration extends Config`, `@Sources({"system:env","system:properties"})`, MERGE: `String profileDir()`, `String webUrl()`, `boolean headless()`, `String userFirstName()` (no default), `String botUsername()`, `int replyTimeoutSeconds()` (default 30). Keys as in Global Constraints.
  - `record TelegramUiSettings(Path profileDir, String webUrl, boolean headless, String userFirstName, String botUsername, Duration replyTimeout)` with `static TelegramUiSettings from(TelegramUiConfiguration config, Path moduleDir)`: resolves a relative profile dir against `moduleDir`, normalizes to absolute; throws `IllegalStateException("E2E_TELEGRAM_USER_FIRST_NAME is not set")` when the first name is null/blank and the same shape for `E2E_TELEGRAM_BOT_USERNAME`. A `fromEnvironment()` convenience uses `ConfigRegistry.get(...)` and `Path.of("").toAbsolutePath()`.
  - `enum WebSessionState { READY, LOGGED_OUT, NOT_LOADED }` with `static WebSessionState of(boolean chatListVisible, boolean loginScreenVisible)` (chat list wins; neither means `NOT_LOADED`).
  - `final class TelegramBrowser`: `static void configure(TelegramUiSettings settings)` calls `Browser.setDefaultConfigurations()`, then sets `Configuration.headless`, `Configuration.screenshots = false`, `Configuration.holdBrowserOpen = false`, and puts `ChromeOptions` with `--user-data-dir=<absolute profile dir>` into `Configuration.browserCapabilities`; `static ChromeOptions chromeOptions(Path profileDir)` (unit-testable); `static WebSessionState awaitSession(Duration timeout)` opens nothing, polls the current page for chat list / login screen until the timeout; `static void openAndRequireSession(TelegramUiSettings settings)` opens `webUrl`, calls `awaitSession(Duration.ofSeconds(30))`, throws `IllegalStateException` with the exact no-session message (Global Constraints, `<dir>` = profile dir) on `LOGGED_OUT` and `"Telegram Web did not load within 30s"` on `NOT_LOADED`.
  - `TelegramWebLogin.main(String[])`: `configure` with `headless` forced false, open `webUrl`, print instructions, `awaitSession(Duration.ofMinutes(5))` until `READY`, print `Logged in to Telegram Web; profile saved in <dir>`, `Selenide.closeWebDriver()`; exit non-zero with a message when it times out.
- Selectors (`TelegramBrowser`): chat list `#chatlist-container` or `.chatlist`; login screen `.page-sign, .page-signQR`. Starting points; confirm against the live client during Task 2 and keep them as constants in this class.

- [ ] **Step 1: Write the failing offline tests**

```java
// WebSessionStateTest
assertThat(WebSessionState.of(true, false)).isEqualTo(WebSessionState.READY);
assertThat(WebSessionState.of(true, true)).isEqualTo(WebSessionState.READY);
assertThat(WebSessionState.of(false, true)).isEqualTo(WebSessionState.LOGGED_OUT);
assertThat(WebSessionState.of(false, false)).isEqualTo(WebSessionState.NOT_LOADED);

// TelegramBrowserTest.profileDirIsAbsolute
ChromeOptions options = TelegramBrowser.chromeOptions(Path.of("/x/module/.telegram-web-profile"));
assertThat(options.asMap().toString()).contains("--user-data-dir=/x/module/.telegram-web-profile");

// TelegramUiSettingsTest (config built with ConfigFactory.create(TelegramUiConfiguration.class, Map.of(...)))
//  relativeProfileResolvesAgainstModuleDir: profileDir == Path.of("/x/module/.telegram-web-profile")
//  absoluteProfileIsKept: TG_WEB_PROFILE_DIR=/abs/p -> Path.of("/abs/p")
//  missingFirstNameFailsNamingTheKey:
assertThatThrownBy(() -> TelegramUiSettings.from(configWithout("E2E_TELEGRAM_USER_FIRST_NAME"), Path.of("/x/module")))
    .isInstanceOf(IllegalStateException.class).hasMessageContaining("E2E_TELEGRAM_USER_FIRST_NAME");
//  defaults: webUrl == "https://web.telegram.org/k/?test=1", headless == false, replyTimeout == 30s
```

Keep the `ConfigFactory.create(..., Map)` approach so tests do not depend on the machine's env.

- [ ] **Step 2: Run them, expect compile failure**

Run: `./gradlew :modules:springless-integration-testng:test --tests 'io.starter.tests.telegram.web.*'`
Expected: FAIL, classes do not exist.

- [ ] **Step 3: Build changes**

In `build.gradle`: `implementation("dev.quokkify:selenide:$q4j")`, `implementation("com.codeborne:selenide:7.19.3")` (add `selenide = '7.19.3'` to `ext` in `gradle/dependencies.gradle`), `testImplementation("io.qameta.allure:allure-selenide:$allure")`. Default `test` excludes both groups. Register `telegramUiTest` like `telegramE2eTest` (group `telegram-ui`, `RETRY_COUNT` default `0`, `outputs.upToDateWhen { false }`, `workingDir = projectDir`). Register `telegramWebLogin` like `telegramLogin` (main class `io.starter.telegram.web.TelegramWebLogin`, `workingDir = projectDir`). Add the `.gitignore` line.

- [ ] **Step 4: Implement the five main classes per the Interfaces block**

- [ ] **Step 5: Run the module checks**

Run: `./gradlew :modules:springless-integration-testng:check`
Expected: BUILD SUCCESSFUL; the new offline tests pass, plus the existing 12; checkstyle clean. `ciKitResolveDependencies` (if part of `check`) resolves selenide.

- [ ] **Step 6: Owner logs in once (stop: owner action)**

Owner runs `./gradlew :modules:springless-integration-testng:telegramWebLogin` and logs in to the test account in the opened Chrome (code arrives in the "Telegram" service chat of the test app).
Expected: `Logged in to Telegram Web; profile saved in …`; `git status` does not list the profile.

- [ ] **Step 7: Commit**

```bash
git add .gitignore gradle/dependencies.gradle modules/springless-integration-testng
git commit -m "test: add Telegram Web session for UI checks"
```

### Task 2: Chat page object and the three UI scenarios

**Files:**
- Create: `modules/springless-integration-testng/src/main/java/io/starter/telegram/web/TelegramWebChatPage.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/steps/TelegramWebChatSteps.java`
- Create: `modules/springless-integration-testng/src/main/java/io/starter/steps/TelegramWebChatVerification.java`
- Create: `modules/springless-integration-testng/src/test/java/io/starter/tests/telegram/web/TelegramWebChatTest.java`
- Create: `modules/springless-integration-testng/src/test/java/io/starter/tests/telegram/web/ChatScreenshots.java`

**Interfaces:**
- Consumes: `TelegramUiSettings.fromEnvironment()`, `TelegramBrowser.configure(..)`, `TelegramBrowser.openAndRequireSession(..)` (Task 1).
- Produces:
  - `TelegramWebChatPage implements dev.quokkify.impl.Page`: `void openChat(String webUrl, String botUsername)` (navigates to `<webUrl>#@<bot>`), `void send(String text)`, `long lastOutgoingMid()`, `SelenideElement incomingAfter(long mid)` (first incoming bubble with `data-mid` greater than `mid`), `SelenideElement bubble(long mid)`, `long mid(SelenideElement bubble)`, `ElementsCollection replyKeyboardButtons()`, `ElementsCollection inlineButtons(SelenideElement bubble)`, `void pressReplyButton(String label)` (button whose text contains `label`), `void pressInlineButton(SelenideElement bubble, String label)`. All selectors are constants here; starting points: composer `.input-message-input[contenteditable=true]`, bubble `.bubble[data-mid]`, incoming `.bubble.is-in`, outgoing `.bubble.is-out`, message text `.message`, bold `strong`, reply keyboard `.reply-keyboard button`, inline buttons `.reply-markup-button`. Confirm each on the live client.
  - `TelegramWebChatSteps extends PageSteps<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage>`, constructor `(TelegramUiSettings settings)`: `@Step openChat()`, `@Step("Send \"{text}\"") send(String text)` (records the sent mid), `@Step pressReplyButton(String label)` (also records the mid of the outgoing button message), `@Step pressInlineButton(String label)` on the latest reply, `long lastReplyMid()`.
  - `TelegramWebChatVerification extends Verification<...>`, default timeout = settings reply timeout: `replyContains(String text)`, `replyShowsBold(String text)` (a `strong` inside the reply's message text has exactly `text`), `replyHasNoVisibleAsterisks()`, `replyKeyboardContains(String... labels)`, `replyInlineButtonsContain(String... labels)` (contains-match per label), `messageNoLongerContains(long mid, String text)`. Each is an Allure `@Step` and waits via the Verification timeout.
  - `ChatScreenshots.attach(String name)`: `Allure.addAttachment(name, "image/png", ...)` from `Selenide.screenshot(OutputType.BYTES)`.

- [ ] **Step 1: Write `TelegramWebChatTest` (group `telegram-ui`, `@Epic("Telegram") @Feature("Web UI")`)**

`@BeforeClass(groups)`: settings, `TelegramBrowser.configure`, `SelenideLogger.addListener("AllureSelenide", new AllureSelenide().screenshots(true).savePageSource(false))`, `openAndRequireSession`, steps `openChat()`. `@AfterClass(alwaysRun)`: `Selenide.closeWebDriver()`, remove the listener. After each step call `ChatScreenshots.attach("<step>")`.

```java
@Test(groups = GROUP, description = "/start greeting shows the user's name in bold")
void greetingShowsNameInBold() {
  steps.send("/start").verify()
      .replyContains("Greetings, Exile").replyShowsBold(settings.userFirstName()).replyHasNoVisibleAsterisks();
}

@Test(groups = GROUP, description = "/start shows the main reply keyboard")
void startShowsReplyKeyboard() {
  steps.send("/start").verify().replyKeyboardContains("Start", "Settings", "Feedback");
}

@Test(groups = GROUP, description = "Start shows inline options and pressing one updates the message")
void startOptionsUpdateMessage() {
  steps.send("/start").pressReplyButton("Start").verify()
      .replyContains("What options do you want to choose ?")
      .replyInlineButtonsContain("Skills", "Vendor Recipes", "Divination Recipes").backToSteps();
  long question = steps.lastReplyMid();
  steps.pressInlineButton("Vendor Recipes").verify()
      .messageNoLongerContains(question, "What options do you want to choose ?");
}
```

- [ ] **Step 2: Implement page, steps and verification per the Interfaces block**

- [ ] **Step 3: Offline gate**

Run: `./gradlew :modules:springless-integration-testng:check`
Expected: BUILD SUCCESSFUL; `TelegramWebChatTest` is not run (excluded group).

- [ ] **Step 4: Missing session fails fast**

Run: `TG_WEB_PROFILE_DIR=$(mktemp -d) E2E_TELEGRAM_USER_FIRST_NAME=x E2E_TELEGRAM_BOT_USERNAME=x ./gradlew :modules:springless-integration-testng:telegramUiTest`
Expected: FAIL within ~30 s with `No Telegram Web session in …; run ./gradlew :modules:springless-integration-testng:telegramWebLogin`.

- [ ] **Step 5: Calibrate selectors against the live client**

With the owner's profile (Task 1 step 6) and the stand running, run `telegramUiTest` headed; fix selectors in the page class until scenarios 2 and 3 pass.
Expected: scenarios 2 and 3 PASS.

- [ ] **Step 6: Red run against the unfixed bot**

Run: `telegramUiTest` against the stand as it is.
Expected: `greetingShowsNameInBold` FAILS on the bold check (no `strong` with the first name); the other two PASS. Allure has a screenshot per step. Record the failure line in the ledger.

- [ ] **Step 7: Commit**

```bash
git add modules/springless-integration-testng
git commit -m "test: add Telegram Web UI checks for the bot menu"
```

### Task 3: Bold name in the greeting

**Files:**
- Modify: `modules/spring-telegram-webhook/src/main/java/io/starter/constants/Constants.java` (`WELCOME`)
- Test: `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/service/MessageAnswerServiceTest.java`

**Interfaces:**
- Consumes: `MessageAnswerService.onFirstStart(Message)` (existing).

- [ ] **Step 1: Write the failing test `greetingRendersNameInLegacyMarkdownBold`**

```java
Message message = mock(Message.class);
User from = mock(User.class);
when(from.getFirstName()).thenReturn("Exile");
when(message.getFrom()).thenReturn(from);
when(message.getChatId()).thenReturn(1L);

SendMessage actual = service.onFirstStart(message);

assertThat(actual.getParseMode()).isEqualTo("Markdown");
assertThat(actual.getText()).contains("Greetings, Exile *Exile*!").doesNotContain("**");
```

- [ ] **Step 2: Run, expect failure**

Run: `./gradlew :modules:spring-telegram-webhook:test --tests '*MessageAnswerServiceTest'`
Expected: FAIL; actual text contains `**Exile**`.

- [ ] **Step 3: Change `**%s**` to `*%s*` in `Constants.General.WELCOME`**

- [ ] **Step 4: Run the module tests**

Run: `./gradlew :modules:spring-telegram-webhook:check`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 5: Commit**

```bash
git add modules/spring-telegram-webhook
git commit -m "fix: show the user's name in bold in the /start greeting"
```

- [ ] **Step 6: Green run on the rebuilt bot (stop: owner action for the stand)**

Rebuild and restart only the bot service of compose project `poe-e2e-tg` from this worktree's code (same `.env` and ngrok as now), then run `telegramUiTest` and `telegramE2eTest`.
Expected: all three UI scenarios PASS; `StartCommandTest` still PASSES.

### Task 4: README

**Files:**
- Modify: `modules/springless-integration-testng/README.md` (new section `## Telegram UI checks (manual)` after the E2E section)

- [ ] **Step 1: Write the section**

Cover: prerequisites (the E2E stand; Chrome for Testing is downloaded on first run), one-time `telegramWebLogin` and where the profile lives (git-ignored, grants full account access, one Chrome per profile at a time), run command for `telegramUiTest`, config table with the keys from Global Constraints, headless note (`TG_WEB_HEADLESS=true` supported but not verified against Web K), and that a missing session fails with the `telegramWebLogin` hint.

- [ ] **Step 2: Verify and commit**

Run: `./gradlew :modules:springless-integration-testng:check`
Expected: BUILD SUCCESSFUL.

```bash
git add modules/springless-integration-testng/README.md
git commit -m "docs: describe the manual Telegram UI checks"
```
