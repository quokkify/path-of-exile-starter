package io.starter.test.framework;

import java.nio.file.Path;

import io.starter.service.telegram.web.TelegramBrowser;

import org.openqa.selenium.chrome.ChromeOptions;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TelegramBrowserTest {

  @Test
  void profileDirIsAbsolute() {
    Path profile = Path.of(System.getProperty("java.io.tmpdir"), "module", ".telegram-web-profile").toAbsolutePath();

    ChromeOptions options = TelegramBrowser.chromeOptions(profile);

    assertThat(options.asMap().toString()).contains("--user-data-dir=" + profile);
  }
}
