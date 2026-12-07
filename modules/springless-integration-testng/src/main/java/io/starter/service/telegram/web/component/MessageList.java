package io.starter.service.telegram.web.component;

import java.time.Duration;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.ElementsCollection;
import com.codeborne.selenide.SelenideElement;
import dev.quokkify.elements.base.Component;
import org.openqa.selenium.support.FindBy;

/**
 * The messages of an open chat. Messages are ordered by their {@code data-mid} attribute (temporary ids of
 * unsent messages are fractional).
 */
public class MessageList extends Component {

  private static final String MID = "data-mid";
  private static final String MESSAGE_TEXT = ".message";
  private static final String BOLD = "strong";
  private static final String INLINE_BUTTONS = ".reply-markup-button";

  @FindBy(css = ".bubble[data-mid]")
  private ElementsCollection bubbles;

  @FindBy(css = ".bubble.is-in[data-mid]")
  private ElementsCollection incoming;

  /** The newest message id currently rendered in the chat, or 0 when the chat is empty. */
  public double newestMid() {
    return bubbles.asFixedIterable().stream()
        .mapToDouble(MessageList::mid)
        .max()
        .orElse(0);
  }

  /** The oldest incoming message newer than {@code mid}. */
  public SelenideElement incomingAfter(double mid) {
    return incoming
        .filter(Condition.match("data-mid > " + mid, element -> parseMid(element.getAttribute(MID)) > mid))
        .first();
  }

  public SelenideElement message(double mid) {
    return getSelf().$(".bubble[data-mid='" + formatMid(mid) + "']");
  }

  public SelenideElement text(SelenideElement bubble) {
    return bubble.$(MESSAGE_TEXT);
  }

  public ElementsCollection boldParts(SelenideElement bubble) {
    return bubble.$$(MESSAGE_TEXT + " " + BOLD);
  }

  public ElementsCollection inlineButtons(SelenideElement bubble) {
    return bubble.$$(INLINE_BUTTONS);
  }

  /** The text of the page counter button ("2/5"), which is the only inline button of that shape. */
  public SelenideElement pageCounter(SelenideElement bubble) {
    return inlineButtons(bubble).findBy(Condition.matchText("^\\s*\\d+/\\d+\\s*$"));
  }

  public void pressInlineButton(SelenideElement bubble, String label, Duration timeout) {
    inlineButtons(bubble).findBy(Condition.text(label)).shouldBe(Condition.visible, timeout).click();
  }

  /** For a label that is also the beginning of another button's label, such as "Hardcore". */
  public void pressInlineButtonExactly(SelenideElement bubble, String label, Duration timeout) {
    inlineButtons(bubble).findBy(Condition.exactText(label)).shouldBe(Condition.visible, timeout).click();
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
