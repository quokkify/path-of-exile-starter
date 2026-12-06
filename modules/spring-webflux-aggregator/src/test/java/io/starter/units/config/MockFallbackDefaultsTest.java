package io.starter.units.config;

import io.starter.config.NinjaConfiguration;
import io.starter.config.PathOfExileConfiguration;

import org.aeonbits.owner.ConfigFactory;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class MockFallbackDefaultsTest {

  @Test
  void fallbackIsOffByDefault() {
    assertThat(ConfigFactory.create(NinjaConfiguration.class).useMockServerAsFallback()).isFalse();
    assertThat(ConfigFactory.create(PathOfExileConfiguration.class).useMockServerAsFallback()).isFalse();
  }
}
