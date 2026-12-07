package io.starter.step;

import io.starter.config.AppConfig;

/**
 * Steps every test can use. Creating them has no side effects: Telegram sessions open only when a test asks.
 */
public abstract class BaseSteps {

  protected final HealthSteps aggregatorSteps = new HealthSteps(AppConfig.A8R_BASE_URL);
  protected final HealthSteps webhookSteps = new HealthSteps(AppConfig.WEBHOOK_URL);
  protected final TelegramBotSteps telegramBotSteps = new TelegramBotSteps();
  protected final TelegramWebChatSteps telegramWebChatSteps = new TelegramWebChatSteps();
}
