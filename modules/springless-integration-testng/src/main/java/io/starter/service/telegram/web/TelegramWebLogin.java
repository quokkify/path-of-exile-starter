package io.starter.service.telegram.web;

import java.nio.file.Path;
import java.time.Duration;

import io.starter.config.TelegramUiConfiguration;

import com.codeborne.selenide.Selenide;
import dev.quokkify.config.ConfigRegistry;

/**
 * One-time interactive login to Telegram Web in the test environment; the session stays in the browser profile.
 */
public final class TelegramWebLogin {

  private static final Duration LOGIN_TIMEOUT = Duration.ofMinutes(5);

  private TelegramWebLogin() {
  }

  public static void main(String[] args) {
    TelegramUiSettings headed = TelegramUiSettings.forLogin(ConfigRegistry.get(TelegramUiConfiguration.class),
        Path.of("").toAbsolutePath());
    TelegramBrowser.configure(headed);
    WebSessionState state;
    try {
      Selenide.open(headed.webUrl());
      System.out.println("Log in to the Telegram test account in the opened browser (waiting up to "
          + LOGIN_TIMEOUT.toMinutes() + " min). The code arrives in the \"Telegram\" chat of your test app.");
      state = TelegramBrowser.awaitSession(LOGIN_TIMEOUT);
    } finally {
      Selenide.closeWebDriver();
    }
    if (state != WebSessionState.READY) {
      System.err.println("Not logged in to Telegram Web within " + LOGIN_TIMEOUT.toMinutes() + " min (" + state + ")");
      System.exit(1);
    }
    System.out.println("Logged in to Telegram Web; profile saved in " + headed.profileDir());
  }
}
