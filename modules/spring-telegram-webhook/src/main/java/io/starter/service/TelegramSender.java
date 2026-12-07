package io.starter.service;

import java.time.Duration;
import java.util.Map;

import io.starter.client.HttpTimeouts;
import io.starter.config.BotConfig;
import io.starter.config.third_party.TelegramConfig;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends a bot message outside the webhook reply, when the caller needs to know whether Telegram accepted it.
 */
@Service
@Slf4j
public class TelegramSender {

  private static final JsonMapper MAPPER = JsonMapper.builder().build();

  private final WebClient client;
  private final String botToken;
  private final Duration timeout;

  @Autowired
  public TelegramSender() {
    this(WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(HttpTimeouts.defaults()))
            .baseUrl(TelegramConfig.BASE_URL)
            .build(),
        BotConfig.TOKEN, HttpTimeouts.responseTimeout());
  }

  public TelegramSender(WebClient client, String botToken, Duration timeout) {
    this.client = client;
    this.botToken = botToken;
    this.timeout = timeout;
  }

  /** Sends plain text, without a parse mode. Emits whether Telegram accepted it; never fails. */
  public Mono<Boolean> sendText(long chatId, String text) {
    if (botToken == null || botToken.isBlank()) {
      return Mono.just(false);
    }
    return client.post()
        // concatenated, not a URI template: a template would encode ':' as %3A
        .uri(uri -> uri.path("/bot" + botToken + "/sendMessage").build())
        .bodyValue(Map.of("chat_id", chatId, "text", text))
        .exchangeToMono(response -> response.bodyToMono(String.class).defaultIfEmpty("")
            .map(body -> {
              boolean accepted = response.statusCode().is2xxSuccessful() && isOk(body);
              if (!accepted) {
                log.warn("Telegram rejected a bot message: HTTP {}", response.statusCode().value());
              }
              return accepted;
            }))
        .timeout(timeout)
        .onErrorResume(error -> {
          // only the exception type: its message can contain the request URL with the bot token
          log.warn("Failed to send a bot message: {}", error.getClass().getSimpleName());
          return Mono.just(false);
        });
  }

  private static boolean isOk(String body) {
    try {
      return MAPPER.readTree(body).path("ok").asBoolean(false);
    } catch (RuntimeException e) {
      return false;
    }
  }
}
