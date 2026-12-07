package io.starter.step;

import io.starter.config.TelegramUiConfig;
import io.starter.helper.ChatScreenshots;
import io.starter.model.telegram.TelegramUiSettings;
import io.starter.service.telegram.web.TelegramBrowser;
import io.starter.service.telegram.web.TelegramWebChatPage;
import io.starter.service.telegram.web.component.MessageList;
import io.starter.verification.TelegramWebChatVerification;

import com.codeborne.selenide.Selenide;
import dev.quokkify.model.PageSteps;
import io.qameta.allure.Step;

/**
 * Talks to the bot through Telegram Web. Replies are looked up only after the newest message that existed
 * before the last action, so older history never satisfies a check.
 */
public class TelegramWebChatSteps
    extends PageSteps<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage> {

  private TelegramUiSettings settings;
  private double anchor;
  private double rememberedReply;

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

  @Step("Press inline button \"{label}\"")
  public TelegramWebChatSteps pressInlineButton(String label) {
    page.messages().pressInlineButton(page.messages().incomingAfter(anchor), label, settings.replyTimeout());
    return this;
  }

  @Step("Remember the bot's reply")
  public TelegramWebChatSteps rememberReply() {
    rememberedReply = MessageList.mid(page.messages().incomingAfter(anchor));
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

  /** Id of the reply saved by {@link #rememberReply()}. */
  public double rememberedReply() {
    return rememberedReply;
  }
}
