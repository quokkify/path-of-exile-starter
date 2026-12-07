package io.starter.verification;

import java.util.Arrays;

import io.starter.model.telegram.BotReply;
import io.starter.step.TelegramBotSteps;

import io.qameta.allure.Step;

import static org.assertj.core.api.Assertions.assertThat;

public class TelegramBotVerification {

  private final TelegramBotSteps steps;

  public TelegramBotVerification(TelegramBotSteps steps) {
    this.steps = steps;
  }

  @Step("Bot reply contains \"{text}\"")
  public TelegramBotVerification replyContains(String text) {
    assertThat(steps.lastReply().text()).contains(text);
    return this;
  }

  @Step("Bot reply contains the user's first name")
  public TelegramBotVerification replyContainsUserFirstName() {
    assertThat(steps.lastReply().text()).contains(steps.userFirstName());
    return this;
  }

  @Step("Bot reply has a {keyboard} keyboard")
  public TelegramBotVerification replyKeyboardIs(BotReply.Keyboard keyboard) {
    assertThat(steps.lastReply().keyboard()).isEqualTo(keyboard);
    return this;
  }

  @Step("Bot reply buttons contain {labels}")
  public TelegramBotVerification replyButtonsContain(String... labels) {
    Arrays.stream(labels).forEach(label ->
        assertThat(steps.lastReply().buttons()).anySatisfy(button -> assertThat(button).contains(label)));
    return this;
  }

  public TelegramBotSteps backToSteps() {
    return steps;
  }
}
