package io.starter.verification;

import java.time.Duration;
import java.util.Arrays;

import io.starter.service.LinkService;
import io.starter.service.telegram.web.TelegramWebChatPage;
import io.starter.step.TelegramWebChatSteps;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.SelenideElement;
import dev.quokkify.model.Verification;
import io.qameta.allure.Step;
import org.apache.http.HttpStatus;
import org.openqa.selenium.WebElement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class TelegramWebChatVerification
    extends Verification<TelegramWebChatSteps, TelegramWebChatVerification, TelegramWebChatPage> {

  public TelegramWebChatVerification(TelegramWebChatSteps steps, TelegramWebChatPage page) {
    super(steps, page);
  }

  @Step("Bot reply contains \"{text}\"")
  public TelegramWebChatVerification replyContains(String text) {
    page.messages().text(reply()).shouldHave(Condition.innerText(text), getTimeout());
    return this;
  }

  @Step("Bot reply does not contain \"{text}\"")
  public TelegramWebChatVerification replyDoesNotContain(String text) {
    reply().shouldBe(Condition.exist, getTimeout());
    page.messages().text(reply()).shouldNotHave(Condition.innerText(text), getTimeout());
    return this;
  }

  @Step("Bot reply shows \"{text}\" in bold")
  public TelegramWebChatVerification replyShowsBold(String text) {
    page.messages().boldParts(reply())
        .findBy(Condition.match("innerText is \"" + text + "\"", element -> text.equals(innerText(element))))
        .shouldBe(Condition.exist, getTimeout());
    return this;
  }

  @Step("Bot reply shows no literal asterisks")
  public TelegramWebChatVerification replyHasNoVisibleAsterisks() {
    page.messages().text(reply()).shouldBe(Condition.visible, getTimeout()).shouldNotHave(Condition.innerText("*"));
    return this;
  }

  @Step("Reply keyboard contains {labels}")
  public TelegramWebChatVerification replyKeyboardContains(String... labels) {
    reply().shouldBe(Condition.exist, getTimeout());
    Arrays.stream(labels).forEach(label ->
        page.replyKeyboard().freshButtons().findBy(Condition.text(label)).shouldBe(Condition.visible, getTimeout()));
    return this;
  }

  @Step("No fresh reply keyboard button \"{label}\" appears within {within}")
  public TelegramWebChatVerification noFreshReplyButtonAppears(String label, Duration within) {
    assertThatThrownBy(() ->
        page.replyKeyboard().freshButtons().findBy(Condition.text(label)).shouldBe(Condition.visible, within))
        .as("a reply keyboard button \"%s\" rendered after the last action", label)
        .isInstanceOf(AssertionError.class);
    return this;
  }

  @Step("Bot reply has inline buttons {labels}")
  public TelegramWebChatVerification replyInlineButtonsContain(String... labels) {
    SelenideElement reply = reply();
    Arrays.stream(labels).forEach(label ->
        page.messages().inlineButtons(reply).findBy(Condition.text(label)).shouldBe(Condition.visible, getTimeout()));
    return this;
  }

  @Step("Bot reply has no inline button \"{label}\"")
  public TelegramWebChatVerification replyHasNoInlineButton(String label) {
    SelenideElement reply = reply();
    reply.shouldBe(Condition.exist, getTimeout());
    page.messages().inlineButtons(reply).findBy(Condition.text(label)).shouldNot(Condition.exist, getTimeout());
    return this;
  }

  @Step("The page counter shows the page after the remembered one")
  public TelegramWebChatVerification pageCounterShowsNextPage() {
    int pages = backToSteps().rememberedPages();
    return pageCounterShows(backToSteps().rememberedPage() % pages + 1, pages);
  }

  @Step("The page counter shows the remembered page")
  public TelegramWebChatVerification pageCounterShowsRememberedPage() {
    return pageCounterShows(backToSteps().rememberedPage(), backToSteps().rememberedPages());
  }

  @Step("The page counter has more than one page")
  public TelegramWebChatVerification rememberedCounterHasSeveralPages() {
    assertThat(backToSteps().rememberedPages()).as("pages of the list").isGreaterThan(1);
    return this;
  }

  @Step("The link of inline button \"{label}\" answers with HTTP 200")
  public TelegramWebChatVerification inlineLinkOpens(String label) {
    String url = page.messages().inlineButtons(reply()).findBy(Condition.text(label))
        .shouldBe(Condition.visible, getTimeout())
        .getAttribute("href");
    assertThat(url).as("link of the button \"%s\"", label).startsWith("https://");
    new LinkService().open(url).statusCode(HttpStatus.SC_OK);
    return this;
  }

  private TelegramWebChatVerification pageCounterShows(int pageNumber, int pages) {
    page.messages().inlineButtons(reply())
        .findBy(Condition.exactText("%d/%d".formatted(pageNumber, pages)))
        .shouldBe(Condition.visible, getTimeout());
    return this;
  }

  @Step("Bot reply shows the user's first name in bold")
  public TelegramWebChatVerification replyShowsUserFirstNameInBold() {
    return replyShowsBold(backToSteps().userFirstName());
  }

  @Step("The remembered message no longer contains \"{text}\"")
  public TelegramWebChatVerification rememberedReplyNoLongerContains(String text) {
    page.messages().text(page.messages().message(backToSteps().rememberedReply()))
        .shouldNotHave(Condition.innerText(text), getTimeout());
    return this;
  }

  // Web K wraps single-line text in display:contents spans that WebDriver getText() skips; innerText keeps it
  private static String innerText(WebElement element) {
    String value = element.getDomProperty("innerText");
    return value == null ? "" : value.strip();
  }

  private SelenideElement reply() {
    return page.messages().incomingAfter(backToSteps().anchor());
  }
}
