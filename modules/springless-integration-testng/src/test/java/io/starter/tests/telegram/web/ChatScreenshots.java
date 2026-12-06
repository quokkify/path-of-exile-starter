package io.starter.tests.telegram.web;

import java.io.ByteArrayInputStream;

import com.codeborne.selenide.Selenide;
import io.qameta.allure.Allure;
import io.qameta.allure.AttachmentOptions;
import org.openqa.selenium.OutputType;

final class ChatScreenshots {

  private ChatScreenshots() {
  }

  static void attach(String name) {
    byte[] png = Selenide.screenshot(OutputType.BYTES);
    if (png != null) {
      Allure.attachment(name, "image/png", new ByteArrayInputStream(png), AttachmentOptions.withFileExtension("png"));
    }
  }
}
