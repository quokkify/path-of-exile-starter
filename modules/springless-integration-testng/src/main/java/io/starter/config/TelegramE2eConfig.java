package io.starter.config;

import java.time.Duration;

import dev.quokkify.config.ConfigRegistry;

/**
 * Settings of the Telegram end-to-end checks. Values are read on demand, so a missing key fails the Telegram
 * set that needs it and nothing else.
 */
public final class TelegramE2eConfig {

  private static final TelegramE2eConfiguration CONFIG = ConfigRegistry.get(TelegramE2eConfiguration.class);

  private TelegramE2eConfig() {
  }

  public static int apiId() {
    return CONFIG.apiId();
  }

  public static String apiHash() {
    return CONFIG.apiHash();
  }

  public static String sessionDir() {
    return CONFIG.sessionDir();
  }

  public static String botUsername() {
    return CONFIG.botUsername();
  }

  public static Duration replyTimeout() {
    return Duration.ofSeconds(CONFIG.replyTimeoutSeconds());
  }
}
