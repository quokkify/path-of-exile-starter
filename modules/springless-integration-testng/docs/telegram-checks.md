# Telegram checks (manual)

Both sets run from this folder with the module's own wrapper. The default `test` task excludes them, and CI
does not run them. For the stack itself see [running.md](running.md).

## Telegram E2E (manual)

`StartCommandTest` (package `test.telegram.e2e`, task `telegramE2eTest`) checks the bot end to end through the
[Telegram test environment](https://core.telegram.org/bots/features#testing-your-bot): a test-environment
user sends `/start` to the test bot and expects the greeting and the `Start` / `Settings`
keyboard.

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
./gradlew telegramLogin --console=plain
```

Answer `phone`, enter the phone number, then the code from the "Telegram" service chat of the
logged-in test client. The session is written to `TG_SESSION_DIR` (git-ignored). It grants full access
to the account: keep it private.

### Start the stack against the test environment

The bot registers its webhook through the test Bot API when `/test` follows the token, and the webhook
must be a public HTTPS URL (ngrok). In `tools/docker/.env` of the repository set `TELEGRAM_BOT_TOKEN=<test bot token>/test`
and `NGROK_AUTHTOKEN`, then:

From the repository root:

```bash
cd tools/docker
docker compose up -d ngrok
NGROK_URL=$(curl -s localhost:4040/api/tunnels | python3 -c "import sys,json;print([t['public_url'] for t in json.load(sys.stdin)['tunnels'] if t['public_url'].startswith('https')][0])")
TELEGRAM_BOT_WEBHOOK="$NGROK_URL/" docker compose up -d --build --wait
```

### Run

```bash
E2E_TELEGRAM_BOT_USERNAME=<test bot username> ./gradlew telegramE2eTest
```

| Variable                    | Default             | Purpose                                      |
| --------------------------- | ------------------- | -------------------------------------------- |
| `TG_API_ID`                 | —                   | Telegram API id                              |
| `TG_API_HASH`               | —                   | Telegram API hash                            |
| `TG_SESSION_DIR`            | `.telegram-session` | Saved TDLib session, relative to this module |
| `E2E_TELEGRAM_BOT_USERNAME` | —                   | Test bot username                            |
| `TG_REPLY_TIMEOUT_SECONDS`  | `30`                | How long to wait for the bot's reply         |

## Telegram UI checks (manual)

The tests of package `test.telegram.ui` (task `telegramUiTest`) drive [Telegram Web K](https://web.telegram.org/k/?test=1)
in the test environment through Selenide (q4j `selenide` module) and check what the user sees.

`TelegramWebChatTest`:

- `/start` shows `Greetings, Exile` with the user's first name in bold and no literal `*`;
- `/start` shows the `Start` / `Settings` reply keyboard;
- `Start` shows the `Skills`, `Vendor Recipes`, `Divination Recipes` inline buttons, and pressing
  `Vendor Recipes` updates that message.

`SettingsTest`:

- choosing a league moves the star, and a new Settings message still shows the choice;
- the same for the currency.

`SectionsTest`:

- unknown text is answered with a hint and the menu keyboard;
- `/help` explains the bot;
- `« Back` turns an opened section into the section choice again;
- the Skills arrows move to the next page and back;
- the link of `Link to guide` answers with HTTP 200 (requested from the machine that runs the tests).

`SettingsTest` and `SectionsTest` change the settings of the test account: `SettingsTest` puts it back on
Standard with Chaos Orbs when it ends, `SectionsTest` leaves it on Standard. Do not run them while something
else uses the same account. The Skills checks need skill prices for Standard with more than one page.

Most scenarios attach screenshots to Allure.

### Prerequisites

- The stand from [Telegram E2E (manual)](#telegram-e2e-manual) running against the test environment, and
  the same test-environment account kept logged in to a Telegram app.
- Chrome. Without a local Chrome, Selenium Manager downloads Chrome for Testing on the first run.

### One-time login

```bash
./gradlew telegramWebLogin --console=plain
```

A Chrome window opens Telegram Web. Log in by phone number; the code arrives in the "Telegram" service
chat of the logged-in test app. The task waits up to 5 minutes for the chat list, then closes the browser.
The session stays in the Chrome profile in `TG_WEB_PROFILE_DIR` (git-ignored). It grants full access to
the account: keep it private. Only one Chrome can use the profile at a time.

### Run

```bash
E2E_TELEGRAM_BOT_USERNAME=<test bot username> E2E_TELEGRAM_USER_FIRST_NAME=<test account first name> \
  ./gradlew telegramUiTest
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
