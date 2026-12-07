package io.starter.test.telegram.ui;

import io.starter.test.BaseTest;

import com.codeborne.selenide.logevents.SelenideLogger;
import dev.quokkify.annotation.Sequential;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.selenide.AllureSelenide;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

/**
 * Methods are {@link Sequential}: Selenide binds the browser to one thread, while the q4j suite runs tests in
 * parallel by default.
 */
@Epic("Telegram")
@Feature("Web UI")
public class TelegramWebChatTest extends BaseTest {

  private static final String GROUP = "telegram-ui";
  private static final String LISTENER = "AllureSelenide";
  private static final String QUESTION = "What options do you want to choose ?";

  @BeforeClass(groups = GROUP)
  void openChat() {
    SelenideLogger.addListener(LISTENER, new AllureSelenide().screenshots(true).savePageSource(false));
    telegramWebChatSteps.openSession();
  }

  @AfterClass(groups = GROUP, alwaysRun = true)
  void closeBrowser() {
    telegramWebChatSteps.closeSession();
    SelenideLogger.removeListener(LISTENER);
  }

  @Sequential
  @Test(groups = GROUP, description = "/start greeting shows the user's name in bold")
  void greetingShowsNameInBold() {
    telegramWebChatSteps
        .send("/start")
        .attachScreenshot("After /start")
        .verify()
        .replyContains("Greetings, Exile")
        .replyShowsUserFirstNameInBold()
        .replyHasNoVisibleAsterisks();
  }

  @Sequential
  @Test(groups = GROUP, description = "/start shows the main reply keyboard")
  void startShowsReplyKeyboard() {
    telegramWebChatSteps
        .send("/start")
        .verify()
        .replyKeyboardContains("Start", "Settings", "Feedback")
        .backToSteps()
        .attachScreenshot("Reply keyboard");
  }

  @Sequential
  @Test(groups = GROUP, description = "Start shows inline options and pressing one updates the message")
  void startOptionsUpdateMessage() {
    telegramWebChatSteps
        .send("/start")
        .verify()
        .replyKeyboardContains("Start")
        .backToSteps()
        .pressReplyButton("Start")
        .verify()
        .replyContains(QUESTION)
        .replyInlineButtonsContain("Skills", "Vendor Recipes", "Divination Recipes")
        .backToSteps()
        .attachScreenshot("Inline options")
        .rememberReply()
        .pressInlineButton("Vendor Recipes")
        .verify()
        .rememberedReplyNoLongerContains(QUESTION)
        .backToSteps()
        .attachScreenshot("After Vendor Recipes");
  }
}
