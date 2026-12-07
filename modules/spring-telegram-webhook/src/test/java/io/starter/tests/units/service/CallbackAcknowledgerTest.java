package io.starter.tests.units.service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import io.starter.service.CallbackAcknowledger;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression guard for #1165: every button press is answered, so the Telegram client stops its loading indicator.
 */
@Epic("Telegram Webhook")
@Feature("Callback acknowledgement")
public class CallbackAcknowledgerTest {

  private static final String TOKEN = "123:SECRET-TOKEN";
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final AtomicReference<ClientRequest> captured = new AtomicReference<>();

  @BeforeMethod
  void resetCaptured() {
    captured.set(null);
  }

  @Test(description = "A button press is answered through answerCallbackQuery with its id")
  void sendsCallbackQueryId() {
    Boolean answered = acknowledger(respond(HttpStatus.OK, "{\"ok\":true,\"result\":true}"), TOKEN)
        .send("callback-42").block();

    assertThat(answered).isTrue();
    ClientRequest request = captured.get();
    assertThat(request.method()).isEqualTo(HttpMethod.POST);
    assertThat(request.url().getRawPath()).isEqualTo("/bot123:SECRET-TOKEN/answerCallbackQuery");
    MockClientHttpRequest written = new MockClientHttpRequest(request.method(), request.url());
    request.writeTo(written, ExchangeStrategies.withDefaults()).block();
    JsonNode json = JsonMapper.builder().build().readTree(written.getBodyAsString().block());
    assertThat(json.get("callback_query_id").asString()).isEqualTo("callback-42");
  }

  @Test(description = "A rejected answer is reported as not answered and does not fail the update")
  void rejectedAnswerIsNotAnError() {
    Boolean answered = acknowledger(respond(HttpStatus.BAD_REQUEST, "{\"ok\":false}"), TOKEN)
        .send("callback-42").block();

    assertThat(answered).isFalse();
  }

  @Test(description = "A network failure is reported as not answered and does not fail the update")
  void networkFailureIsNotAnError() {
    ExchangeFunction failing = request -> Mono.error(new IllegalStateException("connection refused"));

    Boolean answered = acknowledger(failing, TOKEN).send("callback-42").block();

    assertThat(answered).isFalse();
  }

  @Test(description = "Without a bot token or a callback id nothing is sent")
  void nothingIsSentWithoutTokenOrId() {
    ExchangeFunction exchange = respond(HttpStatus.OK, "{\"ok\":true}");

    assertThat(acknowledger(exchange, " ").send("callback-42").block()).isFalse();
    assertThat(acknowledger(exchange, TOKEN).send(null).block()).isFalse();
    assertThat(captured.get()).isNull();
  }

  private CallbackAcknowledger acknowledger(ExchangeFunction exchange, String token) {
    WebClient client = WebClient.builder()
        .baseUrl("https://api.telegram.test")
        .exchangeFunction(exchange)
        .build();
    return new CallbackAcknowledger(client, token, TIMEOUT);
  }

  private ExchangeFunction respond(HttpStatus status, String body) {
    return request -> {
      captured.set(request);
      return Mono.just(ClientResponse.create(status)
          .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
          .body(body)
          .build());
    };
  }
}
