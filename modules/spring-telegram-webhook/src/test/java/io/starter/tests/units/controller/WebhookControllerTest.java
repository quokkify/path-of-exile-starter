package io.starter.tests.units.controller;

import io.starter.config.TelegramJsonConfig;
import io.starter.controller.WebhookController;
import io.starter.model.telegram.Telegram;
import io.starter.security.WebhookSecret;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@Epic("Telegram Webhook")
@Feature("POST /")
public class WebhookControllerTest {

  private static final String HEADER = "X-Telegram-Bot-Api-Secret-Token";
  private static final String SECRET = "good_secret-1";
  private static final int LIMIT = 256 * 1024;
  private static final String UPDATE =
      "{\"update_id\":1,\"message\":{\"message_id\":2,\"date\":1,"
          + "\"chat\":{\"id\":3,\"type\":\"private\"}}}";

  private Telegram telegram;
  private WebTestClient client;

  @BeforeMethod
  void setUp() {
    telegram = mock(Telegram.class);
    WebhookController controller = new WebhookController(
        telegram, new TelegramJsonConfig().telegramObjectMapper(), WebhookSecret.of(SECRET));
    client =
        WebTestClient.bindToController(controller)
            .httpMessageCodecs(c -> c.defaultCodecs().maxInMemorySize(LIMIT))
            .build();
  }

  @Test(description = "Update without secret header is rejected")
  void missingSecretIs401() {
    client.post().uri("/").contentType(MediaType.APPLICATION_JSON).bodyValue(UPDATE)
        .exchange().expectStatus().isUnauthorized();
    verifyNoInteractions(telegram);
  }

  @Test(description = "Update with wrong secret header is rejected")
  void wrongSecretIs401() {
    client.post().uri("/").header(HEADER, "wrong").contentType(MediaType.APPLICATION_JSON)
        .bodyValue(UPDATE).exchange().expectStatus().isUnauthorized();
    verifyNoInteractions(telegram);
  }

  @Test(description = "Update with correct secret reaches the bot")
  void validSecretPassesUpdateToBot() {
    client.post().uri("/").header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(UPDATE).exchange().expectStatus().isOk();
    verify(telegram).consumeUpdate(argThat(u -> u.getUpdateId() == 1));
  }

  @Test(description = "Body over the limit is rejected with 413")
  void oversizedBodyIs413() {
    client.post().uri("/").header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON)
        .bodyValue(new byte[LIMIT + 1]).exchange().expectStatus().isEqualTo(413);
    verifyNoInteractions(telegram);
  }

  @Test(description = "Malformed JSON with a valid secret is acknowledged and not consumed")
  void malformedJsonIs200WithoutConsuming() {
    client.post().uri("/").header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON)
        .bodyValue("{not json").exchange().expectStatus().isOk();
    verifyNoInteractions(telegram);
  }

  @Test(description = "Update without a message is acknowledged and not consumed")
  void updateWithoutMessageIs200WithoutConsuming() {
    client.post().uri("/").header(HEADER, SECRET).contentType(MediaType.APPLICATION_JSON)
        .bodyValue("{\"update_id\":7,\"edited_message\":{\"message_id\":2,\"date\":1,"
            + "\"chat\":{\"id\":3,\"type\":\"private\"}}}")
        .exchange().expectStatus().isOk();
    verifyNoInteractions(telegram);
  }
}
