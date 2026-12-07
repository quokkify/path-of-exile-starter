package io.starter.test.telegram.ui;

import java.time.Duration;

import io.starter.test.BaseTest;

import dev.quokkify.annotation.Sequential;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Regression guard for the reply-keyboard check: a keyboard left on screen by an earlier reply must not satisfy it.
 */
@Epic("Telegram")
@Feature("Web UI")
public class StaleReplyKeyboardTest extends BaseTest {

  @BeforeClass
  void open() {
    telegramWebChatSteps.openSession();
  }

  @AfterClass(alwaysRun = true)
  void close() {
    telegramWebChatSteps.closeSession();
  }

  @Sequential
  @Test(description = "A reply keyboard from an earlier message does not satisfy the check")
  void keyboardFromEarlierMessageDoesNotCount() {
    telegramWebChatSteps
        .send("/start")
        .verify()
        .replyKeyboardContains("Start")
        .backToSteps()
        .pressReplyButton("Start")
        .verify()
        .replyContains("What options do you want to choose ?")
        .noFreshReplyButtonAppears("Start", Duration.ofSeconds(5));
  }
}
