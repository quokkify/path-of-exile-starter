package io.starter.service.telegram.web;

import java.nio.file.Path;
import java.time.Duration;

import io.starter.config.TelegramUiConfiguration;

import dev.quokkify.config.ConfigRegistry;

/**
 * Validated settings for the Telegram Web UI checks; fails before a browser opens when a required key is missing.
 */
public record TelegramUiSettings(Path profileDir, String webUrl, boolean headless, String userFirstName,
                                 String botUsername, Duration replyTimeout) {

  public static TelegramUiSettings fromEnvironment() {
    return from(ConfigRegistry.get(TelegramUiConfiguration.class), Path.of("").toAbsolutePath());
  }

  public static TelegramUiSettings from(TelegramUiConfiguration config, Path moduleDir) {
    String firstName = required(config.userFirstName(), "E2E_TELEGRAM_USER_FIRST_NAME");
    String bot = required(config.botUsername(), "E2E_TELEGRAM_BOT_USERNAME");
    return new TelegramUiSettings(profileDir(config, moduleDir), config.webUrl(), config.headless(), firstName, bot,
        Duration.ofSeconds(config.replyTimeoutSeconds()));
  }

  /**
   * Settings for the one-time login: always headed, and without the keys only the checks need.
   */
  public static TelegramUiSettings forLogin(TelegramUiConfiguration config, Path moduleDir) {
    return new TelegramUiSettings(profileDir(config, moduleDir), config.webUrl(), false, null, null,
        Duration.ofSeconds(config.replyTimeoutSeconds()));
  }

  private static Path profileDir(TelegramUiConfiguration config, Path moduleDir) {
    return moduleDir.resolve(config.profileDir()).toAbsolutePath().normalize();
  }

  private static String required(String value, String key) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(key + " is not set");
    }
    return value.strip();
  }
}
