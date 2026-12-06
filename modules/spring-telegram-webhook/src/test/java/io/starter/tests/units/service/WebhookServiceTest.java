package io.starter.tests.units.service;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import io.starter.security.WebhookSecret;
import io.starter.service.WebhookRegistrationException;
import io.starter.service.WebhookService;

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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Epic("Telegram Webhook")
@Feature("Webhook registration")
public class WebhookServiceTest {

  private static final String TOKEN = "123:SECRET-TOKEN";
  private static final String URL = "https://example.test/hook?a=1&b=2";
  private static final String SECRET = "s3cret_value";
  private static final Duration TIMEOUT = Duration.ofSeconds(2);

  private final AtomicReference<ClientRequest> captured = new AtomicReference<>();

  @BeforeMethod
  void resetCaptured() {
    captured.set(null);
  }

  private WebhookService service(ExchangeFunction exchange, Duration timeout) {
    return service(exchange, TOKEN, URL, timeout);
  }

  private WebhookService service(ExchangeFunction exchange, String token, String url, Duration timeout) {
    WebClient client = WebClient.builder()
        .baseUrl("https://api.telegram.test")
        .exchangeFunction(exchange)
        .build();
    return new WebhookService(client, token, url, WebhookSecret.of(SECRET), timeout);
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

  private static void assertNoLeak(Throwable t) {
    for (Throwable c = t; c != null; c = c.getCause()) {
      assertThat(String.valueOf(c.getMessage())).doesNotContain("SECRET-TOKEN");
    }
  }

  @Test(description = "Registration posts url and secret_token as JSON to setWebhook")
  void sendsUrlAndSecretInJsonBody() {
    WebhookService service = service(respond(HttpStatus.OK, "{\"ok\":true,\"result\":true}"), TIMEOUT);

    service.register();

    ClientRequest request = captured.get();
    assertThat(request.method()).isEqualTo(HttpMethod.POST);
    URI uri = request.url();
    assertThat(uri.getRawPath()).isEqualTo("/bot123:SECRET-TOKEN/setWebhook");
    MockClientHttpRequest written = new MockClientHttpRequest(request.method(), uri);
    request.writeTo(written, ExchangeStrategies.withDefaults()).block();
    assertThat(written.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_JSON);
    JsonNode json = JsonMapper.builder().build().readTree(written.getBodyAsString().block());
    assertThat(json.get("url").asString()).isEqualTo(URL);
    assertThat(json.get("secret_token").asString()).isEqualTo(SECRET);
  }

  @Test(description = "Non-2xx response fails registration with the Telegram description")
  void non2xxFails() {
    WebhookService service =
        service(respond(HttpStatus.UNAUTHORIZED, "{\"ok\":false,\"description\":\"Unauthorized\"}"), TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("Unauthorized")
        .satisfies(WebhookServiceTest::assertNoLeak);
  }

  @Test(description = "HTTP 200 with ok=false fails registration")
  void okFalseFails() {
    WebhookService service =
        service(respond(HttpStatus.OK, "{\"ok\":false,\"description\":\"bad webhook\"}"), TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("bad webhook")
        .satisfies(WebhookServiceTest::assertNoLeak);
  }

  @Test(description = "ok=false with an empty description still fails registration")
  void okFalseWithEmptyDescriptionFails() {
    WebhookService service = service(respond(HttpStatus.OK, "{\"ok\":false,\"description\":\"\"}"), TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageStartingWith("Telegram setWebhook rejected")
        .satisfies(WebhookServiceTest::assertNoLeak);
  }

  @Test(description = "No response within timeout fails registration promptly", timeOut = 2000)
  void timeoutFails() {
    WebhookService service = service(request -> Mono.never(), Duration.ofMillis(200));

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessage("Telegram setWebhook failed: TimeoutException")
        .satisfies(WebhookServiceTest::assertNoLeak);
  }

  @Test(description = "Blank webhook URL is refused before calling Telegram")
  void blankWebhookUrlFails() {
    WebhookService service = service(respond(HttpStatus.OK, "{\"ok\":true}"), TOKEN, " ", TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("TELEGRAM_BOT_WEBHOOK");
    assertThat(captured.get()).isNull();
  }

  @Test(description = "Missing webhook URL is refused before calling Telegram")
  void nullWebhookUrlFails() {
    WebhookService service = service(respond(HttpStatus.OK, "{\"ok\":true}"), TOKEN, null, TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("TELEGRAM_BOT_WEBHOOK");
    assertThat(captured.get()).isNull();
  }

  @Test(description = "Non-https webhook URL is refused and not echoed")
  void nonHttpsWebhookUrlFails() {
    WebhookService service =
        service(respond(HttpStatus.OK, "{\"ok\":true}"), TOKEN, "http://plain.example.test/hook", TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("TELEGRAM_BOT_WEBHOOK")
        .satisfies(t -> assertThat(t.getMessage()).doesNotContain("plain.example.test"));
    assertThat(captured.get()).isNull();
  }

  @Test(description = "Blank bot token is refused before calling Telegram")
  void blankTokenFails() {
    WebhookService service = service(respond(HttpStatus.OK, "{\"ok\":true}"), "", URL, TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageContaining("TELEGRAM_BOT_TOKEN");
    assertThat(captured.get()).isNull();
  }

  @Test(description = "Transport error does not leak the bot token")
  void registrationFailureDoesNotLeakToken() {
    WebhookService service = service(
        request -> Mono.error(new IllegalStateException("connect failed " + request.url())), TIMEOUT);

    assertThatThrownBy(service::register)
        .isInstanceOf(WebhookRegistrationException.class)
        .hasMessageStartingWith("Telegram setWebhook failed")
        .satisfies(WebhookServiceTest::assertNoLeak);
  }
}
