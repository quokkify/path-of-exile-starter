# Telegram UI checks

Status: approved 2026-12-06.

## Intent

Check what a person actually sees when talking to the bot, not only what the Bot API returns. The
first Telegram E2E test (`StartCommandTest`, TDLight) proves the bot answers with the right text and
buttons; it cannot see rendering. These checks drive the Telegram web client in the test environment
and assert on the rendered chat: formatting, the reply keyboard, inline buttons and what happens when
one is pressed. They also catch a real rendering bug found while designing them (below), and the bot
fix ships with them.

## Background (verified 2026-12-06)

- Telegram Web K works against the test environment at `https://web.telegram.org/k/?test=1` with the
  owner's test account; the chat with the test bot opens at `#@<bot username>` (owner's screenshot).
- The web client logs in by phone number; the code arrives in-app, silently, in the "Telegram" service
  chat of an already logged-in test client (same as the TDLight login). The web session lives in the
  browser profile (local storage / IndexedDB), so a persistent Chrome profile keeps it.
- Rendering bug: `Constants.General.WELCOME` contains `Greetings, Exile **%s**!` and
  `SendMessageGenerator` sends it with `parseMode("Markdown")`. Legacy Markdown bold is `*text*`;
  `**` parses as empty bold spans, so the name is shown as plain text and the asterisks vanish.
  The TDLight test sees exactly that (`Greetings, Exile <name>!`, no bold entity).
- Pressing an inline button makes the bot edit the same message (`EditMessageText`), not send a new
  one. The text it edits to depends on aggregator data (e.g. `Vendor recipes are not available for
  league '…'.` when empty).
- q4j publishes `dev.quokkify:selenide:0.17.0` (same version as the rest of q4j in this project). It
  declares Selenide as an `implementation` dependency, so the consumer adds `com.codeborne:selenide`
  itself. It provides `PageSteps` / `Verification` / `Navigation`, `@PageUrl` and
  `Browser.setDefaultConfigurations()` (reads `BROWSER`, `BROWSER_SIZE` via owner config).
- No system Chrome on the owner's machine; Selenium Manager downloads Chrome for Testing on first run.

## Goals

- Three UI scenarios in TestNG group `telegram-ui`, run by a new task `telegramUiTest`:
  1. `/start` → the latest bot message shows `Greetings, Exile` and the user's first name, the name is
     rendered bold, and no literal `*` is visible.
  2. `/start` → the reply keyboard shows `Start`, `Settings`, `Feedback`.
  3. Press the reply button `Start` → the bot message `What options do you want to choose ?` shows
     inline buttons `Skills…`, `Vendor Recipes`, `Divination Recipes`; pressing `Vendor Recipes`
     edits that message (its text is no longer the question).
- A screenshot of the chat after each step attached to Allure.
- A one-time `telegramWebLogin` task: opens a headed Chrome on the persistent profile at the web
  client and waits until the owner has logged in (chat list visible), then closes.
- Bot fix: the name in the greeting is bold (`*%s*` with legacy Markdown), covered by a unit test in
  `spring-telegram-webhook`. Scenario 1 fails before the fix and passes after it.

## Non-goals

- CI for UI checks (needs a logged-in profile as a secret; later, together with the E2E workflow).
- Settings and Feedback flows, pagination, other inline buttons.
- Migrating the bot to MarkdownV2/HTML or escaping user names (separate issue; see Risks).
- Visual/pixel comparison.

## Anti-goals

- The default `test` task and the `integration / Test` CI job keep their behavior; no new secrets.
- No browser profile, phone number, session or machine path committed (public repository).
- A test never logs in or waits for a code: no profile or a logged-out profile fails fast with a hint
  to run `telegramWebLogin`.
- PR #1158 is not modified; this work is stacked on its branch.

## Constraints

- Java 25, Gradle, TestNG, q4j 0.17.0, Allure 2.35.5, AssertJ, owner config (`system:env`,
  `system:properties`).
- One Chrome process per profile at a time: UI tests run sequentially and not while
  `telegramWebLogin` or a manual Chrome uses the same profile.
- Telegram Web K markup is not a public contract; selectors are kept in one page class.

## Approaches

| Approach | Trade-off | Decision |
|---|---|---|
| q4j Selenide module (Selenide + page objects) | Same stack as q4j, typed steps, Allure-Selenide screenshots; WebDriver | **Chosen** by the owner |
| Playwright Java | Better auto-waiting and persistent contexts; a second UI stack next to q4j | Rejected |
| Drive the desktop Telegram app | Real native client; no stable automation API | Dropped early |

## Design

### Module and build

Same module as the E2E test, `modules/springless-integration-testng`:

- dependencies: `dev.quokkify:selenide:$q4j`, `com.codeborne:selenide` (version aligned with what
  q4j 0.17.0 uses), `io.qameta.allure:allure-selenide:$allure`;
- default `test` excludes groups `telegram-e2e` and `telegram-ui`;
- `telegramUiTest` (Test, group `telegram-ui`, `RETRY_COUNT=0` default, never up to date);
- `telegramWebLogin` (JavaExec, main class in `src/main`, interactive, `standardInput = System.in`);
- `.gitignore`: `modules/springless-integration-testng/.telegram-web-profile/`.

### Configuration

New owner config `TelegramUiConfiguration` (or keys added to `TelegramE2EConfiguration` — builder's
call): `TG_WEB_PROFILE_DIR` (default `.telegram-web-profile`), `TG_WEB_URL` (default
`https://web.telegram.org/k/?test=1`), `TG_WEB_HEADLESS` (default `false`), reuse
`E2E_TELEGRAM_BOT_USERNAME`, `TG_REPLY_TIMEOUT_SECONDS`. The user's first name for scenario 1 comes
from the web client (profile/settings) or a config key `E2E_TELEGRAM_USER_FIRST_NAME` — builder's
call, but it must not be hardcoded.

### Browser and session

- Chrome with `--user-data-dir=<absolute profile dir>` via `Configuration.browserCapabilities`
  (ChromeOptions), after `Browser.setDefaultConfigurations()`; `Configuration.headless` from config.
- Before tests: open the web URL; if the login screen appears (or the chat list does not within a
  short timeout), fail with `No Telegram Web session in <dir>; run ./gradlew
  :modules:springless-integration-testng:telegramWebLogin`.
- `telegramWebLogin` uses the same browser setup, headed, waits up to a few minutes for the chat
  list, prints `Logged in` and closes the browser so the profile is flushed.

### Page objects and steps (q4j style)

- `TelegramWebChatPage` (Page): message composer, send, last incoming message (text + bold spans),
  reply keyboard buttons, inline buttons of a message. All Telegram Web K selectors live here.
- `TelegramWebChatSteps` / `TelegramWebChatVerification` (PageSteps / Verification): `openChat(bot)`,
  `send(text)`, `pressReplyButton(label)`, `pressInlineButton(label)`; verifications for greeting,
  bold name, reply keyboard labels, inline button labels, message edited.
- Waiting uses q4j `Verification` timeouts (reply timeout from config), not sleeps.
- Each step attaches a screenshot (Allure-Selenide listener with screenshots on, or explicit
  attachment).

### Bot fix

`Constants.General.WELCOME`: `**%s**` → `*%s*`. Unit test asserts the generated `/start` message text
contains `*<name>*` and uses parse mode `Markdown` (in `MessageAnswerServiceTest` or a new test).
The TDLight `StartCommandTest` keeps passing (it checks plain text).

### Stand and red-then-green order

- The bot under test is the local stand from the first E2E test (README "Telegram E2E (manual)"):
  test bot token `<token>/test`, ngrok webhook, aggregator and MariaDB running.
  `E2E_TELEGRAM_BOT_USERNAME` is that test bot.
- Order: UI checks are committed first and run against the stand as it is (built from code without
  the fix): scenario 1 fails on the bold check, 2 and 3 pass. Then the bot fix is committed, the bot
  image is rebuilt from this branch, and all three pass. The owner runs both, as with the first test.
- The unit test for the fix goes into the existing
  `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/service/MessageAnswerServiceTest.java`.

### Builder calls (settled while writing)

- **Isolation.** Every scenario sends its own `/start` (scenario 3 then presses `Start`). It asserts
  only on messages that appear after its own outgoing message, never on older history. Scenarios do
  not depend on each other's order. History is not cleared.
- **Aggregator.** Scenario 3 does not depend on data: with or without recipes the bot edits the
  message to a recipe page or `Vendor recipes are not available…`. Either way the question text is
  gone.
- **First name.** It comes from the required config key `E2E_TELEGRAM_USER_FIRST_NAME`. If unset,
  the test fails fast with a message naming the key. It is not a secret, but it lives in env, not in
  the repo.
- **Dependencies.** `dev.quokkify:selenide` and `com.codeborne:selenide` are `implementation`
  (browser setup lives in `src/main` and is shared by `telegramWebLogin` and tests).
  `allure-selenide` is `testImplementation`.
- **Session check.** Wait up to 30 s for either the chat list (session OK) or the login screen (fail
  with the `telegramWebLogin` hint). If neither appears, fail with "Telegram Web did not load".
  `telegramWebLogin` waits up to 5 min.
- **Headless.** Headed by default (manual runs, owner watches). `TG_WEB_HEADLESS=true` is supported
  but not verified against Web K in this work; the README says so.

## Risks

- Names with legacy-Markdown characters (`_`, `*`, `` ` ``, `[`) can break or reject the message; this
  bug exists already and is out of scope — file an issue.
- Telegram Web K markup changes break selectors; mitigated by one page class.
- Chrome for Testing download on first run needs network.

## Left to the builder

Exact selectors, class names, whether the first name comes from the UI or config, how "message
edited" is detected (text changed from the question is enough), Selenide version alignment.
