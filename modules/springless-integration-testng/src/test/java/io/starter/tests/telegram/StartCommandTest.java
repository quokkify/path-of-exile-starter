package io.starter.tests.telegram;

import java.time.Duration;

import io.starter.config.TelegramE2EConfiguration;
import io.starter.steps.TelegramBotSteps;
import io.starter.telegram.BotReply;
import io.starter.telegram.TelegramUserClient;

import dev.quokkify.config.ConfigRegistry;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

@Epic("Telegram")
@Feature("/start")
public class StartCommandTest {

  private static final String GROUP = "telegram-e2e";

  private TelegramUserClient client;
  private TelegramBotSteps steps;

  @BeforeClass(groups = GROUP)
  void openClient() {
    TelegramE2EConfiguration config = ConfigRegistry.get(TelegramE2EConfiguration.class);
    client = TelegramUserClient.open(config);
    steps = new TelegramBotSteps(client, config.botUsername(),
        Duration.ofSeconds(config.replyTimeoutSeconds()));
  }

  @AfterClass(groups = GROUP, alwaysRun = true)
  void closeClient() throws Exception {
    if (client != null) {
      client.close();
    }
  }

  @Test(groups = GROUP, description = "/start greets the user and shows the main menu")
  void startGreetsUserWithMainMenu() {
    BotReply reply = steps.send("/start");

    assertThat(reply.text()).contains("Greetings, Exile").contains(client.me().firstName);
    assertThat(reply.keyboard()).isEqualTo(BotReply.Keyboard.REPLY);
    assertThat(reply.buttons())
        .anySatisfy(button -> assertThat(button).contains("Start"))
        .anySatisfy(button -> assertThat(button).contains("Settings"))
        .anySatisfy(button -> assertThat(button).contains("Feedback"));
  }
}
