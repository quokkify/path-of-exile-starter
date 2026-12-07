package io.starter.tests.units.service;

import io.starter.constants.Constants;
import io.starter.dao.UserDao;
import io.starter.service.DataAccessService;
import io.starter.service.MessageAnswerService;
import io.starter.service.SettingsService;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Epic("Telegram Bot")
@Feature("Start keyboard")
public class MessageAnswerServiceTest {

  @Test
  void skillsButtonFallsBackWhenMessageHasNoSender() {
    UserDao userDao = mock(UserDao.class);
    MessageAnswerService service = new MessageAnswerService(
        mock(SettingsService.class), userDao, mock(DataAccessService.class));
    Message message = mock(Message.class);
    when(message.getFrom()).thenReturn(null);
    when(message.getChatId()).thenReturn(1L);
    when(userDao.readLeague(null)).thenThrow(new NullPointerException("no sender"));

    SendMessage actual = service.onClickStart(message);

    String skillsButton = ((InlineKeyboardMarkup) actual.getReplyMarkup())
        .getKeyboard().get(0).get(0).getText();
    assertThat(skillsButton).isEqualTo(Constants.Start.SKILLS);
  }

  @Test
  void greetingRendersNameInLegacyMarkdownBold() {
    MessageAnswerService service = new MessageAnswerService(
        mock(SettingsService.class), mock(UserDao.class), mock(DataAccessService.class));
    Message message = mock(Message.class);
    User from = mock(User.class);
    when(from.getFirstName()).thenReturn("Exile");
    when(message.getFrom()).thenReturn(from);
    when(message.getChatId()).thenReturn(1L);

    SendMessage actual = service.onFirstStart(message);

    assertThat(actual.getParseMode()).isEqualTo("Markdown");
    assertThat(actual.getText()).contains("Greetings, Exile *Exile*!").doesNotContain("**");
  }
}
