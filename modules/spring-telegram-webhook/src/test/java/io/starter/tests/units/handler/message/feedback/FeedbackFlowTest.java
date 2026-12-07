package io.starter.tests.units.handler.message.feedback;

import io.starter.cache.CallbackCache;
import io.starter.cache.MessageCache;
import io.starter.cache.state.MessageState;
import io.starter.constants.Constants;
import io.starter.dao.UserDao;
import io.starter.handler.UpdateHandler;
import io.starter.model.telegram.TelegramFacade;
import io.starter.service.CallbackAnswerService;
import io.starter.service.DataAccessService;
import io.starter.service.FeedbackService;
import io.starter.service.MessageAnswerService;
import io.starter.service.SettingsService;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Epic("Telegram Webhook")
@Feature("Feedback")
public class FeedbackFlowTest {

  private static final long USER_ID = 501L;
  private static final SendMessage PROMPT = SendMessage.builder().chatId(USER_ID).text("prompt").build();

  private FeedbackService feedback;
  private TelegramFacade bot;
  private Message message;
  private Update update;

  @BeforeMethod
  void setUp() {
    feedback = mock(FeedbackService.class);
    when(feedback.enabled()).thenReturn(true);
    when(feedback.prompt(any())).thenReturn(PROMPT);
    bot = bot(feedback);
    message = mock(Message.class);
    when(message.getFrom()).thenReturn(new User(USER_ID, "First", false));
    when(message.getChatId()).thenReturn(USER_ID);
    when(message.isUserMessage()).thenReturn(true);
    update = mock(Update.class);
    when(update.getMessage()).thenReturn(message);
  }

  @Test(description = "The Feedback button opens the feedback prompt")
  void buttonOpensPrompt() {
    BotApiMethod<?> reply = send(MessageState.FEEDBACK.value);

    assertThat(reply).isSameAs(PROMPT);
  }

  @Test(description = "The next text of a waiting user is taken as feedback")
  void nextTextIsFeedback() {
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    BotApiMethod<?> reply = send("Please add maps");

    verify(feedback).accept(message);
    assertThat(reply).isNull();
  }

  @Test(description = "A message without text of a waiting user goes to the feedback flow")
  void messageWithoutTextGoesToFeedback() {
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    send(null);

    verify(feedback).accept(message);
  }

  /** Review focus: a command typed while waiting must never be delivered as feedback. */
  @Test(description = "An unknown command of a waiting user is not feedback and ends waiting")
  void commandIsNotFeedback() {
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    BotApiMethod<?> reply = send("/unknown");

    verify(feedback, never()).accept(any());
    verify(feedback).cancel(USER_ID);
    assertThat(((SendMessage) reply).getText()).isEqualTo(Constants.General.UNKNOWN_INPUT);
  }

  @Test(description = "/help of a waiting user is not feedback: it ends waiting and shows the help")
  void helpCommandEndsWaiting() {
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    BotApiMethod<?> reply = send("/help");

    verify(feedback, never()).accept(any());
    verify(feedback).cancel(USER_ID);
    assertThat(((SendMessage) reply).getText()).startsWith(Constants.General.HELP);
  }

  @Test(description = "A menu button of a waiting user ends waiting and works as usual")
  void menuButtonEndsWaiting() {
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    BotApiMethod<?> reply = send("/start");

    verify(feedback, never()).accept(any());
    verify(feedback).cancel(USER_ID);
    assertThat(((SendMessage) reply).getText()).contains("Greetings, Exile");
  }

  /** Review focus: nothing of the flow happens outside a private chat, including the owner's group. */
  @Test(description = "In a group the Feedback button and later texts do nothing")
  void groupMessagesNeverEnterTheFlow() {
    when(message.isUserMessage()).thenReturn(false);
    when(feedback.isAwaiting(USER_ID)).thenReturn(true);

    assertThat(send(MessageState.FEEDBACK.value)).isNull();
    assertThat(send("Please add maps")).isNull();

    verify(feedback, never()).prompt(any());
    verify(feedback, never()).accept(any());
  }

  @Test(description = "Without a feedback chat the typed button is unknown input")
  void disabledFeedbackTreatsButtonAsUnknownInput() {
    bot = bot(FeedbackService.disabled());

    BotApiMethod<?> reply = send(MessageState.FEEDBACK.value);

    assertThat(((SendMessage) reply).getText()).isEqualTo(Constants.General.UNKNOWN_INPUT);
  }

  @Test(description = "The menu shows Feedback only when a feedback chat is configured")
  void menuShowsFeedbackOnlyWhenEnabled() {
    String withFeedback = ((SendMessage) send("/start")).getReplyMarkup().toString();
    bot = bot(FeedbackService.disabled());
    String withoutFeedback = ((SendMessage) send("/start")).getReplyMarkup().toString();

    assertThat(withFeedback).contains(MessageState.START.value, MessageState.SETTINGS.value,
        MessageState.FEEDBACK.value);
    assertThat(withoutFeedback).contains(MessageState.START.value, MessageState.SETTINGS.value)
        .doesNotContain(MessageState.FEEDBACK.value);
    assertThat(((ReplyKeyboardMarkup) ((SendMessage) send("/start")).getReplyMarkup()).getKeyboard()).hasSize(1);
  }

  private BotApiMethod<?> send(String text) {
    when(message.getText()).thenReturn(text);
    return bot.handleOnUpdate(update);
  }

  private static TelegramFacade bot(FeedbackService feedback) {
    UserDao userDao = mock(UserDao.class);
    MessageAnswerService answers = new MessageAnswerService(
        mock(SettingsService.class), userDao, mock(DataAccessService.class), feedback);
    UpdateHandler handler = new UpdateHandler(answers, mock(CallbackAnswerService.class), userDao, feedback);
    return new TelegramFacade(handler, new CallbackCache(), new MessageCache());
  }
}
