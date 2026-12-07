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
 * Settings through Telegram Web. The checks change the settings of the test user and leave them at
 * Standard and Chaos Orbs.
 */
@Epic("Telegram")
@Feature("Web UI")
public class SettingsTest extends BaseTest {

  private static final String LISTENER = "AllureSelenide";

  @BeforeClass
  void openChat() {
    SelenideLogger.addListener(LISTENER, new AllureSelenide().screenshots(true).savePageSource(false));
    telegramWebChatSteps.openSession();
  }

  @AfterClass(alwaysRun = true)
  void restoreDefaultsAndCloseBrowser() {
    try {
      // a failed check may leave another league or currency chosen
      telegramWebChatSteps.chooseInSettings("Standard").chooseInSettings("Chaos Orbs");
    } finally {
      telegramWebChatSteps.closeSession();
      SelenideLogger.removeListener(LISTENER);
    }
  }

  @Sequential
  @Test(description = "Choosing a league moves the star, and the choice is still there in a new Settings message")
  void leagueChoiceMovesStarAndIsKept() {
    telegramWebChatSteps
        .chooseInSettings("Standard")
        .pressInlineButtonExactly("Hardcore")
        .verify()
        .replyContains("Hardcore ⭐")
        .replyDoesNotContain("Standard ⭐")
        .backToSteps()
        .pressInlineButtonExactly("Standard")
        .verify()
        .replyContains("Standard ⭐")
        .replyDoesNotContain("Hardcore ⭐")
        .backToSteps()
        .attachScreenshot("League chosen")
        .send("/settings")
        .verify()
        .replyContains("Standard ⭐")
        .replyDoesNotContain("Hardcore ⭐");
  }

  @Sequential
  @Test(description = "Choosing a currency moves the star, and the choice is still there in a new Settings message")
  void currencyChoiceMovesStarAndIsKept() {
    telegramWebChatSteps
        .chooseInSettings("Chaos Orbs")
        .pressInlineButtonExactly("Divine Orbs")
        .verify()
        .replyContains("Divine Orbs ⭐")
        .replyDoesNotContain("Chaos Orbs ⭐")
        .backToSteps()
        .pressInlineButtonExactly("Chaos Orbs")
        .verify()
        .replyContains("Chaos Orbs ⭐")
        .replyDoesNotContain("Divine Orbs ⭐")
        .backToSteps()
        .attachScreenshot("Currency chosen")
        .send("/settings")
        .verify()
        .replyContains("Chaos Orbs ⭐")
        .replyDoesNotContain("Divine Orbs ⭐");
  }
}
