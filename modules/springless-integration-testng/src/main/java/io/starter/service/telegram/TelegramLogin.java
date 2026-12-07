package io.starter.service.telegram;

import java.util.concurrent.TimeUnit;

import io.starter.config.TelegramE2EConfiguration;

import dev.quokkify.config.ConfigRegistry;
import it.tdlight.Init;
import it.tdlight.client.AuthenticationSupplier;
import it.tdlight.client.SimpleTelegramClient;
import it.tdlight.client.SimpleTelegramClientFactory;
import it.tdlight.jni.TdApi;

/**
 * One-time interactive login of the Telegram test-environment user. The login code arrives, without a
 * notification, in the "Telegram" service chat of a client already logged in to the test environment.
 */
public final class TelegramLogin {

  private static final long LOGIN_TIMEOUT_MINUTES = 5;

  private TelegramLogin() {
  }

  static void main(String[] args) throws Exception {
    TelegramE2EConfiguration config = ConfigRegistry.get(TelegramE2EConfiguration.class);
    Init.init();
    try (SimpleTelegramClientFactory factory = new SimpleTelegramClientFactory();
        SimpleTelegramClient client = factory.builder(TelegramSettings.create(config))
            .build(AuthenticationSupplier.consoleLogin())) {
      TdApi.User me = client.getMeAsync().get(LOGIN_TIMEOUT_MINUTES, TimeUnit.MINUTES);
      System.out.printf("Logged in as %s (id %d); session saved in %s%n", me.firstName, me.id,
          config.sessionDir());
    }
  }
}
