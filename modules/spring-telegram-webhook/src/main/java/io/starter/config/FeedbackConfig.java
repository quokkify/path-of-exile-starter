package io.starter.config;

import org.aeonbits.owner.ConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeedbackConfig {

  @Bean
  public FeedbackSettings feedbackSettings() {
    BotConfiguration configuration = ConfigFactory.create(BotConfiguration.class, System.getProperties());
    return FeedbackSettings.parse(configuration.feedbackChatId());
  }
}
