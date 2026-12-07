# How To Work With The Bot

This guide describes both user flow in Telegram and developer flow for maintaining the same behavior in code.

## User flow

### 1. Open the bot and start dialog

- Open [@poe_consultant_bot](https://t.me/poe_consultant_bot)
- Use `/start`
- Bot responds with the main keyboard
- The command menu next to the input field lists `/start`, `/settings` and `/help`
- `Start` asks which section to open: `Skills`, `Vendor Recipes` or `Divination Recipes`

### 2. Use **Skills**

- Tap `Skills` from the main menu
- Use arrows (`left`/`right`) to paginate items; they are hidden while there is only one page
- Use refresh button to reload current page
- Use `Link to guide` to open this documentation page
- Use `« Back` to return the same message to the choice of a section
- When there are no prices for the league yet, the bot says so instead of showing a table

### 3. Use **Vendor Recipes** and **Divination Recipes**

- Tap `Vendor Recipes` or `Divination Recipes`
- Navigate recipes page by page
- Use `« Back` to return to the choice of a section
- Review ingredients and price values for the selected league

### 4. Use **Settings**

- Open `Settings` (the menu button or `/settings`)
- Choose one of available leagues; the current temporary league is shown under its real name
- Choose the currency for prices: `Chaos Orbs` or `Divine Orbs`
- Bot stores the selection, marks it with a star and uses it in next calculations

### 5. Send **Feedback**

- Tap `Feedback`; the button is shown only when the owner [configured a feedback chat](../quick-start.md#feedback-optional)
- Write one text message; the owner sees it with your name and username
- To skip, press any menu button

### 6. Share a section

A link with a `start` parameter opens a section at once:

- `https://t.me/poe_consultant_bot?start=skills`
- `https://t.me/poe_consultant_bot?start=vendor`
- `https://t.me/poe_consultant_bot?start=divination`

The same works as a message: `/start skills`. Any other parameter shows the usual greeting.

## Developer flow

### Entry points

- Webhook controller receives Telegram update payload.
- Update handler routes message/callback to dedicated services.

Key classes:

- `modules/spring-telegram-webhook/src/main/java/io/starter/controller/WebhookController.java`
- `modules/spring-telegram-webhook/src/main/java/io/starter/handler/UpdateHandler.java`
- `modules/spring-telegram-webhook/src/main/java/io/starter/service/CallbackAnswerService.java`
- `modules/spring-telegram-webhook/src/main/java/io/starter/service/MessageAnswerService.java`

### Where skill guide link is configured

`Constants.Start.SKILLS_GUIDE_LINK` is used by `CallbackAnswerService` for the inline button `Link to guide`.

### Add or change callback behavior

1. Add a callback state in `CallbackState`
2. Handle it in `UpdateHandler`
3. Build message/keyboard in `CallbackAnswerService` or `MessageAnswerService`
4. Add/adjust unit tests under `modules/spring-telegram-webhook/src/test/java/io/starter/tests/units/handler`

### Debug checklist

- Verify `TELEGRAM_BOT_TOKEN` and `TELEGRAM_BOT_WEBHOOK`
- Ensure local services are healthy in Docker
- Inspect application logs from both modules
- Confirm callback payload value matches expected `CallbackState`
