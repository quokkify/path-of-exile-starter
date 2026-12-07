package io.starter.step;

import java.time.Duration;

import io.starter.config.TelegramE2EConfiguration;
import io.starter.model.telegram.BotReply;
import io.starter.service.telegram.TelegramUserClient;
import io.starter.verification.TelegramBotVerification;

import dev.quokkify.config.ConfigRegistry;
import dev.quokkify.step.AbstractSteps;
import io.qameta.allure.Step;

/**
 * Talks to the bot as the Telegram test-environment user, through a saved TDLight session.
 */
public class TelegramBotSteps extends AbstractSteps<TelegramBotVerification> {

  private final TelegramBotVerification verification = new TelegramBotVerification(this);
  private TelegramUserClient client;
  private String botUsername;
  private Duration timeout;
  private BotReply lastReply;

  @Step("Open the saved Telegram user session")
  public TelegramBotSteps openSession() {
    TelegramE2EConfiguration config = ConfigRegistry.get(TelegramE2EConfiguration.class);
    client = TelegramUserClient.open(config);
    botUsername = config.botUsername();
    timeout = Duration.ofSeconds(config.replyTimeoutSeconds());
    return this;
  }

  @Step("Close the Telegram user session")
  public void closeSession() throws Exception {
    if (client != null) {
      client.close();
      client = null;
    }
  }

  @Step("Send \"{text}\" to the bot")
  public TelegramBotSteps send(String text) {
    lastReply = client.sendAndAwaitReply(botUsername, text, timeout);
    return this;
  }

  /** The bot's reply to the last message sent. */
  public BotReply lastReply() {
    return lastReply;
  }

  public String userFirstName() {
    return client.me().firstName;
  }

  @Override
  public TelegramBotVerification verify() {
    return verification;
  }
}
