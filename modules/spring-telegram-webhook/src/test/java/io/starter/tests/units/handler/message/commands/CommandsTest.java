package io.starter.tests.units.handler.message.commands;

import java.util.Optional;

import io.starter.constants.Constants;
import io.starter.constants.CurrencyDisplay;
import io.starter.constants.League;
import io.starter.entity.LeagueEntity;
import io.starter.handler.UpdateHandler;
import io.starter.model.telegram.TelegramFacade;
import io.starter.tests.units.handler.message.BaseMessageTest;

import org.apache.commons.lang3.StringUtils;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.testng.annotations.Test;

import static io.starter.cache.state.MessageState.SETTINGS;
import static io.starter.cache.state.MessageState.START;
import static io.starter.cache.state.MessageState.WELCOME;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

public class CommandsTest extends BaseMessageTest {

  @Test(description = "Bot should welcome user when he writes command '/start'")
  void testWhenBotGotCommandStart() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));
    String firstName = faker.name().firstName();

    when(message.getText()).thenReturn(WELCOME.value);
    when(user.getFirstName()).thenReturn(firstName);
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    SendMessage expected = messageAnswerService.onFirstStart(message);
    SendMessage actual = (SendMessage) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(SendMessage.PATH);
    assertThat(actual.getText()).contains(firstName);
    assertThat(actual).isEqualTo(expected);
  }

  @Test(description = "Bot should send message about selecting next command")
  void testWhenBotGotCommandExpandOptions() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));
    LeagueEntity leagueEntity = new LeagueEntity();
    leagueEntity.setId(League.STANDARD.id);

    when(message.getText()).thenReturn(START.value);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(dataAccessService.findDivineOrbChaosRate(leagueEntity)).thenReturn(Optional.of(188.0));
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    SendMessage expected = messageAnswerService.onClickStart(message);
    SendMessage actual = (SendMessage) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(SendMessage.PATH);
    assertThat(actual.getText()).isEqualTo(Constants.General.QUESTION);
    assertThat(actual.getReplyMarkup().toString()).contains("1 div = 188 c");
    assertThat(actual.getReplyMarkup().toString()).contains(Constants.Start.DIVINATION_RECIPES);
    assertThat(actual).isEqualTo(expected);
  }

  @Test(description = "Bot should send message with Settings")
  void testWhenBotGotCommandSettings() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(this.message.getText()).thenReturn(SETTINGS.value);
    LeagueEntity leagueEntity = new LeagueEntity();
    leagueEntity.setId(League.STANDARD.id);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(userDao.readCurrency(user)).thenReturn(CurrencyDisplay.CHAOS);
    String msg = Constants.Settings.ANSWER_FORMAT;
    String empty = StringUtils.EMPTY;
    when(settingsService.generateInlineMessage(user))
        .thenReturn(msg.formatted("⭐", "League", empty, empty, "League Hardcore", empty, "⭐", empty));
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    SendMessage expected = messageAnswerService.onClickSettings(this.message);
    SendMessage actual = (SendMessage) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(SendMessage.PATH);
    assertThat(actual.getText()).contains("Current selection");
    assertThat(actual.getText()).doesNotContain("empty", "null");
    assertThat(actual).isEqualTo(expected);
  }

  @Test(description = "Bot should answer unknown text with a hint and the menu keyboard")
  void testWhenBotGotUnknownCommand() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(message.getText()).thenReturn("/unknown");
    when(message.isUserMessage()).thenReturn(true);
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    assertThat(botApiMethod).isInstanceOf(SendMessage.class);
    SendMessage actual = (SendMessage) botApiMethod;
    assertThat(actual.getText()).isEqualTo(Constants.General.UNKNOWN_INPUT);
    assertThat(actual.getReplyMarkup().toString()).contains(START.value, SETTINGS.value);
  }

  @Test(description = "Bot should explain itself on '/help' and show the menu keyboard")
  void testWhenBotGotCommandHelp() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(message.getText()).thenReturn("/help");
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    SendMessage actual = (SendMessage) botApiMethod;
    assertThat(actual.getText()).isEqualTo(Constants.General.HELP)
        .contains("Start", "Settings", "/help").doesNotContain("Feedback");
    assertThat(actual.getReplyMarkup().toString()).contains(START.value, SETTINGS.value);
  }

  @Test(description = "Bot should open Settings on the command '/settings'")
  void testWhenBotGotSlashSettings() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(message.getText()).thenReturn("/settings");
    when(settingsService.generateInlineMessage(user)).thenReturn("settings text");
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    assertThat(((SendMessage) botApiMethod).getText()).isEqualTo("settings text");
  }

  @Test(description = "Bot should answer a message without text with the same hint")
  void testWhenBotGotMessageWithoutText() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(message.getText()).thenReturn(null);
    when(message.isUserMessage()).thenReturn(true);
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    assertThat(((SendMessage) botApiMethod).getText()).isEqualTo(Constants.General.UNKNOWN_INPUT);
  }

  @Test(description = "Bot should stay silent on unknown messages outside a private chat")
  void testWhenBotGotUnknownMessageInGroup() {
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));

    when(message.getText()).thenReturn("hello everyone");
    when(message.isUserMessage()).thenReturn(false);
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    assertThat(botApiMethod).isNull();
  }
}
