# First Telegram end-to-end test

Status: approved 2026-12-06.

## Intent

Prove automatically that the bot works end to end through real Telegram, not only that
`/health/ping` answers. A user account on the Telegram test environment sends `/start` to the test
bot and checks the bot's greeting and menu. This is the first test of its kind; it sets the shape
later Telegram tests (inline buttons, UI checks) build on.

## Background (verified manually on 2026-12-06)

- The bot works against the Telegram test environment without code changes:
  `TELEGRAM_BOT_TOKEN=<token>/test` makes `WebhookService` call `/bot<token>/test/setWebhook`, and a
  webhook behind ngrok (`https://*.ngrok-free.app/`) receives updates.
- Telegram no longer accepts the documented `99966XYYYY` test numbers (`PHONE_CODE_INVALID`).
  A user account on a real number, created in the test environment with an official app, can log
  in from a library: the code arrives, without a notification, in the "Telegram" service chat of the
  already logged-in test client. There is no SMS fallback. Losing the last open test session in the
  app means losing the account.
- Consequence: tests never log in. They reuse a saved session made by a one-time interactive login.

## Goals

- `StartCommandTest`: send `/start` to the bot as the test user; the bot's reply contains
  `Greetings, Exile` and the user's first name, and its reply keyboard contains the buttons
  `Start`, `Settings` and `Feedback`.
- A one-time interactive login task that creates the session directory.
- Running the test is an explicit, separate command against a running stack.

## Non-goals

- A CI workflow for this test (later: on-demand/nightly workflow with secrets).
- UI tests through a Telegram client (next topic, separate design).
- Inline-button scenarios.
- A test-environment flag in the bot code (`<token>/test` covers it for now).

## Anti-goals

- The existing `integration / Test` CI job must not change behavior or start needing secrets.
- No secret, phone number, session file or machine path committed (public repository).
- A test must never start an interactive login or wait for a code.

## Constraints

- Java 25, Gradle, TestNG with q4j (`dev.quokkify:*`), Allure; owner configuration via
  `system:env` and `system:properties` like `AppConfiguration`.
- TDLight Java officially supports Java 17–21+; Java 25 is unverified. Natives are per-OS
  classifiers: `macos_arm64` (local), `linux_amd64_gnu_ssl3` (CI later).
- The bot needs a public HTTPS webhook, so the test runs only against a stack started with a
  tunnel and the test bot token.

## Approaches

| Approach | Trade-off | Decision |
|---|---|---|
| TDLight Java inside `springless-integration-testng` | One stack with q4j, Allure and Gradle; native dependency, unverified on Java 25, needs one more manual login | **Chosen** by the owner |
| Telethon (Python) pytest module | Fastest, reuses the existing session; second language and test runner | Rejected |
| TestNG test calling a Telethon helper subprocess | Reuses the session, reports in TestNG; fragile coupling of two runtimes | Rejected |

## Design

1. **Spike first (throwaway).** Check that TDLight loads on Java 25 / macOS arm64, connects to the
   test datacenter, logs in with a code typed by hand, saves the session directory and restarts
   without logging in. If it fails, stop and revisit the approach.
2. **Dependencies.** TDLight BOM, `tdlight-java` and natives (`macos_arm64`,
   `linux_amd64_gnu_ssl3`), versions in `gradle/dependencies.gradle`, only in
   `springless-integration-testng`.
3. **Configuration.** New owner interface with `TG_API_ID`, `TG_API_HASH`, `TG_SESSION_DIR`,
   `E2E_TELEGRAM_BOT_USERNAME`, and a reply timeout defaulting to 30 seconds.
4. **One-time login.** Gradle task `telegramLogin` (interactive, standard input) that uses the test
   datacenter, asks for the phone number, code and optional 2FA password, and writes the session to
   `TG_SESSION_DIR`. The session directory is ignored by git.
5. **`TelegramUserClient`.** Opens an existing session only; if Telegram asks for authorization it
   fails fast with a message pointing to `telegramLogin`. Sends a text to a bot by username and
   waits for the first message from that bot newer than the sent one, returning its text and
   reply-keyboard button labels.
6. **Steps and test.** Allure-annotated steps; `StartCommandTest` in TestNG group `telegram-e2e`.
7. **Isolation.** The default `test` task excludes group `telegram-e2e`; a new task
   `telegramE2eTest` runs only that group. README documents the stand, login and run.

## Left to the builder

- Package and class names beyond those above, the exact TDLight client API calls, how labels with
  emojis are matched (substring match is acceptable), and log/Allure attachment details.
