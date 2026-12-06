package io.starter.tests.telegram.web;

import java.time.Duration;

import io.starter.steps.TelegramWebChatSteps;
import io.starter.telegram.web.TelegramBrowser;
import io.starter.telegram.web.TelegramUiSettings;

import com.codeborne.selenide.Selenide;
import dev.quokkify.annotation.Sequential;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Regression guard for the reply-keyboard check: a keyboard left on screen by an earlier reply must not satisfy it.
 */
@Epic("Telegram")
@Feature("Web UI")
public class StaleReplyKeyboardTest {

  private TelegramWebChatSteps steps;

  @BeforeClass(groups = "telegram-ui")
  void open() {
    TelegramUiSettings settings = TelegramUiSettings.fromEnvironment();
    TelegramBrowser.configure(settings);
    TelegramBrowser.openAndRequireSession(settings);
    steps = new TelegramWebChatSteps(settings).openChat();
  }

  @AfterClass(groups = "telegram-ui", alwaysRun = true)
  void close() {
    Selenide.closeWebDriver();
  }

  @Sequential
  @Test(groups = "telegram-ui", description = "A reply keyboard from an earlier message does not satisfy the check")
  void keyboardFromEarlierMessageDoesNotCount() {
    steps.send("/start");
    steps.verify().replyKeyboardContains("Start");
    steps.pressReplyButton("Start");
    steps.verify().replyContains("What options do you want to choose ?");
    assertThatThrownBy(() -> steps.verify().withTimeout(Duration.ofSeconds(5)).replyKeyboardContains("Start"))
        .isInstanceOf(AssertionError.class);
  }
}
