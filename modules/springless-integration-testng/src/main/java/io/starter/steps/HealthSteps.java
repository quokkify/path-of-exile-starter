package io.starter.steps;

import io.starter.services.HealthService;

import dev.quokkify.step.ApiSteps;
import dev.quokkify.verification.ApiVerifier;
import io.qameta.allure.Step;
import io.restassured.response.ValidatableResponse;

public class HealthSteps extends ApiSteps<ApiVerifier> {

  private final HealthService healthService;

  public HealthSteps(String baseUrl) {
    this.healthService = new HealthService(baseUrl);
    this.verification = new ApiVerifier();
  }

  @Step("GET /health/ping")
  public ValidatableResponse getPing() {
    return healthService.getPing();
  }
}
