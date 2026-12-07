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

/**
 * Answers a callback query, so the Telegram client stops the loading indicator on the pressed button.
 * The webhook response can carry only one method and it is taken by the message edit, so this is a separate call.
 */
@Service
@Slf4j
public class CallbackAcknowledger {

  private final WebClient client;
  private final String botToken;
  private final Duration timeout;

  @Autowired
  public CallbackAcknowledger() {
    this(WebClient.builder()
            .clientConnector(new ReactorClientHttpConnector(HttpTimeouts.defaults()))
            .baseUrl(TelegramConfig.BASE_URL)
            .build(),
        BotConfig.TOKEN, HttpTimeouts.responseTimeout());
  }

  public CallbackAcknowledger(WebClient client, String botToken, Duration timeout) {
    this.client = client;
    this.botToken = botToken;
    this.timeout = timeout;
  }

  /** Sends the answer in the background; a failure only costs the user a longer loading indicator. */
  public void acknowledge(String callbackQueryId) {
    send(callbackQueryId).subscribe();
  }

  /** Emits whether Telegram accepted the answer; never fails. */
  public Mono<Boolean> send(String callbackQueryId) {
    if (botToken == null || botToken.isBlank() || callbackQueryId == null || callbackQueryId.isBlank()) {
      return Mono.just(false);
    }
    return client.post()
        // concatenated, not a URI template: a template would encode ':' as %3A
        .uri(uri -> uri.path("/bot" + botToken + "/answerCallbackQuery").build())
        .bodyValue(Map.of("callback_query_id", callbackQueryId))
        .exchangeToMono(response -> response.releaseBody()
            .thenReturn(response.statusCode().is2xxSuccessful())
            .doOnNext(accepted -> {
              if (!accepted) {
                log.warn("Telegram rejected a callback answer: HTTP {}", response.statusCode().value());
              }
            }))
        .timeout(timeout)
        .onErrorResume(error -> {
          // only the exception type: its message can contain the request URL with the bot token
          log.warn("Failed to answer a callback: {}", error.getClass().getSimpleName());
          return Mono.just(false);
        });
  }
}
