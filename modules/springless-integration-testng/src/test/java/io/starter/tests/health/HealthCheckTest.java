package io.starter.tests.health;

import io.starter.BaseTest;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.Test;

@Epic("Health")
public class HealthCheckTest extends BaseTest {

  @Feature("Aggregator GET /health/ping")
  @Test(description = "Aggregator is healthy")
  void aggregatorIsHealthy() {
    aggregatorSteps.verify().verifyResponseStatusCode(aggregatorSteps.getPing(), 200);
  }

  @Feature("Webhook GET /health/ping")
  @Test(description = "Webhook is healthy")
  void webhookIsHealthy() {
    webhookSteps.verify().verifyResponseStatusCode(webhookSteps.getPing(), 200);
  }
}
