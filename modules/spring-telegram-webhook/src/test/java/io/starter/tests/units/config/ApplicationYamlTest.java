package io.starter.tests.units.config;

import java.io.IOException;
import java.util.List;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.http.codec.autoconfigure.HttpCodecsProperties;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Telegram Webhook")
@Feature("Configuration")
public class ApplicationYamlTest {

  @Test(description = "Regression guard: the codec buffer limit is bound from the key Spring Boot reads")
  void codecMaxInMemorySizeIsBoundTo256Kb() throws IOException {
    List<PropertySource<?>> sources =
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"));
    Binder binder = new Binder(ConfigurationPropertySources.from(sources));

    HttpCodecsProperties properties =
        binder.bind("spring.http.codecs", HttpCodecsProperties.class).get();

    assertThat(properties.getMaxInMemorySize()).isEqualTo(DataSize.ofKilobytes(256));
  }
}
