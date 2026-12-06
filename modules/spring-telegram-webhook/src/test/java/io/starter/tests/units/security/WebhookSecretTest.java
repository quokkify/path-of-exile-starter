package io.starter.tests.units.security;

import io.starter.security.WebhookSecret;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Epic("Telegram Webhook")
@Feature("Webhook secret token")
public class WebhookSecretTest {

  private static final String SECRET = "abc_DEF-123";

  @Test(description = "Exact header value matches")
  void acceptsValidToken() {
    assertThat(WebhookSecret.of(SECRET).matches(SECRET)).isTrue();
  }

  @Test(description = "Case and whitespace differences do not match")
  void rejectsWrongCaseAndWhitespace() {
    WebhookSecret secret = WebhookSecret.of(SECRET);
    assertThat(secret.matches("ABC_def-123")).isFalse();
    assertThat(secret.matches(SECRET + " ")).isFalse();
  }

  @Test(description = "Missing header does not match")
  void rejectsNullHeader() {
    assertThat(WebhookSecret.of(SECRET).matches(null)).isFalse();
  }

  @Test(description = "Missing or malformed config fails fast")
  void rejectsBlankOrMalformedConfig() {
    for (String raw : new String[] {null, "", "has space", "x".repeat(257)}) {
      assertThatThrownBy(() -> WebhookSecret.of(raw))
          .isInstanceOf(IllegalStateException.class)
          .hasMessage("TELEGRAM_BOT_SECRET_TOKEN is missing or malformed");
    }
  }

  @Test(description = "toString does not reveal the value")
  void toStringHidesValue() {
    assertThat(WebhookSecret.of(SECRET).toString()).doesNotContain(SECRET);
  }
}
