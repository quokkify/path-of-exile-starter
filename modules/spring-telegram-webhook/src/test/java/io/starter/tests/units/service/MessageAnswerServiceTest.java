package io.starter.tests.units.service;

import io.starter.constants.Constants;
import io.starter.dao.UserDao;
import io.starter.service.DataAccessService;
import io.starter.service.FeedbackService;
import io.starter.service.MessageAnswerService;
import io.starter.service.SettingsService;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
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
  void greetingShowsNameInBold() {
    SendMessage actual = greetingFor("Exile");

    assertThat(actual.getText()).contains("Greetings, Exile Exile!").doesNotContain("*");
    assertThat(boldPart(actual)).isEqualTo("Exile");
  }

  /** Regression guard for #1173: Markdown characters in a name must not be parsed as markup. */
  @Test
  void greetingKeepsMarkdownCharactersOfNameAsText() {
    String name = "a_b*c`d[e";

    SendMessage actual = greetingFor(name);

    assertThat(actual.getParseMode()).isNull();
    assertThat(actual.getText()).contains("Greetings, Exile " + name + "!");
    assertThat(boldPart(actual)).isEqualTo(name);
  }

  @Test
  void helpMentionsFeedbackOnlyWhenItIsOn() {
    FeedbackService feedback = mock(FeedbackService.class);
    when(feedback.enabled()).thenReturn(true);
    MessageAnswerService service = new MessageAnswerService(
        mock(SettingsService.class), mock(UserDao.class), mock(DataAccessService.class), feedback);
    Message message = mock(Message.class);
    when(message.getChatId()).thenReturn(1L);

    SendMessage actual = service.onHelp(message);

    assertThat(actual.getText()).startsWith(Constants.General.HELP).contains("Feedback");
    assertThat(actual.getReplyMarkup().toString()).contains("Feedback");
  }

  private static SendMessage greetingFor(String firstName) {
    MessageAnswerService service = new MessageAnswerService(
        mock(SettingsService.class), mock(UserDao.class), mock(DataAccessService.class));
    Message message = mock(Message.class);
    User from = mock(User.class);
    when(from.getFirstName()).thenReturn(firstName);
    when(message.getFrom()).thenReturn(from);
    when(message.getChatId()).thenReturn(1L);
    return service.onFirstStart(message);
  }

  private static String boldPart(SendMessage message) {
    assertThat(message.getEntities()).singleElement()
        .satisfies(entity -> assertThat(entity.getType()).isEqualTo("bold"));
    MessageEntity bold = message.getEntities().getFirst();
    return message.getText().substring(bold.getOffset(), bold.getOffset() + bold.getLength());
  }
}
