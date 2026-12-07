package io.starter.service.telegram.web.component;

import com.codeborne.selenide.SelenideElement;
import dev.quokkify.elements.base.Component;
import org.openqa.selenium.Keys;
import org.openqa.selenium.support.FindBy;

/** The message input of an open chat. */
public class Composer extends Component {

  @FindBy(css = ".input-message-input[contenteditable='true']")
  private SelenideElement input;

  public SelenideElement input() {
    return input;
  }

  public void send(String text) {
    input.click();
    input.sendKeys(text);
    input.sendKeys(Keys.ENTER);
  }
}
