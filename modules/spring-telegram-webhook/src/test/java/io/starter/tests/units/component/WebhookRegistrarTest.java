package io.starter.tests.units.component;

import io.starter.component.WebhookRegistrar;
import io.starter.constants.Constants;
import io.starter.model.telegram.MenuCommand;
import io.starter.service.TelegramSender;
import io.starter.service.WebhookRegistrationException;
import io.starter.service.WebhookService;

import org.mockito.InOrder;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class WebhookRegistrarTest {

  private WebhookService webhookService;
  private TelegramSender telegramSender;
  private WebhookRegistrar registrar;

  @BeforeMethod
  void setUp() {
    webhookService = mock(WebhookService.class);
    telegramSender = mock(TelegramSender.class);
    registrar = new WebhookRegistrar(webhookService, telegramSender);
  }

  @Test(description = "After the webhook the command menu is registered: /start, /settings, /help")
  void registersCommandMenuAfterWebhook() {
    when(telegramSender.setCommands(Constants.Commands.MENU)).thenReturn(Mono.just(true));

    registrar.run(null);

    InOrder order = inOrder(webhookService, telegramSender);
    order.verify(webhookService).register();
    order.verify(telegramSender).setCommands(Constants.Commands.MENU);
    assertThat(Constants.Commands.MENU).extracting(MenuCommand::command)
        .containsExactly("start", "settings", "help");
    assertThat(Constants.Commands.MENU).allSatisfy(command ->
        assertThat(command.description()).isNotBlank().hasSizeLessThanOrEqualTo(256));
  }

  @Test(description = "A rejected command menu does not stop the start-up")
  void rejectedCommandMenuDoesNotStopStartUp() {
    when(telegramSender.setCommands(Constants.Commands.MENU)).thenReturn(Mono.just(false));

    assertThatCode(() -> registrar.run(null)).doesNotThrowAnyException();
  }

  @Test(description = "Without a webhook the command menu is not touched")
  void failedWebhookStopsBeforeCommandMenu() {
    doThrow(new WebhookRegistrationException("rejected")).when(webhookService).register();

    assertThatThrownBy(() -> registrar.run(null)).isInstanceOf(WebhookRegistrationException.class);
    verify(telegramSender, never()).setCommands(Constants.Commands.MENU);
  }
}
