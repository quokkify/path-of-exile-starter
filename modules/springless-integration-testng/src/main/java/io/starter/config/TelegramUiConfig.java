package io.starter.config;

import java.nio.file.Path;
import java.util.Map;

import io.starter.model.telegram.TelegramUiSettings;

import dev.quokkify.config.ConfigRegistry;
import org.aeonbits.owner.ConfigFactory;

/**
 * Settings of the Telegram Web UI checks. They are validated on demand, so a missing key fails the UI set
 * before a browser opens and nothing else.
 */
public final class TelegramUiConfig {

  private TelegramUiConfig() {
  }

  /** Validated settings for the checks, with the profile resolved against the working directory. */
  public static TelegramUiSettings settings() {
    return settings(ConfigRegistry.get(TelegramUiConfiguration.class), workingDir());
  }

  /** Settings for the one-time login: always headed, and without the keys only the checks need. */
  public static TelegramUiSettings loginSettings() {
    TelegramUiConfiguration config = ConfigRegistry.get(TelegramUiConfiguration.class);
    return TelegramUiSettings.forLogin(config.profileDir(), config.webUrl(), config.replyTimeoutSeconds(),
        workingDir());
  }

  /** Validated settings from explicit properties (environment still wins), resolved against {@code moduleDir}. */
  public static TelegramUiSettings fromProperties(Map<String, String> properties, Path moduleDir) {
    return settings(ConfigFactory.create(TelegramUiConfiguration.class, properties), moduleDir);
  }

  private static TelegramUiSettings settings(TelegramUiConfiguration config, Path moduleDir) {
    return TelegramUiSettings.of(config.profileDir(), config.webUrl(), config.headless(), config.userFirstName(),
        config.botUsername(), config.replyTimeoutSeconds(), moduleDir);
  }

  private static Path workingDir() {
    return Path.of("").toAbsolutePath();
  }
}
