package io.starter.tests.units.controller;

import io.starter.controller.HealthCheckController;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testng.annotations.Test;

@Epic("Telegram Webhook")
public class HealthCheckControllerTest {

  @Feature("GET /health/ping")
  @Test(description = "Webhook health ping should answer 200 'ok'")
  void pingReturnsOk() {
    WebTestClient.bindToController(new HealthCheckController()).build()
        .get().uri("/health/ping").exchange()
        .expectStatus().isOk()
        .expectBody(String.class).isEqualTo("ok");
  }
}
