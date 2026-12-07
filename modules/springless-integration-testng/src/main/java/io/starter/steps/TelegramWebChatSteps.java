package io.starter.steps;

import io.starter.telegram.web.TelegramUiSettings;
import io.starter.telegram.web.TelegramWebChatPage;

import dev.quokkify.model.PageSteps;
import io.qameta.allure.Step;

/**
 * Talks to the bot through Telegram Web. Replies are looked up only after the newest message that existed
 * before the last action, so older history never satisfies a check.
 */
public class TelegramWebChatSteps
    extends PageSteps<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage> {

  private final TelegramUiSettings settings;
  private double anchor;

  public TelegramWebChatSteps(TelegramUiSettings settings) {
    this.settings = settings;
    this.page = new TelegramWebChatPage();
    this.verification = new TelegramWebChatVerification(this, page, settings.replyTimeout());
  }

  @Step("Open the chat with the bot")
  public TelegramWebChatSteps openChat() {
    page.openChat(settings.webUrl(), settings.botUsername(), settings.replyTimeout());
    return this;
  }

  @Step("Send \"{text}\"")
  public TelegramWebChatSteps send(String text) {
    anchor = page.newestMid();
    page.markReplyKeyboardStale();
    page.send(text);
    return this;
  }

  @Step("Press reply button \"{label}\"")
  public TelegramWebChatSteps pressReplyButton(String label) {
    anchor = page.newestMid();
    page.markReplyKeyboardStale();
    page.pressReplyButton(label, settings.replyTimeout());
    return this;
  }

  @Step("Press inline button \"{label}\"")
  public TelegramWebChatSteps pressInlineButton(String label) {
    page.pressInlineButton(page.incomingAfter(anchor), label, settings.replyTimeout());
    return this;
  }

  /** Id of the bot's reply to the last action. */
  public double lastReplyMid() {
    return TelegramWebChatPage.mid(page.incomingAfter(anchor));
  }

  double anchor() {
    return anchor;
  }
}
