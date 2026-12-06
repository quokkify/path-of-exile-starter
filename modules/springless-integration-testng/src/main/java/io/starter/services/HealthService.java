package io.starter.services;

import dev.quokkify.service.ApiService;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;

public class HealthService extends ApiService {

  private static final String PING = "/health/ping";

  private final String baseUrl;

  public HealthService(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public ValidatableResponse getPing() {
    return get(getRequestSpecification(baseUrl, ContentType.JSON), PING);
  }
}
