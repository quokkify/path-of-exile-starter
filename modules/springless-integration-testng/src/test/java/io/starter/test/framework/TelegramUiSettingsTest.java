package io.starter.test.framework;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import io.starter.config.TelegramUiConfiguration;
import io.starter.service.telegram.web.TelegramUiSettings;

import org.aeonbits.owner.ConfigFactory;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TelegramUiSettingsTest {

  private static final Path ROOT = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath();
  private static final Path MODULE = ROOT.resolve("module");

  @Test
  void relativeProfileResolvesAgainstModuleDir() {
    TelegramUiSettings settings = TelegramUiSettings.from(config(Map.of()), MODULE);

    assertThat(settings.profileDir()).isEqualTo(MODULE.resolve(".telegram-web-profile").normalize());
  }

  @Test
  void absoluteProfileIsKept() {
    Path elsewhere = ROOT.resolve("elsewhere").normalize();

    TelegramUiSettings settings = TelegramUiSettings.from(
        config(Map.of("TG_WEB_PROFILE_DIR", elsewhere.toString())), MODULE);

    assertThat(settings.profileDir()).isEqualTo(elsewhere);
  }

  @Test
  void defaults() {
    TelegramUiSettings settings = TelegramUiSettings.from(config(Map.of()), MODULE);

    assertThat(settings.webUrl()).isEqualTo("https://web.telegram.org/k/?test=1");
    assertThat(settings.headless()).isFalse();
    assertThat(settings.replyTimeout()).isEqualTo(Duration.ofSeconds(30));
  }

  @Test
  void missingFirstNameFailsNamingTheKey() {
    assertThatThrownBy(() -> TelegramUiSettings.from(new StubConfig(null, "some_bot"), MODULE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("E2E_TELEGRAM_USER_FIRST_NAME");
  }

  @Test
  void blankBotUsernameFailsNamingTheKey() {
    assertThatThrownBy(() -> TelegramUiSettings.from(new StubConfig("Tester", " "), MODULE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("E2E_TELEGRAM_BOT_USERNAME");
  }

  private static TelegramUiConfiguration config(Map<String, String> overrides) {
    Map<String, String> props = new HashMap<>(required());
    props.putAll(overrides);
    return ConfigFactory.create(TelegramUiConfiguration.class, props);
  }

  @Test
  void loginNeedsNeitherFirstNameNorBotAndIsAlwaysHeaded() {
    TelegramUiSettings settings = TelegramUiSettings.forLogin(new StubConfig(null, null), MODULE);

    assertThat(settings.profileDir()).isEqualTo(MODULE.resolve(".telegram-web-profile").normalize());
    assertThat(settings.headless()).isFalse();
  }

  /** Bypasses the environment, which owner ranks above imported properties. */
  private record StubConfig(String userFirstName, String botUsername) implements TelegramUiConfiguration {

    @Override
    public String profileDir() {
      return ".telegram-web-profile";
    }

    @Override
    public String webUrl() {
      return "https://web.telegram.org/k/?test=1";
    }

    @Override
    public boolean headless() {
      return false;
    }

    @Override
    public int replyTimeoutSeconds() {
      return 30;
    }
  }

  private static Map<String, String> required() {
    return Map.of("E2E_TELEGRAM_USER_FIRST_NAME", "Tester", "E2E_TELEGRAM_BOT_USERNAME", "some_bot");
  }
}
