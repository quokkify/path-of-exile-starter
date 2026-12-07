package io.starter.test.framework;

import io.starter.test.BaseTest;

import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every test class creates all steps, so creating them must not need Telegram settings, a browser or a session.
 */
public class BaseStepsConstructionTest extends BaseTest {

  @Test
  void stepsAreCreatedWithoutTelegramSettings() {
    assertThat(aggregatorSteps).isNotNull();
    assertThat(webhookSteps).isNotNull();
    assertThat(telegramBotSteps).isNotNull();
    assertThat(telegramWebChatSteps).isNotNull();
  }
}
