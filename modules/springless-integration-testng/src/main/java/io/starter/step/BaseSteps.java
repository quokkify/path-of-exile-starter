package io.starter.step;

import io.starter.config.AppConfiguration;

import dev.quokkify.config.ConfigRegistry;

/**
 * Steps every test can use. Creating them has no side effects: Telegram sessions open only when a test asks.
 */
public abstract class BaseSteps {

  private static final AppConfiguration CONFIG = ConfigRegistry.get(AppConfiguration.class);

  protected final HealthSteps aggregatorSteps = new HealthSteps(CONFIG.a8rBaseUrl());
  protected final HealthSteps webhookSteps = new HealthSteps(CONFIG.webhookUrl());
  protected final TelegramBotSteps telegramBotSteps = new TelegramBotSteps();
  protected final TelegramWebChatSteps telegramWebChatSteps = new TelegramWebChatSteps();
}
