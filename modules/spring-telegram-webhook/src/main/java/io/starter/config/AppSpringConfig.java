package io.starter.config;

import io.starter.model.telegram.Telegram;
import io.starter.model.telegram.TelegramFacade;
import io.starter.security.WebhookSecret;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@Slf4j
public class AppSpringConfig {

  @Bean
  public Telegram springWebhookBot(TelegramFacade telegramFacade) {
    return new Telegram(BotConfig.TOKEN, telegramFacade::handleOnUpdate, () -> { });
  }

  @Bean
  public WebhookSecret webhookSecret() {
    return WebhookSecret.of(BotConfig.SECRET_TOKEN);
  }
}
