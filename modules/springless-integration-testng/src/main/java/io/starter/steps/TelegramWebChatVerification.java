package io.starter.steps;

import java.time.Duration;
import java.util.Arrays;

import io.starter.telegram.web.TelegramWebChatPage;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.SelenideElement;
import dev.quokkify.model.Verification;
import io.qameta.allure.Step;
import org.openqa.selenium.WebElement;

public class TelegramWebChatVerification
    extends Verification<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage> {

  public TelegramWebChatVerification(TelegramWebChatSteps steps, TelegramWebChatPage page, Duration timeout) {
    super(steps, page);
    withTimeout(timeout);
  }

  @Step("Bot reply contains \"{text}\"")
  public TelegramWebChatVerification replyContains(String text) {
    page.text(reply()).shouldHave(Condition.innerText(text), getTimeout());
    return this;
  }

  @Step("Bot reply shows \"{text}\" in bold")
  public TelegramWebChatVerification replyShowsBold(String text) {
    page.boldParts(reply())
        .findBy(Condition.match("innerText is \"" + text + "\"", element -> text.equals(innerText(element))))
        .shouldBe(Condition.exist, getTimeout());
    return this;
  }

  @Step("Bot reply shows no literal asterisks")
  public TelegramWebChatVerification replyHasNoVisibleAsterisks() {
    page.text(reply()).shouldBe(Condition.visible, getTimeout()).shouldNotHave(Condition.innerText("*"));
    return this;
  }

  @Step("Reply keyboard contains {labels}")
  public TelegramWebChatVerification replyKeyboardContains(String... labels) {
    reply().shouldBe(Condition.exist, getTimeout());
    Arrays.stream(labels).forEach(label ->
        page.freshReplyKeyboardButtons().findBy(Condition.text(label)).shouldBe(Condition.visible, getTimeout()));
    return this;
  }

  @Step("Bot reply has inline buttons {labels}")
  public TelegramWebChatVerification replyInlineButtonsContain(String... labels) {
    SelenideElement reply = reply();
    Arrays.stream(labels).forEach(label ->
        page.inlineButtons(reply).findBy(Condition.text(label)).shouldBe(Condition.visible, getTimeout()));
    return this;
  }

  @Step("Message no longer contains \"{text}\"")
  public TelegramWebChatVerification messageNoLongerContains(double mid, String text) {
    page.text(page.message(mid)).shouldNotHave(Condition.innerText(text), getTimeout());
    return this;
  }

  // Web K wraps single-line text in display:contents spans that WebDriver getText() skips; innerText keeps it
  private static String innerText(WebElement element) {
    String value = element.getDomProperty("innerText");
    return value == null ? "" : value.strip();
  }

  private SelenideElement reply() {
    return page.incomingAfter(backToSteps().anchor());
  }
}
