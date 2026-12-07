package io.starter.config;

import dev.quokkify.config.ConfigRegistry;

/** Where the services under test listen. */
public final class AppConfig {

  private static final AppConfiguration CONFIG = ConfigRegistry.get(AppConfiguration.class);

  public static final String A8R_BASE_URL = CONFIG.a8rBaseUrl();
  public static final String WEBHOOK_URL = CONFIG.webhookUrl();

  private AppConfig() {
  }
}
