package io.starter.model.telegram;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Validated settings for the Telegram Web UI checks; fails before a browser opens when a required key is missing.
 */
public record TelegramUiSettings(Path profileDir, String webUrl, boolean headless, String userFirstName,
                                 String botUsername, Duration replyTimeout) {

  public static TelegramUiSettings of(String profileDir, String webUrl, boolean headless, String userFirstName,
                                      String botUsername, int replyTimeoutSeconds, Path moduleDir) {
    String firstName = required(userFirstName, "E2E_TELEGRAM_USER_FIRST_NAME");
    String bot = required(botUsername, "E2E_TELEGRAM_BOT_USERNAME");
    return new TelegramUiSettings(resolve(profileDir, moduleDir), webUrl, headless, firstName, bot,
        Duration.ofSeconds(replyTimeoutSeconds));
  }

  /**
   * Settings for the one-time login: always headed, and without the keys only the checks need.
   */
  public static TelegramUiSettings forLogin(String profileDir, String webUrl, int replyTimeoutSeconds,
                                            Path moduleDir) {
    return new TelegramUiSettings(resolve(profileDir, moduleDir), webUrl, false, null, null,
        Duration.ofSeconds(replyTimeoutSeconds));
  }

  private static Path resolve(String profileDir, Path moduleDir) {
    return moduleDir.resolve(profileDir).toAbsolutePath().normalize();
  }

  private static String required(String value, String key) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(key + " is not set");
    }
    return value.strip();
  }
}
