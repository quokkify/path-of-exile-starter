# Bot Feedback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The `Feedback` menu button collects one text message from a user and delivers it to the owner's Telegram chat.

**Architecture:** A `FeedbackService` in the webhook module owns the waiting state, the limits and the template; `UpdateHandler` routes private-chat messages to it before the usual command switch. Delivery and the answer to the user go through a small `TelegramSender` (Bot API `sendMessage` over `WebClient`) in the background, because the webhook reply carries one method with an unknown result. The feature is on only when `TELEGRAM_FEEDBACK_CHAT_ID` is set.

**Tech Stack:** Java 25, Spring WebFlux, telegrambots, Owner config, TestNG, Mockito, AssertJ.

**Spec:** `docs/superpowers/specs/2026-12-07-bot-feedback-design.md`

## Global Constraints

- All user-facing texts exactly as in the spec ("Behaviour").
- Feedback text limit 3500 characters; one feedback per user per 60 seconds.
- No feedback text, names or usernames in logs; bot token never in logs.
- Nothing blocks the request thread; no new dependencies.
- Existing 3-argument constructors of `UpdateHandler` and `MessageAnswerService` keep working (feedback off) so current tests stay unchanged.
- Module `./gradlew :modules:spring-telegram-webhook:check` stays green after every task.

## Review Focus

1. A text sent while waiting that is really a command (`/help`, `/anything`) must not be delivered as feedback.
2. A message in a group (including the owner's feedback group) must never start or continue the feedback flow.
3. A delivery failure must tell the user and must not start the 60-second limit.
4. `TELEGRAM_FEEDBACK_CHAT_ID` unset: no button, typed `Feedback` gets the unknown-input hint; malformed: start-up fails naming the variable.
5. Concurrent messages from two users must not mix their waiting states.

Each line is pinned by a test in the task that owns the code (Tasks 1, 3, 4).

---

### Task 1: Setting

**Files:** `config/BotConfiguration.java`, new `config/FeedbackSettings.java`, new `config/FeedbackConfig.java` (Spring `@Bean`), test `tests/units/config/FeedbackSettingsTest.java`.

**Interfaces — Produces:** `record FeedbackSettings(OptionalLong chatId)` with `static FeedbackSettings parse(String raw)`, `static FeedbackSettings disabled()`, `boolean enabled()`.

- [ ] Tests first: `null`, `""`, `"  "` → disabled; `"-1001234567890"` and `" 42 "` → enabled with that id; `"abc"` → `IllegalStateException` whose message contains `TELEGRAM_FEEDBACK_CHAT_ID`. Run, see them fail.
- [ ] Implement; `BotConfiguration` gets `@Key("TELEGRAM_FEEDBACK_CHAT_ID") String feedbackChatId()`; the bean calls `FeedbackSettings.parse(...)`.
- [ ] Run module `check`; commit `feat(bot): read the feedback chat setting`.

### Task 2: Sender

**Files:** new `service/TelegramSender.java`, test `tests/units/service/TelegramSenderTest.java`.

**Interfaces — Produces:** `Mono<Boolean> sendText(long chatId, String text)`; never errors; `false` on a non-2xx answer, `ok=false`, a timeout or a network failure. Constructors as in `CallbackAcknowledger` (`@Autowired` no-arg and `(WebClient, String token, Duration timeout)`).

- [ ] Tests first (ExchangeFunction capture as in `CallbackAcknowledgerTest`): POST `/bot<token>/sendMessage` with JSON `chat_id` and `text` and no `parse_mode`; HTTP 400 → false; HTTP 200 with `{"ok":false}` → false; network error → false; blank token → false without a request.
- [ ] Implement; log only HTTP status or exception type.
- [ ] `check`; commit `feat(bot): add a background sender for bot messages`.

### Task 3: Feedback service

**Files:** new `service/FeedbackService.java`, `constants/Constants.java` (class `Feedback` with the texts), test `tests/units/service/FeedbackServiceTest.java`.

**Interfaces — Consumes:** `FeedbackSettings`, `TelegramSender.sendText`. **Produces:**
- `FeedbackService(FeedbackSettings settings, TelegramSender sender, Clock clock)` (+ `@Autowired` constructor with the system clock), `static FeedbackService disabled()`;
- `boolean enabled()`; `boolean isAwaiting(long userId)`; `void cancel(long userId)`;
- `SendMessage prompt(Message message)` — the invitation and waiting on, or the too-frequent text without waiting;
- `SendMessage accept(Message message)` — returns a `SendMessage` for "send text" / "too long" (waiting stays on), or `null` when the feedback was taken: waiting off, delivery started, then thanks or the failure text sent to `message.getChatId()`;
- `static String format(User from, String text)` — the template.

- [ ] Tests first, with a mocked sender and a fixed clock: prompt text and waiting on; accept of a normal text sends exactly `format(...)` to the owner chat, then the thanks to the user's chat, waiting off; delivery `false` → failure text to the user and a new prompt is allowed at once; second prompt within 60 s after a delivered feedback → too-frequent text, not waiting; after 60 s allowed; no text → "send text", still waiting; 3501 characters → "too long", still waiting, 3500 accepted; template with and without last name / username; two users wait independently; the text contains Markdown characters and is sent unchanged.
- [ ] A logging test as in `TelegramFacadeLoggingTest`: accepted and failed feedback log neither the text nor the names.
- [ ] Implement with `ConcurrentHashMap`-based state; `check`; commit `feat(bot): collect feedback and deliver it to the owner's chat`.

### Task 4: Routing and menu

**Files:** `handler/UpdateHandler.java`, `service/MessageAnswerService.java`, tests `tests/units/handler/message/feedback/FeedbackFlowTest.java`, `MessageAnswerServiceTest`, `commands/CommandsTest`.

**Interfaces — Consumes:** Task 3. `UpdateHandler` and `MessageAnswerService` get an `@Autowired` constructor with `FeedbackService`; the 3-argument ones delegate with `FeedbackService.disabled()`.

Routing for a message, before the command switch, only when `feedback.enabled()` and `message.isUserMessage()`:
1. state `FEEDBACK` → `feedback.prompt(message)`;
2. else if waiting: state `NO_CMD` and the text does not start with `/` (or there is no text) → `feedback.accept(message)`; otherwise `feedback.cancel(userId)` and continue with the switch.
With feedback off, state `FEEDBACK` is handled as `NO_CMD`.

- [ ] Tests first: button → prompt; next text → accepted (`null` reply, `accept` called); next `/help` → hint, not accepted, waiting off; next `Start` → options, waiting off; in a group nothing of the flow happens; feedback off → menu keyboard has `Start`, `Settings` only and typed `Feedback` gets the hint; feedback on → keyboard has `Feedback`.
- [ ] Implement; `check`; commit `feat(bot): route the Feedback button to the feedback flow`.

### Task 5: Wiring outside the code

**Files:** `tools/docker/docker-compose.yml` (pass `TELEGRAM_FEEDBACK_CHAT_ID: ${TELEGRAM_FEEDBACK_CHAT_ID:-}` to the bot), `docs/quick-start.md` (variable, private group, how to find the id), `docs/ROADMAP.md` (Feedback flows row), `modules/springless-integration-testng`: `StartCommandTest` and `TelegramWebChatTest` expect `Start`, `Settings` only.

- [ ] Edit; `docker compose -f tools/docker/docker-compose.yml config -q` passes; end-to-end module `./gradlew check -x test` in its directory passes.
- [ ] Commit `feat(bot): document and wire the feedback chat setting`.

### Task 6: Whole-branch verification

- [ ] Module `check` and root `./gradlew check` green.
- [ ] Local stand, Telegram test environment: with the variable — prompt, delivery, thanks, cancel by a menu button, too-frequent attempt; without it — no button. Record what was and was not exercised.
- [ ] One whole-branch review by a separate reviewer; fix Critical/Important with a failing test first.
