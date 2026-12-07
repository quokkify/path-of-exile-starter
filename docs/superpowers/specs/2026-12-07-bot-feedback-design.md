# Bot feedback: design

Status: approved by the owner on 2026-12-07. Issues: #1163 (the button does nothing), #79 (the idea).

## Intent

The `Feedback` button of the main menu is dead. A user who presses it should be able to write one
message that reaches the owner in a private Telegram group shared with the bot, and should learn
whether it was delivered.

## Behaviour

1. `Feedback` (button or typed) in a private chat → the bot answers
   `Write your feedback in one message. Your name and username will be shown to the bot owner. To skip, press any menu button.`
   and waits for the next message from this user.
2. While waiting:
   - a menu button or `/start` cancels the waiting and works as usual;
   - any other text starting with `/` is not feedback: the usual unknown-input hint, waiting ends;
   - a message without text → `Please send your feedback as text.`, waiting continues;
   - text longer than 3500 characters →
     `That is too long: 3500 characters at most. Nothing was sent. Press Feedback to try again.`, waiting ends
     (a client splits a long paste into several messages; the tail must not be taken as the feedback);
   - any other text is the feedback; only the first such message per invitation is taken.
3. The feedback goes to the owner's chat as plain text, without a parse mode:

   ```
   📝 Feedback
   From: <first name> <last name> (@<username>, id <user id>)

   <text>
   ```

   Missing last name or username is left out.
4. After Telegram accepts the message the user gets `Thanks! Your feedback was sent.`; if it is
   rejected or times out, `Sorry, the feedback could not be delivered. Please try again later.`
   Both arrive as separate bot messages a moment after the user's message.
5. One feedback per user per 60 seconds; an earlier attempt gets
   `You have just sent feedback. Please try again in a minute.`

## Configuration

- `TELEGRAM_FEEDBACK_CHAT_ID`: id of the owner's group (a negative number for groups). Passed to
  the bot container by `docker-compose.yml`; documented in `docs/quick-start.md` with the steps
  to create the private group and find its id.
- Not set or blank: the menu has only `Start` and `Settings`, and typed `Feedback` is unknown input.
- Set but not a number: the bot refuses to start with a message naming the variable.

## Decisions by the owner

- The forwarded message names the sender: first and last name, `@username`, id.
- Without `TELEGRAM_FEEDBACK_CHAT_ID` the button is absent from the menu.

## Approaches

- **Template message through `sendMessage` (chosen).** Full control of the text, works whatever the
  user's forwarding privacy is, matches the "simple template" of #79.
- `forwardMessage`: no template; the sender is hidden when the user restricts forwards.
- `copyMessage`: anonymous, so the owner cannot answer.

## Constraints and calls made by the implementer

- The webhook reply can carry one method and its result is unknown, so delivery and the answer to
  the user are separate calls to the Bot API made in the background; the webhook reply stays empty
  for a feedback text. Nothing blocks the request thread.
- Waiting state and the 60-second limit live in memory like the other bot states; a restart
  forgets them and the user presses the button again.
- Logs carry no feedback text and no names: only that a feedback was accepted or failed, with the
  failure's exception type or HTTP status.
- The bot answers nothing inside the owner's group (the unknown-input hint is private-chat only).
- Telegram checks of the menu (`StartCommandTest`, `TelegramWebChatTest`) expect `Start` and
  `Settings` only, so they pass with and without the feedback chat.

## Non-goals

Answering a user through the bot, media in feedback, storing feedback in the database, more than
one owner chat, translations.

## Verification

- Unit tests for each branch of "Behaviour", the template, the configuration cases and the logs.
- Module `check` green; the default end-to-end set green.
- Manual run on the local stand in the Telegram test environment with a test group: prompt,
  delivery, thanks, cancel by menu button, too-frequent attempt; and without the variable: no
  button.
