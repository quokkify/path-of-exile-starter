package io.starter.tests.units.config;

import io.starter.config.FeedbackSettings;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Epic("Telegram Webhook")
@Feature("Feedback")
public class FeedbackSettingsTest {

  @DataProvider
  Object[][] absent() {
    return new Object[][] {{null}, {""}, {"  "}};
  }

  @Test(dataProvider = "absent", description = "Without a chat id the feedback is off")
  void absentValueDisablesFeedback(String raw) {
    FeedbackSettings settings = FeedbackSettings.parse(raw);

    assertThat(settings.enabled()).isFalse();
    assertThat(settings.chatId()).isEmpty();
  }

  @DataProvider
  Object[][] present() {
    return new Object[][] {{"-1001234567890", -1001234567890L}, {" 42 ", 42L}};
  }

  @Test(dataProvider = "present", description = "A numeric chat id turns the feedback on")
  void numericValueEnablesFeedback(String raw, long expected) {
    FeedbackSettings settings = FeedbackSettings.parse(raw);

    assertThat(settings.enabled()).isTrue();
    assertThat(settings.chatId()).hasValue(expected);
  }

  @Test(description = "A malformed chat id fails naming the variable")
  void malformedValueFailsNamingTheVariable() {
    assertThatThrownBy(() -> FeedbackSettings.parse("abc"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("TELEGRAM_FEEDBACK_CHAT_ID")
        .hasMessageNotContaining("abc");
  }

  @Test
  void disabledIsOff() {
    assertThat(FeedbackSettings.disabled().enabled()).isFalse();
  }
}
