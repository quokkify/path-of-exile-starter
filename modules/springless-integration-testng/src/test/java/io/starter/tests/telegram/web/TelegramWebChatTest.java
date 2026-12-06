package io.starter.tests.telegram.web;

import io.starter.steps.TelegramWebChatSteps;
import io.starter.telegram.web.TelegramBrowser;
import io.starter.telegram.web.TelegramUiSettings;

import com.codeborne.selenide.Selenide;
import com.codeborne.selenide.logevents.SelenideLogger;
import dev.quokkify.annotation.Sequential;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.selenide.AllureSelenide;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

@Epic("Telegram")
@Feature("Web UI")
/**
 * Methods are {@link Sequential}: Selenide binds the browser to one thread, while the q4j suite runs tests in
 * parallel by default.
 */
public class TelegramWebChatTest {

  private static final String GROUP = "telegram-ui";
  private static final String LISTENER = "AllureSelenide";
  private static final String QUESTION = "What options do you want to choose ?";

  private TelegramUiSettings settings;
  private TelegramWebChatSteps steps;

  @BeforeClass(groups = GROUP)
  void openChat() {
    settings = TelegramUiSettings.fromEnvironment();
    TelegramBrowser.configure(settings);
    SelenideLogger.addListener(LISTENER, new AllureSelenide().screenshots(true).savePageSource(false));
    TelegramBrowser.openAndRequireSession(settings);
    steps = new TelegramWebChatSteps(settings).openChat();
  }

  @AfterClass(groups = GROUP, alwaysRun = true)
  void closeBrowser() {
    Selenide.closeWebDriver();
    SelenideLogger.removeListener(LISTENER);
  }

  @Sequential
  @Test(groups = GROUP, description = "/start greeting shows the user's name in bold")
  void greetingShowsNameInBold() {
    steps.send("/start");
    ChatScreenshots.attach("After /start");
    steps.verify()
        .replyContains("Greetings, Exile")
        .replyShowsBold(settings.userFirstName())
        .replyHasNoVisibleAsterisks();
  }

  @Sequential
  @Test(groups = GROUP, description = "/start shows the main reply keyboard")
  void startShowsReplyKeyboard() {
    steps.send("/start");
    steps.verify().replyKeyboardContains("Start", "Settings", "Feedback");
    ChatScreenshots.attach("Reply keyboard");
  }

  @Sequential
  @Test(groups = GROUP, description = "Start shows inline options and pressing one updates the message")
  void startOptionsUpdateMessage() {
    steps.send("/start");
    steps.verify().replyKeyboardContains("Start");
    steps.pressReplyButton("Start");
    steps.verify()
        .replyContains(QUESTION)
        .replyInlineButtonsContain("Skills", "Vendor Recipes", "Divination Recipes");
    ChatScreenshots.attach("Inline options");
    double question = steps.lastReplyMid();
    steps.pressInlineButton("Vendor Recipes");
    steps.verify().messageNoLongerContains(question, QUESTION);
    ChatScreenshots.attach("After Vendor Recipes");
  }
}
