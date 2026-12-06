package io.starter.client;

import java.time.Duration;

import io.netty.channel.ChannelOption;

import org.testng.annotations.Test;
import reactor.netty.http.client.HttpClient;

import static org.assertj.core.api.Assertions.assertThat;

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
}
