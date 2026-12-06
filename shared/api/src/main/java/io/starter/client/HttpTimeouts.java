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
    return apply(HttpClient.create(), Duration.ofMillis(config.connectTimeoutMs()), responseTimeout());
  }

  public static Duration responseTimeout() {
    return Duration.ofMillis(ConfigCache.getOrCreate(HttpTimeoutConfiguration.class).responseTimeoutMs());
  }
}
