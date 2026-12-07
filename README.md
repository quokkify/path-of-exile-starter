# Path of Exile Starter

![Test Status](https://github.com/quokkify/path-of-exile-starter/actions/workflows/test.yml/badge.svg)
[![Telegram Bot](https://img.shields.io/badge/Telegram-Connect-blue.svg?logo=telegram)](https://t.me/poe_consultant_bot)
[![Latest Release](https://img.shields.io/github/v/release/quokkify/path-of-exile-starter?sort=semver)](https://github.com/quokkify/path-of-exile-starter/releases)

A Telegram bot that shows the most profitable ways to earn your first Divine Orb in Path of Exile. Prices come
from [poe.ninja](https://poe.ninja/).

<img src="https://raw.githubusercontent.com/quokkify/.github/main/assets/projects/path-of-exile-starter/preview.gif" alt="The bot in Telegram: greeting, skill prices, vendor recipes and settings" width="380">

Try it: [@poe_consultant_bot](https://t.me/poe_consultant_bot).

## What the bot does

- **Skills**: skill gems ranked by trade profit, page by page.
- **Vendor Recipes** and **Divination Recipes**: what a recipe sells for and what its ingredients cost.
- **Settings**: your league and the currency for prices (Chaos or Divine Orbs).
- **Feedback**: one message from a user to the bot owner.

## Run it yourself

You need Java 25, Docker with Docker Compose, a Telegram bot token and a public `https://` URL for the webhook.

```bash
# .env in the project root
TELEGRAM_BOT_TOKEN=<your_bot_token>
TELEGRAM_BOT_WEBHOOK=<public_https_webhook_url>
```

```bash
bash tools/scripts/dev/run_app.sh    # start
bash tools/scripts/dev/stop_app.sh   # stop
```

The bot registers its webhook at start-up. Details are in the [quick start](docs/quick-start.md).

## Documentation

The full site is at <https://quokkify.github.io/path-of-exile-starter/>.

- [Quick start](docs/quick-start.md): local setup and environment variables.
- [How to work with the bot](docs/guides/how_to_interact_with_skills.md): what a user sees and where it lives in code.
- [Deploying to a VPS](docs/guides/deployment.md): deploy, backup, restore and secret rotation.
- [Roadmap](docs/ROADMAP.md): what is done and what is planned.

## How it is built

Two Spring services and a MariaDB database with Flyway migrations:

- `modules/spring-webflux-aggregator` loads prices from poe.ninja on a schedule and calculates profit.
- `modules/spring-telegram-webhook` receives Telegram updates over a webhook and answers the user.
- `modules/springless-integration-testng` holds the end-to-end checks.

## Status

[Active development](.github/project-status.yml); production readiness is not certified.

The repository scaffold comes from [ci-kit](docs/ci-kit.md).
