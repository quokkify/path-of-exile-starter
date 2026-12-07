package io.starter.config;

import java.util.OptionalLong;

/**
 * Where user feedback is delivered. Without a chat id the feedback feature is off.
 */
public record FeedbackSettings(OptionalLong chatId) {

  public static final String CHAT_ID_KEY = "TELEGRAM_FEEDBACK_CHAT_ID";

  public static FeedbackSettings disabled() {
    return new FeedbackSettings(OptionalLong.empty());
  }

  public static FeedbackSettings parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return disabled();
    }
    try {
      return new FeedbackSettings(OptionalLong.of(Long.parseLong(raw.strip())));
    } catch (NumberFormatException e) {
      // the value is not echoed: it may be a secret pasted into the wrong variable
      throw new IllegalStateException(CHAT_ID_KEY + " must be a numeric Telegram chat id "
          + "(a negative number for a group), or empty to turn the feedback off", e);
    }
  }

  public boolean enabled() {
    return chatId.isPresent();
  }
}
