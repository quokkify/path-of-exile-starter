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
 * Answers and section navigation through Telegram Web. The Skills checks need skill prices for Standard, so they
 * switch the test user to that league first.
 */
@Epic("Telegram")
@Feature("Web UI")
public class SectionsTest extends BaseTest {

  private static final String QUESTION = "What would you like to see?";
  private static final String LISTENER = "AllureSelenide";

  @BeforeClass
  void openChat() {
    SelenideLogger.addListener(LISTENER, new AllureSelenide().screenshots(true).savePageSource(false));
    telegramWebChatSteps.openSession();
  }

  @AfterClass(alwaysRun = true)
  void closeBrowser() {
    telegramWebChatSteps.closeSession();
    SelenideLogger.removeListener(LISTENER);
  }

  @Sequential
  @Test(description = "Unknown text is answered with a hint and the menu")
  void unknownTextGetsHint() {
    telegramWebChatSteps
        .send("what can you do")
        .attachScreenshot("After unknown text")
        .verify()
        .replyContains("I did not get that")
        .replyKeyboardContains("Start", "Settings");
  }

  @Sequential
  @Test(description = "/help explains the bot")
  void helpExplainsBot() {
    telegramWebChatSteps
        .send("/help")
        .verify()
        .replyContains("Skills, Vendor Recipes or Divination Recipes")
        .replyContains("/help - show this message");
  }

  @Sequential
  @Test(description = "Back turns the opened section into the section choice again")
  void backReturnsToSectionChoice() {
    telegramWebChatSteps
        .pressReplyButtonAfter("/start", "Start")
        .verify()
        .replyContains(QUESTION)
        .backToSteps()
        .pressInlineButton("Divination Recipes")
        .verify()
        .replyDoesNotContain(QUESTION)
        .replyInlineButtonsContain("Back")
        .backToSteps()
        .pressInlineButton("Back")
        .verify()
        .replyContains(QUESTION)
        .replyInlineButtonsContain("Skills", "Vendor Recipes", "Divination Recipes")
        .replyHasNoInlineButton("Back");
  }

  @Sequential
  @Test(description = "Skills arrows move through the pages and back")
  void skillsArrowsChangePage() {
    telegramWebChatSteps
        .openSkillsOf("Standard")
        .rememberPageCounter()
        .verify()
        .rememberedCounterHasSeveralPages()
        .backToSteps()
        .pressInlineButton("➡️")
        .verify()
        .pageCounterShowsNextPage()
        .backToSteps()
        .attachScreenshot("Next page of Skills")
        .pressInlineButton("⬅️")
        .verify()
        .pageCounterShowsRememberedPage();
  }

  @Sequential
  @Test(description = "Link to guide leads to a page that answers")
  void guideLinkOpens() {
    telegramWebChatSteps
        .openSkillsOf("Standard")
        .verify()
        .inlineLinkOpens("Link to guide");
  }
}
