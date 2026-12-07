package io.starter.test.telegram.e2e;

import io.starter.model.telegram.BotReply;
import io.starter.test.BaseTest;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

@Epic("Telegram")
@Feature("/start")
public class StartCommandTest extends BaseTest {

  @BeforeClass
  void openClient() {
    telegramBotSteps.openSession();
  }

  @AfterClass(alwaysRun = true)
  void closeClient() throws Exception {
    telegramBotSteps.closeSession();
  }

  @Test(description = "/start greets the user and shows the main menu")
  void startGreetsUserWithMainMenu() {
    telegramBotSteps
        .send("/start")
        .verify()
        .replyContains("Greetings, Exile")
        .replyContainsUserFirstName()
        .replyKeyboardIs(BotReply.Keyboard.REPLY)
        .replyButtonsContain("Start", "Settings", "Feedback");
  }
}
