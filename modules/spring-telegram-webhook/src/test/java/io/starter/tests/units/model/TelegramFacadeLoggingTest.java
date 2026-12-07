package io.starter.tests.units.model;

import java.util.List;

import io.starter.cache.CallbackCache;
import io.starter.cache.MessageCache;
import io.starter.cache.state.CallbackState;
import io.starter.cache.state.MessageState;
import io.starter.handler.UpdateHandler;
import io.starter.model.telegram.TelegramFacade;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regression guard: INFO logs of incoming updates must not carry the user's id, names or message text.
 */
@Epic("Telegram Webhook")
@Feature("Log privacy")
public class TelegramFacadeLoggingTest {

  private static final long USER_ID = 987_654_321L;
  private static final String USERNAME = "private_username";
  private static final String FIRST_NAME = "PrivateFirst";
  private static final String LAST_NAME = "PrivateLast";
  private static final String FREE_TEXT = "my secret free text";

  private final Logger logger = (Logger) LoggerFactory.getLogger(TelegramFacade.class);
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
  private Level previousLevel;

  private final CallbackCache callbackCache = mock(CallbackCache.class);
  private final MessageCache messageCache = mock(MessageCache.class);
  private final TelegramFacade facade = new TelegramFacade(mock(UpdateHandler.class), callbackCache, messageCache);
  private final User user = new User(USER_ID, FIRST_NAME, false);

  @BeforeMethod
  void captureLogs() {
    user.setUserName(USERNAME);
    user.setLastName(LAST_NAME);
    previousLevel = logger.getLevel();
    logger.setLevel(Level.INFO);
    appender.list.clear();
    appender.start();
    logger.addAppender(appender);
  }

  @AfterMethod(alwaysRun = true)
  void releaseLogs() {
    logger.detachAppender(appender);
    logger.setLevel(previousLevel);
  }

  @Test(description = "INFO log of an incoming message names the command, not the user or the text")
  void messageLogHasNoUserData() {
    Message message = mock(Message.class);
    when(message.getFrom()).thenReturn(user);
    when(message.getText()).thenReturn(MessageState.WELCOME.value);
    Update update = new Update();
    update.setMessage(message);

    facade.handleOnUpdate(update);

    assertThat(infoLines()).singleElement().asString().contains(MessageState.WELCOME.name());
    assertNoUserData();
  }

  @Test(description = "INFO log of free text does not carry the text")
  void freeTextIsNotLogged() {
    Message message = mock(Message.class);
    when(message.getFrom()).thenReturn(user);
    when(message.getText()).thenReturn(FREE_TEXT);
    Update update = new Update();
    update.setMessage(message);

    facade.handleOnUpdate(update);

    assertThat(infoLines()).singleElement().asString().contains(MessageState.NO_CMD.name());
    assertNoUserData();
  }

  @Test(description = "INFO log of a button press names the action, not the user")
  void callbackLogHasNoUserData() {
    CallbackQuery callback = mock(CallbackQuery.class);
    when(callback.getFrom()).thenReturn(user);
    when(callback.getData()).thenReturn(CallbackState.SKILLS.value);
    Update update = new Update();
    update.setCallbackQuery(callback);

    facade.handleOnUpdate(update);

    assertThat(infoLines()).singleElement().asString().contains(CallbackState.SKILLS.name());
    assertNoUserData();
  }

  private void assertNoUserData() {
    assertThat(infoLines()).allSatisfy(line -> assertThat(line)
        .doesNotContain(String.valueOf(USER_ID), USERNAME, FIRST_NAME, LAST_NAME, FREE_TEXT));
  }

  private List<String> infoLines() {
    return appender.list.stream()
        .filter(event -> event.getLevel().isGreaterOrEqual(Level.INFO))
        .map(ILoggingEvent::getFormattedMessage)
        .toList();
  }
}
