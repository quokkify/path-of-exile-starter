package io.starter.test.framework;

import java.nio.file.Path;

import io.starter.service.telegram.web.TelegramBrowser;

import org.openqa.selenium.chrome.ChromeOptions;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class TelegramBrowserTest {

  @Test
  void profileDirIsAbsolute() {
    Path profile = Path.of("module", ".telegram-web-profile").toAbsolutePath();

    ChromeOptions options = TelegramBrowser.chromeOptions(profile);

    assertThat(options.asMap().toString()).contains("--user-data-dir=" + profile);
  }
}
