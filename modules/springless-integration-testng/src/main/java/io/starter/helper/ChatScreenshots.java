package io.starter.helper;

import java.io.ByteArrayInputStream;

import com.codeborne.selenide.Selenide;
import io.qameta.allure.Allure;
import io.qameta.allure.AttachmentOptions;
import org.openqa.selenium.OutputType;

/** Attaches a screenshot of the current browser page to the Allure report. */
public final class ChatScreenshots {

  private ChatScreenshots() {
  }

  public static void attach(String name) {
    byte[] png = Selenide.screenshot(OutputType.BYTES);
    if (png != null) {
      Allure.attachment(name, "image/png", new ByteArrayInputStream(png), AttachmentOptions.withFileExtension("png"));
    }
  }
}
