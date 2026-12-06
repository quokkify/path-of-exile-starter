package io.starter.service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import io.starter.client.HttpTimeouts;
import io.starter.config.BotConfig;
import io.starter.config.third_party.TelegramConfig;
import io.starter.security.WebhookSecret;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@Slf4j
public class WebhookService {

  private static final String HTTPS_PREFIX = "https://";
  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private final WebClient client;
  private final String botToken;
  private final String webhookUrl;
  private final WebhookSecret secret;
  private final Duration timeout;

  @Autowired
  public WebhookService(WebhookSecret secret) {
    this(WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(HttpTimeouts.defaults()))
            .baseUrl(TelegramConfig.BASE_URL)
            .build(),
        BotConfig.TOKEN, BotConfig.WEBHOOK, secret, HttpTimeouts.responseTimeout());
  }

  public WebhookService(WebClient client, String botToken, String webhookUrl, WebhookSecret secret, Duration timeout) {
    this.client = client;
    this.botToken = botToken;
    this.webhookUrl = webhookUrl;
    this.secret = secret;
    this.timeout = timeout;
  }

  public void register() {
    requireConfigured();
    Optional<String> failure;
    try {
      failure = client.post()
          // concatenated, not a URI template: a template would encode ':' as %3A
          .uri(uri -> uri.path("/bot" + botToken + "/setWebhook").build())
          .bodyValue(Map.of("url", webhookUrl, "secret_token", secret.value()))
          .exchangeToMono(response -> response.bodyToMono(String.class).defaultIfEmpty("")
              .map(body -> failureReason(response.statusCode().is2xxSuccessful(),
                  response.statusCode().value(), body)))
          .timeout(timeout)
          .block();
    } catch (RuntimeException e) {
      Throwable root = e;
      while (root.getCause() != null) {
        root = root.getCause();
      }
      throw new WebhookRegistrationException(
          "Telegram setWebhook failed: " + root.getClass().getSimpleName());
    }
    if (failure == null || failure.isPresent()) {
      throw new WebhookRegistrationException("Telegram setWebhook rejected: "
          + (failure == null ? "no response" : failure.get()));
    }
    log.info("Telegram webhook registered");
  }

  private void requireConfigured() {
    if (botToken == null || botToken.isBlank()) {
      throw new WebhookRegistrationException("TELEGRAM_BOT_TOKEN is not set; "
          + "the webhook cannot be registered without a bot token");
    }
    if (webhookUrl == null || webhookUrl.isBlank() || !webhookUrl.startsWith(HTTPS_PREFIX)) {
      throw new WebhookRegistrationException("TELEGRAM_BOT_WEBHOOK must be set to a public https:// URL "
          + "(for local development, the ngrok https URL)");
    }
  }

  private static Optional<String> failureReason(boolean httpOk, int status, String body) {
    boolean ok = false;
    String description = null;
    try {
      JsonNode json = MAPPER.readTree(body);
      ok = json.path("ok").asBoolean(false);
      description = json.path("description").asString(null);
    } catch (RuntimeException e) {
      // non-JSON body: treated as failure below without echoing it
    }
    if (httpOk && ok) {
      return Optional.empty();
    }
    return Optional.of(description == null || description.isBlank() ? "HTTP " + status : description);
  }
}
