package io.starter.service.telegram.web;

import java.time.Duration;

import io.starter.service.telegram.web.component.Composer;
import io.starter.service.telegram.web.component.MessageList;
import io.starter.service.telegram.web.component.ReplyKeyboard;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.Selenide;
import dev.quokkify.impl.Page;
import org.openqa.selenium.support.FindBy;

/**
 * A chat in Telegram Web K, split into its parts. All Web K selectors live in this page and its components;
 * the markup is not a public contract.
 */
public class TelegramWebChatPage implements Page {

  @FindBy(css = ".chat-input-main")
  private Composer composer;

  @FindBy(css = ".bubbles")
  private MessageList messages;

  @FindBy(css = ".reply-keyboard")
  private ReplyKeyboard replyKeyboard;

  public void openChat(String webUrl, String botUsername, Duration timeout) {
    String bot = botUsername.startsWith("@") ? botUsername.substring(1) : botUsername;
    Selenide.open(webUrl + "#@" + bot);
    // Web K ignores a hash-only change of an already loaded page; a reload opens the chat
    Selenide.refresh();
    composer.input().shouldBe(Condition.visible, timeout);
  }

  public Composer composer() {
    return composer;
  }

  public MessageList messages() {
    return messages;
  }

  public ReplyKeyboard replyKeyboard() {
    return replyKeyboard;
  }
}
