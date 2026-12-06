package io.starter.client;

import java.time.Duration;

import io.netty.channel.ChannelOption;

import org.testng.annotations.Test;
import reactor.netty.http.client.HttpClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class HttpTimeoutsTest {

  @Test
  public void appliesConnectAndResponseTimeouts() {
    HttpClient client = HttpTimeouts.apply(HttpClient.create(), Duration.ofSeconds(5), Duration.ofSeconds(30));

    assertThat(client.configuration().options().get(ChannelOption.CONNECT_TIMEOUT_MILLIS)).isEqualTo(5000);
    assertThat(client.configuration().responseTimeout()).isEqualTo(Duration.ofSeconds(30));
  }

  @Test
  public void defaultsMatchSpec() {
    HttpClient client = HttpTimeouts.defaults();

    assertThat(client.configuration().options().get(ChannelOption.CONNECT_TIMEOUT_MILLIS)).isEqualTo(5000);
    assertThat(client.configuration().responseTimeout()).isEqualTo(Duration.ofSeconds(30));
    assertThat(HttpTimeouts.responseTimeout()).isEqualTo(Duration.ofSeconds(30));
  }

  @Test
  public void rejectsNonPositiveConnectTimeout() {
    assertThatThrownBy(() -> HttpTimeouts.connectTimeout(0))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("HTTP_CONNECT_TIMEOUT_MS");
    assertThatThrownBy(() -> HttpTimeouts.connectTimeout(-1))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("HTTP_CONNECT_TIMEOUT_MS");
  }

  @Test
  public void rejectsConnectTimeoutThatDoesNotFitInt() {
    assertThatThrownBy(() -> HttpTimeouts.connectTimeout(Integer.MAX_VALUE + 1L))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("HTTP_CONNECT_TIMEOUT_MS");
    assertThat(HttpTimeouts.connectTimeout(Integer.MAX_VALUE)).isEqualTo(Duration.ofMillis(Integer.MAX_VALUE));
  }

  @Test
  public void rejectsNonPositiveResponseTimeout() {
    assertThatThrownBy(() -> HttpTimeouts.responseTimeout(0))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("HTTP_RESPONSE_TIMEOUT_MS");
    assertThatThrownBy(() -> HttpTimeouts.responseTimeout(-5))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("HTTP_RESPONSE_TIMEOUT_MS");
  }
}
