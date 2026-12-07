package io.starter.service.telegram.web;

import java.time.Duration;

import io.starter.config.TelegramUiConfig;
import io.starter.model.telegram.TelegramUiSettings;

import com.codeborne.selenide.Selenide;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One-time interactive login to Telegram Web in the test environment; the session stays in the browser profile.
 */
public final class TelegramWebLogin {

  private static final Logger LOG = LoggerFactory.getLogger(TelegramWebLogin.class);
  private static final Duration LOGIN_TIMEOUT = Duration.ofMinutes(5);

  private TelegramWebLogin() {
  }

  public static void main(String[] args) {
    TelegramUiSettings headed = TelegramUiConfig.loginSettings();
    TelegramBrowser.configure(headed);
    WebSessionState state;
    try {
      Selenide.open(headed.webUrl());
      LOG.info("Log in to the Telegram test account in the opened browser (waiting up to {} min)."
          + " The code arrives in the \"Telegram\" chat of your test app.", LOGIN_TIMEOUT.toMinutes());
      state = TelegramBrowser.awaitSession(LOGIN_TIMEOUT);
    } finally {
      Selenide.closeWebDriver();
    }
    if (state != WebSessionState.READY) {
      LOG.error("Not logged in to Telegram Web within {} min ({})", LOGIN_TIMEOUT.toMinutes(), state);
      System.exit(1);
    }
    LOG.info("Logged in to Telegram Web; profile saved in {}", headed.profileDir());
  }
}
