package io.starter.step;

import java.util.Objects;

import io.starter.config.TelegramUiConfig;
import io.starter.helper.ChatScreenshots;
import io.starter.model.telegram.TelegramUiSettings;
import io.starter.service.telegram.web.TelegramBrowser;
import io.starter.service.telegram.web.TelegramWebChatPage;
import io.starter.service.telegram.web.component.MessageList;
import io.starter.verification.TelegramWebChatVerification;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.Selenide;
import dev.quokkify.model.PageSteps;
import io.qameta.allure.Step;

/**
 * Talks to the bot through Telegram Web. Replies are looked up only after the newest message that existed
 * before the last action, so older history never satisfies a check.
 */
public class TelegramWebChatSteps
    extends PageSteps<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage> {

  /** Mark of the current choice in the Settings message. */
  public static final String SELECTED = "⭐";

  private TelegramUiSettings settings;
  private double anchor;
  private double rememberedReply;
  private int rememberedPage;
  private int rememberedPages;

  public TelegramWebChatSteps() {
    this.page = Selenide.page(TelegramWebChatPage.class);
    this.verification = new TelegramWebChatVerification(this, page);
  }

  @Step("Open Telegram Web with the saved session")
  public TelegramWebChatSteps openSession() {
    settings = TelegramUiConfig.settings();
    verification.withTimeout(settings.replyTimeout());
    TelegramBrowser.configure(settings);
    TelegramBrowser.openAndRequireSession(settings);
    return openChat();
  }

  @Step("Close the browser")
  public void closeSession() {
    Selenide.closeWebDriver();
  }

  @Step("Open the chat with the bot")
  public TelegramWebChatSteps openChat() {
    page.openChat(settings.webUrl(), settings.botUsername(), settings.replyTimeout());
    return this;
  }

  @Step("Send \"{text}\"")
  public TelegramWebChatSteps send(String text) {
    markBeforeAction();
    page.composer().send(text);
    return this;
  }

  @Step("Press reply button \"{label}\"")
  public TelegramWebChatSteps pressReplyButton(String label) {
    markBeforeAction();
    page.replyKeyboard().press(label, settings.replyTimeout());
    return this;
  }

  @Step("Send \"{text}\", wait for the reply keyboard and press \"{label}\"")
  public TelegramWebChatSteps pressReplyButtonAfter(String text, String label) {
    return send(text).verify().replyKeyboardContains(label).backToSteps().pressReplyButton(label);
  }

  @Step("Press inline button \"{label}\"")
  public TelegramWebChatSteps pressInlineButton(String label) {
    page.messages().pressInlineButton(page.messages().incomingAfter(anchor), label, settings.replyTimeout());
    return this;
  }

  @Step("Press the inline button named exactly \"{label}\"")
  public TelegramWebChatSteps pressInlineButtonExactly(String label) {
    page.messages().pressInlineButtonExactly(page.messages().incomingAfter(anchor), label, settings.replyTimeout());
    return this;
  }

  @Step("Choose \"{choice}\" in Settings")
  public TelegramWebChatSteps chooseInSettings(String choice) {
    return send("/settings")
        .pressInlineButtonExactly(choice)
        .verify()
        .replyContains(choice + " " + SELECTED)
        .backToSteps();
  }

  @Step("Open Skills of league \"{league}\"")
  public TelegramWebChatSteps openSkillsOf(String league) {
    return chooseInSettings(league)
        .pressReplyButtonAfter("/start", "Start")
        .pressInlineButton("Skills")
        .verify()
        .replyInlineButtonsContain("Link to guide")
        .backToSteps();
  }

  @Step("Remember the bot's reply")
  public TelegramWebChatSteps rememberReply() {
    rememberedReply = MessageList.mid(page.messages().incomingAfter(anchor));
    return this;
  }

  @Step("Remember the page counter of the bot's reply")
  public TelegramWebChatSteps rememberPageCounter() {
    String counter = page.messages().pageCounter(page.messages().incomingAfter(anchor))
        .shouldBe(Condition.visible, settings.replyTimeout())
        .getDomProperty("innerText");
    String[] parts = Objects.requireNonNullElse(counter, "").strip().split("/");
    if (parts.length != 2) {
      throw new IllegalStateException("The page counter is not of the form page/pages: \"" + counter + "\"");
    }
    rememberedPage = Integer.parseInt(parts[0]);
    rememberedPages = Integer.parseInt(parts[1]);
    return this;
  }

  @Step("Attach screenshot \"{name}\"")
  public TelegramWebChatSteps attachScreenshot(String name) {
    ChatScreenshots.attach(name);
    return this;
  }

  private void markBeforeAction() {
    anchor = page.messages().newestMid();
    page.replyKeyboard().markStale();
  }

  public String userFirstName() {
    return settings.userFirstName();
  }

  /** Newest message id that existed before the last action; replies are looked up after it. */
  public double anchor() {
    return anchor;
  }

  /** Page shown when {@link #rememberPageCounter()} was called. */
  public int rememberedPage() {
    return rememberedPage;
  }

  /** Number of pages when {@link #rememberPageCounter()} was called. */
  public int rememberedPages() {
    return rememberedPages;
  }

  /** Id of the reply saved by {@link #rememberReply()}. */
  public double rememberedReply() {
    return rememberedReply;
  }
}
