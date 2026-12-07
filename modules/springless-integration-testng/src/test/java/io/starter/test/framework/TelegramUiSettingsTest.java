package io.starter.test.framework;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import io.starter.config.TelegramUiConfig;
import io.starter.model.telegram.TelegramUiSettings;

import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TelegramUiSettingsTest {

  private static final Path MODULE = Path.of("module").toAbsolutePath();
  private static final String PROFILE = ".telegram-web-profile";
  private static final String WEB_URL = "https://web.telegram.org/k/?test=1";
  private static final int TIMEOUT_SECONDS = 30;

  @Test
  void relativeProfileResolvesAgainstModuleDir() {
    TelegramUiSettings settings = TelegramUiConfig.fromProperties(properties(Map.of()), MODULE);

    assertThat(settings.profileDir()).isEqualTo(MODULE.resolve(PROFILE).normalize());
  }

  @Test
  void absoluteProfileIsKept() {
    Path elsewhere = Path.of("elsewhere").toAbsolutePath().normalize();

    TelegramUiSettings settings = TelegramUiConfig.fromProperties(
        properties(Map.of("TG_WEB_PROFILE_DIR", elsewhere.toString())), MODULE);

    assertThat(settings.profileDir()).isEqualTo(elsewhere);
  }

  @Test
  void defaults() {
    TelegramUiSettings settings = TelegramUiConfig.fromProperties(properties(Map.of()), MODULE);

    assertThat(settings.webUrl()).isEqualTo(WEB_URL);
    assertThat(settings.headless()).isFalse();
    assertThat(settings.replyTimeout()).isEqualTo(Duration.ofSeconds(TIMEOUT_SECONDS));
  }

  @Test
  void missingFirstNameFailsNamingTheKey() {
    assertThatThrownBy(() -> TelegramUiSettings.of(PROFILE, WEB_URL, false, null, "some_bot", TIMEOUT_SECONDS, MODULE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("E2E_TELEGRAM_USER_FIRST_NAME");
  }

  @Test
  void blankBotUsernameFailsNamingTheKey() {
    assertThatThrownBy(() -> TelegramUiSettings.of(PROFILE, WEB_URL, false, "Tester", " ", TIMEOUT_SECONDS, MODULE))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("E2E_TELEGRAM_BOT_USERNAME");
  }

  @Test
  void loginNeedsNeitherFirstNameNorBotAndIsAlwaysHeaded() {
    TelegramUiSettings settings = TelegramUiSettings.forLogin(PROFILE, WEB_URL, TIMEOUT_SECONDS, MODULE);

    assertThat(settings.profileDir()).isEqualTo(MODULE.resolve(PROFILE).normalize());
    assertThat(settings.headless()).isFalse();
  }

  private static Map<String, String> properties(Map<String, String> overrides) {
    Map<String, String> properties = new HashMap<>(
        Map.of("E2E_TELEGRAM_USER_FIRST_NAME", "Tester", "E2E_TELEGRAM_BOT_USERNAME", "some_bot"));
    properties.putAll(overrides);
    return properties;
  }
}
