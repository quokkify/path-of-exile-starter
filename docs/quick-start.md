# Quick Start

## Prerequisites

- Java 25
- Docker + Docker Compose
- Telegram bot token and webhook URL

## Configure environment

Create or update `.env` in project root and define bot settings:

```bash
TELEGRAM_BOT_TOKEN=<your_bot_token>
TELEGRAM_BOT_WEBHOOK=<public_https_webhook_url>
```

Configuration keys are read by `BotConfiguration` from environment variables.

### Feedback (optional)

The `Feedback` button of the bot's menu delivers one message from a user to a chat of yours. It is shown only
when the chat is configured:

```bash
TELEGRAM_FEEDBACK_CHAT_ID=<chat_id>
```

1. Create a private Telegram group and add the bot to it. Do not share an invite link: everyone in the group
   reads the feedback together with the sender's name, username and id.
2. Find the group's id. The bot must be stopped for this, because a running bot holds the webhook and
   `getUpdates` then answers `409 Conflict`. With `TELEGRAM_BOT_TOKEN` exported in the shell:

   ```bash
   curl -s "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/deleteWebhook"
   # now send /start@<your_bot_username> in the group, then:
   curl -s "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/getUpdates"
   ```

   The id is `message.chat.id` of that update: a negative number. Use `curl` with the variable, not a browser,
   so that the token does not stay in the browser history. Do not add third-party "chat id" bots to this group.
3. Put the id into `.env` and start the bot; it registers its webhook again.

A value that is not a number stops the bot at start-up with a message naming the variable. If Telegram later
converts the group into a supergroup, its id changes (it starts with `-100`) and the variable must be updated:
until then users get "could not be delivered". Inside that group the bot answers only its commands and menu
buttons, never other messages.

## Run locally

Start services and Spring apps with the helper script:

```bash
bash tools/scripts/dev/run_app.sh
```

Stop all local services:

```bash
bash tools/scripts/dev/stop_app.sh
```

## Manual Docker run (alternative)

```bash
docker compose \
  -f tools/docker/docker-compose.yml \
  -f tools/docker/docker-compose.override.yml \
  up -d --quiet-pull spring-webflux-aggregator spring-telegram-webhook
```

## Upgrading an existing local setup

If you already ran the stack before the application hardening change:

- Recreate the volumes: `cd tools/docker && docker compose down -v`. The database users are created only on the first start of an empty data directory, so run this also if the first database start failed.
- New required environment variables (the dev override supplies local defaults):
  - `TELEGRAM_BOT_SECRET_TOKEN` for the webhook (1-256 characters from `A-Za-z0-9_-`); the dev default is `local-dev-secret`.
  - `DATABASE_USER` and `DATABASE_PASSWORD` for apps started from an IDE; the dev defaults are `poe_app` / `dev-app-password`.
- Root on port 3306 now uses `dev-root-password` instead of `root`/`root`. Applications no longer use root.
- The webhook container exits at startup unless `TELEGRAM_BOT_TOKEN` is a valid bot token and `TELEGRAM_BOT_WEBHOOK` is an `https://` URL (for local development, the ngrok URL).

## Next step

After startup, open the Telegram bot and follow [How To Work With The Bot](guides/how_to_interact_with_skills.md).
