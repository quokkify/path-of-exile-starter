package io.starter.tests.units.service;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.starter.model.telegram.MenuCommand;
import io.starter.service.TelegramSender;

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

@Epic("Telegram Webhook")
@Feature("Outgoing messages")
public class TelegramSenderTest {

  private static final String TOKEN = "123:SECRET-TOKEN";
  private static final Duration TIMEOUT = Duration.ofSeconds(2);
  private static final long CHAT = -1001234567890L;

  private final AtomicReference<ClientRequest> captured = new AtomicReference<>();

  @BeforeMethod
  void resetCaptured() {
    captured.set(null);
  }

  @Test(description = "Text is posted to sendMessage as plain text, without a parse mode")
  void sendsPlainText() {
    Boolean sent = sender(respond(HttpStatus.OK, "{\"ok\":true,\"result\":{}}"), TOKEN)
        .sendText(CHAT, "a_b *c* `d`").block();

    assertThat(sent).isTrue();
    ClientRequest request = captured.get();
    assertThat(request.method()).isEqualTo(HttpMethod.POST);
    assertThat(request.url().getRawPath()).isEqualTo("/bot123:SECRET-TOKEN/sendMessage");
    MockClientHttpRequest written = new MockClientHttpRequest(request.method(), request.url());
    request.writeTo(written, ExchangeStrategies.withDefaults()).block();
    JsonNode json = JsonMapper.builder().build().readTree(written.getBodyAsString().block());
    assertThat(json.get("chat_id").asLong()).isEqualTo(CHAT);
    assertThat(json.get("text").asString()).isEqualTo("a_b *c* `d`");
    assertThat(json.has("parse_mode")).isFalse();
  }

  @Test(description = "A rejected message is reported as not sent")
  void rejectedMessageIsNotSent() {
    Boolean sent = sender(respond(HttpStatus.BAD_REQUEST, "{\"ok\":false,\"description\":\"chat not found\"}"), TOKEN)
        .sendText(CHAT, "text").block();

    assertThat(sent).isFalse();
  }

  @Test(description = "HTTP 200 with ok=false is reported as not sent")
  void okFalseIsNotSent() {
    Boolean sent = sender(respond(HttpStatus.OK, "{\"ok\":false}"), TOKEN).sendText(CHAT, "text").block();

    assertThat(sent).isFalse();
  }

  @Test(description = "A network failure is reported as not sent and does not throw")
  void networkFailureIsNotSent() {
    ExchangeFunction failing = request -> Mono.error(new IllegalStateException("connection refused"));

    Boolean sent = sender(failing, TOKEN).sendText(CHAT, "text").block();

    assertThat(sent).isFalse();
  }

  @Test(description = "Without a bot token nothing is sent")
  void nothingIsSentWithoutToken() {
    Boolean sent = sender(respond(HttpStatus.OK, "{\"ok\":true}"), " ").sendText(CHAT, "text").block();

    assertThat(sent).isFalse();
    assertThat(captured.get()).isNull();
  }

  @Test(description = "The command menu is posted to setMyCommands in the given order")
  void setsCommandMenu() {
    List<MenuCommand> commands = List.of(new MenuCommand("start", "Greeting"), new MenuCommand("help", "Help"));

    Boolean accepted = sender(respond(HttpStatus.OK, "{\"ok\":true,\"result\":true}"), TOKEN)
        .setCommands(commands).block();

    assertThat(accepted).isTrue();
    ClientRequest request = captured.get();
    assertThat(request.url().getRawPath()).isEqualTo("/bot123:SECRET-TOKEN/setMyCommands");
    MockClientHttpRequest written = new MockClientHttpRequest(request.method(), request.url());
    request.writeTo(written, ExchangeStrategies.withDefaults()).block();
    JsonNode json = JsonMapper.builder().build().readTree(written.getBodyAsString().block()).get("commands");
    assertThat(json.size()).isEqualTo(2);
    assertThat(json.get(0).get("command").asString()).isEqualTo("start");
    assertThat(json.get(0).get("description").asString()).isEqualTo("Greeting");
    assertThat(json.get(1).get("command").asString()).isEqualTo("help");
  }

  @Test(description = "A rejected command menu is reported and does not throw")
  void rejectedCommandMenuIsReported() {
    Boolean accepted = sender(respond(HttpStatus.UNAUTHORIZED, "{\"ok\":false}"), TOKEN)
        .setCommands(List.of(new MenuCommand("start", "Greeting"))).block();

    assertThat(accepted).isFalse();
  }

  private TelegramSender sender(ExchangeFunction exchange, String token) {
    WebClient client = WebClient.builder()
        .baseUrl("https://api.telegram.test")
        .exchangeFunction(exchange)
        .build();
    return new TelegramSender(client, token, TIMEOUT);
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
