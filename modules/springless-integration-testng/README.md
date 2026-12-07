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

## Telegram E2E (manual)

`StartCommandTest` (TestNG group `telegram-e2e`) checks the bot end to end through the
[Telegram test environment](https://core.telegram.org/bots/features#testing-your-bot): a test-environment
user sends `/start` to the test bot and expects the greeting and the `Start` / `Settings` / `Feedback`
keyboard. The default `test` task excludes this group; CI does not run it.

The user side is a [TDLight Java](https://github.com/tdlight-team/tdlight-java) (TDLib) client. It only
reuses a saved session and never logs in by itself.

### Prerequisites

- A test-environment user account on a real phone number, created with an official Telegram app.
  The documented `99966XYYYY` test numbers are no longer accepted by Telegram.
- Keep that account logged in to the test server in a Telegram app. The test environment sends login
  codes only to the app (no SMS), silently, into the "Telegram" service chat; without an open session
  you cannot log in again.
- A test bot created with @BotFather in the test environment.
- `api_id` and `api_hash` from <https://my.telegram.org> (API development tools).
- JDK 25.

### One-time login

```bash
export TG_API_ID=... TG_API_HASH=...
./gradlew :modules:springless-integration-testng:telegramLogin --console=plain
```

Answer `phone`, enter the phone number, then the code from the "Telegram" service chat of the
logged-in test client. The session is written to `TG_SESSION_DIR` (git-ignored). It grants full access
to the account: keep it private.

### Start the stack against the test environment

The bot registers its webhook through the test Bot API when `/test` follows the token, and the webhook
must be a public HTTPS URL (ngrok). In `tools/docker/.env` set `TELEGRAM_BOT_TOKEN=<test bot token>/test`
and `NGROK_AUTHTOKEN`, then:

```bash
cd tools/docker
docker compose up -d ngrok
NGROK_URL=$(curl -s localhost:4040/api/tunnels | python3 -c "import sys,json;print([t['public_url'] for t in json.load(sys.stdin)['tunnels'] if t['public_url'].startswith('https')][0])")
TELEGRAM_BOT_WEBHOOK="$NGROK_URL/" docker compose up -d --build --wait
```

### Run

```bash
E2E_TELEGRAM_BOT_USERNAME=<test bot username> ./gradlew :modules:springless-integration-testng:telegramE2eTest
```

| Variable                    | Default             | Purpose                                      |
| --------------------------- | ------------------- | -------------------------------------------- |
| `TG_API_ID`                 | —                   | Telegram API id                              |
| `TG_API_HASH`               | —                   | Telegram API hash                            |
| `TG_SESSION_DIR`            | `.telegram-session` | Saved TDLib session, relative to this module |
| `E2E_TELEGRAM_BOT_USERNAME` | —                   | Test bot username                            |
| `TG_REPLY_TIMEOUT_SECONDS`  | `30`                | How long to wait for the bot's reply         |

## Telegram UI checks (manual)

`TelegramWebChatTest` (TestNG group `telegram-ui`) drives [Telegram Web K](https://web.telegram.org/k/?test=1)
in the test environment through Selenide (q4j `selenide` module) and checks what the user sees:

- `/start` shows `Greetings, Exile` with the user's first name in bold and no literal `*`;
- `/start` shows the `Start` / `Settings` / `Feedback` reply keyboard;
- `Start` shows the `Skills`, `Vendor Recipes`, `Divination Recipes` inline buttons, and pressing
  `Vendor Recipes` updates that message.

Each scenario attaches screenshots to Allure. The default `test` task excludes this group; CI does not run it.

### Prerequisites

- The stand from [Telegram E2E (manual)](#telegram-e2e-manual) running against the test environment, and
  the same test-environment account kept logged in to a Telegram app.
- Chrome. Without a local Chrome, Selenium Manager downloads Chrome for Testing on the first run.

### One-time login

```bash
./gradlew :modules:springless-integration-testng:telegramWebLogin --console=plain
```

A Chrome window opens Telegram Web. Log in by phone number; the code arrives in the "Telegram" service
chat of the logged-in test app. The task waits up to 5 minutes for the chat list, then closes the browser.
The session stays in the Chrome profile in `TG_WEB_PROFILE_DIR` (git-ignored). It grants full access to
the account: keep it private. Only one Chrome can use the profile at a time.

### Run

```bash
E2E_TELEGRAM_BOT_USERNAME=<test bot username> E2E_TELEGRAM_USER_FIRST_NAME=<test account first name> \
  ./gradlew :modules:springless-integration-testng:telegramUiTest
```

Without a session the run fails within about 30 seconds and points to `telegramWebLogin`. Run against a
settled bot: right after a bot restart Telegram may deliver earlier, unanswered messages, and a late
reply to one of them can be taken for the reply to the current step.

| Variable                       | Default                              | Purpose                                         |
| ------------------------------ | ------------------------------------ | ----------------------------------------------- |
| `E2E_TELEGRAM_BOT_USERNAME`    | —                                    | Test bot username                               |
| `E2E_TELEGRAM_USER_FIRST_NAME` | —                                    | First name of the test account (bold check)     |
| `TG_WEB_PROFILE_DIR`           | `.telegram-web-profile`              | Chrome profile with the session, module-relative |
| `TG_WEB_URL`                   | `https://web.telegram.org/k/?test=1` | Telegram Web K in the test environment          |
| `TG_WEB_HEADLESS`              | `false`                              | Headless Chrome                                 |
| `TG_REPLY_TIMEOUT_SECONDS`     | `30`                                 | How long to wait for the bot's reply            |
