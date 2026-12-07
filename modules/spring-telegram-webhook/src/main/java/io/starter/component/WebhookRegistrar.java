package io.starter.component;

import io.starter.constants.Constants;
import io.starter.service.TelegramSender;
import io.starter.service.WebhookService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class WebhookRegistrar implements ApplicationRunner {

  private final WebhookService webhookService;
  private final TelegramSender telegramSender;

  @Override
  public void run(ApplicationArguments args) {
    webhookService.register();
    // the menu is a convenience: the bot works without it, so a failure is only logged by the sender
    if (Boolean.TRUE.equals(telegramSender.setCommands(Constants.Commands.MENU).block())) {
      log.info("Telegram command menu registered");
    }
  }
}
