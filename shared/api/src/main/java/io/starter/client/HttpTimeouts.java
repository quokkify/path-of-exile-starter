package io.starter.client;

import java.time.Duration;

import io.netty.channel.ChannelOption;
import io.starter.config.HttpTimeoutConfiguration;

import org.aeonbits.owner.ConfigCache;
import reactor.netty.http.client.HttpClient;

public final class HttpTimeouts {

  private HttpTimeouts() {
  }

  public static HttpClient apply(HttpClient client, Duration connect, Duration response) {
    return client
        .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, Math.toIntExact(connect.toMillis()))
        .responseTimeout(response);
  }

  public static HttpClient defaults() {
    HttpTimeoutConfiguration config = ConfigCache.getOrCreate(HttpTimeoutConfiguration.class);
    return apply(HttpClient.create(), connectTimeout(config.connectTimeoutMs()),
        responseTimeout(config.responseTimeoutMs()));
  }

  public static Duration responseTimeout() {
    return responseTimeout(ConfigCache.getOrCreate(HttpTimeoutConfiguration.class).responseTimeoutMs());
  }

  static Duration connectTimeout(long millis) {
    if (millis <= 0 || millis > Integer.MAX_VALUE) {
      throw new IllegalStateException(
          "HTTP_CONNECT_TIMEOUT_MS must be between 1 and " + Integer.MAX_VALUE + " milliseconds");
    }
    return Duration.ofMillis(millis);
  }

  static Duration responseTimeout(long millis) {
    if (millis <= 0) {
      throw new IllegalStateException("HTTP_RESPONSE_TIMEOUT_MS must be greater than 0 milliseconds");
    }
    return Duration.ofMillis(millis);
  }
}
