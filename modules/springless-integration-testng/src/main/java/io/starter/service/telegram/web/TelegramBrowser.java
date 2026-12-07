package io.starter.service.telegram.web;

import java.nio.file.Path;
import java.time.Duration;

import io.starter.model.telegram.TelegramUiSettings;

import com.codeborne.selenide.Condition;
import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.Selenide;
import dev.quokkify.service.Browser;
import org.openqa.selenium.chrome.ChromeOptions;

import static com.codeborne.selenide.Selenide.$;

/**
 * Chrome on a persistent profile that holds the Telegram Web session made by {@code telegramWebLogin}.
 */
public final class TelegramBrowser {

  public static final Duration SESSION_TIMEOUT = Duration.ofSeconds(30);

  static final String CHAT_LIST = "#chatlist-container, .chatlist, #page-chats";
  static final String LOGIN_SCREEN = "#auth-flow-root canvas, #auth-flow-root input";

  private static final Duration POLL = Duration.ofMillis(500);

  private TelegramBrowser() {
  }

  public static void configure(TelegramUiSettings settings) {
    Browser.setDefaultConfigurations();
    Configuration.headless = settings.headless();
    Configuration.screenshots = false;
    Configuration.holdBrowserOpen = false;
    Configuration.browserCapabilities = chromeOptions(settings.profileDir());
  }

  public static ChromeOptions chromeOptions(Path profileDir) {
    return new ChromeOptions().addArguments("--user-data-dir=" + profileDir.toAbsolutePath());
  }

  public static WebSessionState awaitSession(Duration timeout) {
    long deadline = System.nanoTime() + timeout.toNanos();
    WebSessionState state = currentState();
    while (state != WebSessionState.READY && System.nanoTime() < deadline) {
      Selenide.sleep(POLL.toMillis());
      state = currentState();
    }
    return state;
  }

  public static void openAndRequireSession(TelegramUiSettings settings) {
    Selenide.open(settings.webUrl());
    WebSessionState state = awaitSession(SESSION_TIMEOUT);
    if (state == WebSessionState.LOGGED_OUT) {
      throw new IllegalStateException("No Telegram Web session in " + settings.profileDir()
          + "; run ./gradlew :modules:springless-integration-testng:telegramWebLogin");
    }
    if (state == WebSessionState.NOT_LOADED) {
      throw new IllegalStateException("Telegram Web did not load within " + SESSION_TIMEOUT.toSeconds() + "s");
    }
  }

  private static WebSessionState currentState() {
    return WebSessionState.of($(CHAT_LIST).is(Condition.visible), $(LOGIN_SCREEN).is(Condition.visible));
  }
}
