package io.starter.test.health;

import io.starter.test.BaseTest;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.apache.http.HttpStatus;
import org.testng.annotations.Test;

@Epic("Health")
public class HealthCheckTest extends BaseTest {

  @Feature("Aggregator GET /health/ping")
  @Test(description = "Aggregator is healthy")
  void aggregatorIsHealthy() {
    aggregatorSteps.verify().verifyResponseStatusCode(aggregatorSteps.getPing(), HttpStatus.SC_OK);
  }

  @Feature("Webhook GET /health/ping")
  @Test(description = "Webhook is healthy")
  void webhookIsHealthy() {
    webhookSteps.verify().verifyResponseStatusCode(webhookSteps.getPing(), HttpStatus.SC_OK);
  }
}
