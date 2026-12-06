package io.starter.telegram.web;

import java.time.Duration;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.ElementsCollection;
import com.codeborne.selenide.Selenide;
import com.codeborne.selenide.SelenideElement;
import dev.quokkify.impl.Page;
import org.openqa.selenium.Keys;

import static com.codeborne.selenide.Selenide.$;
import static com.codeborne.selenide.Selenide.$$;

/**
 * A chat in Telegram Web K. All Web K selectors live here; the markup is not a public contract.
 * Messages are ordered by their {@code data-mid} attribute (temporary ids of unsent messages are fractional).
 */
public class TelegramWebChatPage implements Page {

  static final String COMPOSER = ".input-message-input[contenteditable='true']";
  static final String BUBBLE = ".bubble[data-mid]";
  static final String INCOMING = ".bubble.is-in[data-mid]";
  static final String MESSAGE_TEXT = ".message";
  static final String BOLD = "strong";
  static final String REPLY_KEYBOARD_BUTTONS = ".reply-keyboard button";
  static final String INLINE_BUTTONS = ".reply-markup-button";

  private static final String MID = "data-mid";
  private static final String STALE = "data-ui-check-stale";

  public void openChat(String webUrl, String botUsername, Duration timeout) {
    String bot = botUsername.startsWith("@") ? botUsername.substring(1) : botUsername;
    Selenide.open(webUrl + "#@" + bot);
    // Web K ignores a hash-only change of an already loaded page; a reload opens the chat
    Selenide.refresh();
    $(COMPOSER).shouldBe(Condition.visible, timeout);
  }

  public void send(String text) {
    SelenideElement composer = $(COMPOSER);
    composer.click();
    composer.sendKeys(text);
    composer.sendKeys(Keys.ENTER);
  }

  /** The newest message id currently rendered in the chat, or 0 when the chat is empty. */
  public double newestMid() {
    return $$(BUBBLE).asFixedIterable().stream()
        .mapToDouble(TelegramWebChatPage::mid)
        .max()
        .orElse(0);
  }

  /** The oldest incoming message newer than {@code mid}. */
  public SelenideElement incomingAfter(double mid) {
    return $$(INCOMING)
        .filter(Condition.match("data-mid > " + mid, element -> parseMid(element.getAttribute(MID)) > mid))
        .first();
  }

  public SelenideElement message(double mid) {
    return $(".bubble[data-mid='" + formatMid(mid) + "']");
  }

  public SelenideElement text(SelenideElement bubble) {
    return bubble.$(MESSAGE_TEXT);
  }

  public ElementsCollection boldParts(SelenideElement bubble) {
    return bubble.$$(MESSAGE_TEXT + " " + BOLD);
  }

  public ElementsCollection replyKeyboardButtons() {
    return $$(REPLY_KEYBOARD_BUTTONS);
  }

  /**
   * Marks the reply keyboard currently on screen. A reply keyboard stays visible until it is replaced, so checks
   * after the next action accept only buttons rendered by a new reply.
   */
  public void markReplyKeyboardStale() {
    Selenide.executeJavaScript(
        "var stale = arguments[1];"
            + " document.querySelectorAll(arguments[0]).forEach(function (b) { b.setAttribute(stale, ''); });",
        REPLY_KEYBOARD_BUTTONS, STALE);
  }

  public ElementsCollection freshReplyKeyboardButtons() {
    return $$(REPLY_KEYBOARD_BUTTONS + ":not([" + STALE + "])");
  }

  public ElementsCollection inlineButtons(SelenideElement bubble) {
    return bubble.$$(INLINE_BUTTONS);
  }

  public void pressReplyButton(String label, Duration timeout) {
    replyKeyboardButtons().findBy(Condition.text(label)).shouldBe(Condition.visible, timeout).click();
  }

  public void pressInlineButton(SelenideElement bubble, String label, Duration timeout) {
    inlineButtons(bubble).findBy(Condition.text(label)).shouldBe(Condition.visible, timeout).click();
  }

  public static double mid(SelenideElement bubble) {
    return parseMid(bubble.getAttribute(MID));
  }

  static double parseMid(String value) {
    return value == null || value.isBlank() ? 0 : Double.parseDouble(value);
  }

  private static String formatMid(double mid) {
    return mid == Math.rint(mid) ? String.valueOf((long) mid) : String.valueOf(mid);
  }
}
