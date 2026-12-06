package io.starter.component;

import io.starter.service.WebhookService;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebhookRegistrar implements ApplicationRunner {

  private final WebhookService webhookService;

  @Override
  public void run(ApplicationArguments args) {
    webhookService.register();
  }
}
