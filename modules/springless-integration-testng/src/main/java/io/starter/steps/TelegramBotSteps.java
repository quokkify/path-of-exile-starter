package io.starter.steps;

import java.time.Duration;

import io.starter.telegram.BotReply;
import io.starter.telegram.TelegramUserClient;

import io.qameta.allure.Step;

public class TelegramBotSteps {

  private final TelegramUserClient client;
  private final String botUsername;
  private final Duration timeout;

  public TelegramBotSteps(TelegramUserClient client, String botUsername, Duration timeout) {
    this.client = client;
    this.botUsername = botUsername;
    this.timeout = timeout;
  }

  @Step("Send \"{text}\" to the bot")
  public BotReply send(String text) {
    return client.sendAndAwaitReply(botUsername, text, timeout);
  }
}
