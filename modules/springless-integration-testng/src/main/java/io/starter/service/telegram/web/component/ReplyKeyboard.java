package io.starter.service.telegram.web.component;

import java.time.Duration;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.ElementsCollection;
import com.codeborne.selenide.Selenide;
import dev.quokkify.elements.base.Component;
import org.openqa.selenium.support.FindBy;

/**
 * The bot's reply keyboard under the composer. It stays on screen until a later reply replaces it, so buttons
 * can be marked stale before an action; a fresh button is one rendered after that.
 */
public class ReplyKeyboard extends Component {

  private static final String STALE = "data-ui-check-stale";

  @FindBy(css = "button")
  private ElementsCollection buttons;

  @FindBy(css = "button:not([" + STALE + "])")
  private ElementsCollection freshButtons;

  public ElementsCollection freshButtons() {
    return freshButtons;
  }

  public void press(String label, Duration timeout) {
    buttons.findBy(Condition.text(label)).shouldBe(Condition.visible, timeout).click();
  }

  /** Does nothing when the chat shows no reply keyboard yet. */
  public void markStale() {
    if (!getSelf().exists()) {
      return;
    }
    Selenide.executeJavaScript(
        "var stale = arguments[1];"
            + " arguments[0].querySelectorAll('button').forEach(function (b) { b.setAttribute(stale, ''); });",
        getSelf().toWebElement(), STALE);
  }
}
