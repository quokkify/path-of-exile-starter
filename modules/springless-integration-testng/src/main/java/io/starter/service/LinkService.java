package io.starter.service;

import dev.quokkify.service.ApiService;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;

/** Opens a link the bot shows to the user, the way a browser would: a plain GET. */
public class LinkService extends ApiService {

  public ValidatableResponse open(String url) {
    return get(getRequestSpecification(url, ContentType.ANY), "");
  }
}
