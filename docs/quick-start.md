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
