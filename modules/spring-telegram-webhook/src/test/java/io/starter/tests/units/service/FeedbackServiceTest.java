package io.starter.tests.units.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import io.starter.config.FeedbackSettings;
import io.starter.constants.Constants;
import io.starter.service.FeedbackService;
import io.starter.service.TelegramSender;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.mockito.InOrder;
import org.slf4j.LoggerFactory;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Epic("Telegram Webhook")
@Feature("Feedback")
public class FeedbackServiceTest {

  private static final long OWNER_CHAT = -1001234567890L;
  private static final long USER_ID = 501L;
  private static final long USER_CHAT = 501L;
  private static final String TEXT = "Great bot, but _please_ add *maps*";

  private final Logger logger = (Logger) LoggerFactory.getLogger(FeedbackService.class);
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

  private TelegramSender sender;
  private MutableClock clock;
  private FeedbackService service;

  @BeforeMethod
  void setUp() {
    sender = mock(TelegramSender.class);
    when(sender.sendText(anyLong(), anyString())).thenReturn(Mono.just(true));
    clock = new MutableClock(Instant.parse("2026-12-07T10:00:00Z"));
    service = new FeedbackService(FeedbackSettings.parse(String.valueOf(OWNER_CHAT)), sender, clock);
    logger.setLevel(Level.INFO);
    appender.list.clear();
    appender.start();
    logger.addAppender(appender);
  }

  @AfterMethod(alwaysRun = true)
  void releaseLogs() {
    logger.detachAppender(appender);
  }

  @Test(description = "The button invites the user to write and starts waiting")
  void promptStartsWaiting() {
    SendMessage reply = service.prompt(message(USER_ID, "🎭 Feedback"));

    assertThat(reply.getText()).isEqualTo(Constants.Feedback.PROMPT);
    assertThat(reply.getChatId()).isEqualTo(String.valueOf(USER_CHAT));
    assertThat(service.isAwaiting(USER_ID)).isTrue();
  }

  @Test(description = "The text goes to the owner's chat by the template, then the user is thanked")
  void acceptedFeedbackIsDeliveredThenThanked() {
    service.prompt(message(USER_ID, "🎭 Feedback"));
    Message feedback = message(USER_ID, TEXT);

    SendMessage reply = service.accept(feedback);

    assertThat(reply).isNull();
    assertThat(service.isAwaiting(USER_ID)).isFalse();
    InOrder order = inOrder(sender);
    order.verify(sender).sendText(OWNER_CHAT, FeedbackService.format(feedback.getFrom(), TEXT));
    order.verify(sender).sendText(USER_CHAT, Constants.Feedback.THANKS);
  }

  @Test(description = "A failed delivery tells the user and does not start the one-minute limit")
  void failedDeliveryTellsUserAndAllowsRetry() {
    when(sender.sendText(OWNER_CHAT, FeedbackService.format(user(USER_ID), TEXT))).thenReturn(Mono.just(false));
    service.prompt(message(USER_ID, "🎭 Feedback"));

    service.accept(message(USER_ID, TEXT));

    verify(sender).sendText(USER_CHAT, Constants.Feedback.NOT_DELIVERED);
    verify(sender, never()).sendText(USER_CHAT, Constants.Feedback.THANKS);
    assertThat(service.prompt(message(USER_ID, "🎭 Feedback")).getText()).isEqualTo(Constants.Feedback.PROMPT);
  }

  @Test(description = "A second feedback within a minute is refused, after a minute it is allowed")
  void oneFeedbackPerMinute() {
    service.prompt(message(USER_ID, "🎭 Feedback"));
    service.accept(message(USER_ID, TEXT));

    clock.advance(Duration.ofSeconds(59));
    SendMessage tooSoon = service.prompt(message(USER_ID, "🎭 Feedback"));
    assertThat(tooSoon.getText()).isEqualTo(Constants.Feedback.TOO_FREQUENT);
    assertThat(service.isAwaiting(USER_ID)).isFalse();

    clock.advance(Duration.ofSeconds(1));
    assertThat(service.prompt(message(USER_ID, "🎭 Feedback")).getText()).isEqualTo(Constants.Feedback.PROMPT);
  }

  @Test(description = "A message without text asks for text and keeps waiting")
  void messageWithoutTextKeepsWaiting() {
    service.prompt(message(USER_ID, "🎭 Feedback"));

    SendMessage reply = service.accept(message(USER_ID, null));

    assertThat(reply.getText()).isEqualTo(Constants.Feedback.TEXT_ONLY);
    assertThat(service.isAwaiting(USER_ID)).isTrue();
    verify(sender, never()).sendText(anyLong(), anyString());
  }

  @Test(description = "Text over 3500 characters is refused and ends waiting, so a split tail is not sent")
  void tooLongTextEndsWaiting() {
    service.prompt(message(USER_ID, "🎭 Feedback"));

    SendMessage tooLong = service.accept(message(USER_ID, "x".repeat(3501)));

    assertThat(tooLong.getText()).isEqualTo(Constants.Feedback.TOO_LONG).contains("Nothing was sent");
    assertThat(service.isAwaiting(USER_ID)).isFalse();
    verify(sender, never()).sendText(anyLong(), anyString());
  }

  @Test(description = "Exactly 3500 characters are accepted")
  void longestAllowedTextIsAccepted() {
    service.prompt(message(USER_ID, "🎭 Feedback"));

    assertThat(service.accept(message(USER_ID, "x".repeat(3500)))).isNull();
    verify(sender).sendText(OWNER_CHAT, FeedbackService.format(user(USER_ID), "x".repeat(3500)));
  }

  /** Review finding: two messages handled at once must not both be delivered. */
  @Test(description = "Only the first of two texts sent in a row is delivered")
  void secondTextInARowIsNotDelivered() {
    service.prompt(message(USER_ID, "🎭 Feedback"));

    service.accept(message(USER_ID, "first"));
    SendMessage second = service.accept(message(USER_ID, "second"));

    assertThat(second).isNull();
    verify(sender).sendText(OWNER_CHAT, FeedbackService.format(user(USER_ID), "first"));
    verify(sender, never()).sendText(OWNER_CHAT, FeedbackService.format(user(USER_ID), "second"));
  }

  @Test(description = "The template names the sender and keeps the text unchanged")
  void templateWithFullSender() {
    User from = user(USER_ID);
    from.setLastName("Last");
    from.setUserName("some_user");

    assertThat(FeedbackService.format(from, TEXT)).isEqualTo(
        "📝 Feedback\nFrom: First Last (@some_user, id 501)\n\n" + TEXT);
  }

  @Test(description = "The template leaves out a missing last name and username")
  void templateWithMinimalSender() {
    assertThat(FeedbackService.format(user(USER_ID), TEXT)).isEqualTo(
        "📝 Feedback\nFrom: First (id 501)\n\n" + TEXT);
  }

  @Test(description = "Two users wait independently")
  void usersWaitIndependently() {
    service.prompt(message(USER_ID, "🎭 Feedback"));
    service.prompt(message(777L, "🎭 Feedback"));

    service.accept(message(USER_ID, TEXT));

    assertThat(service.isAwaiting(USER_ID)).isFalse();
    assertThat(service.isAwaiting(777L)).isTrue();
  }

  @Test(description = "Cancel stops waiting")
  void cancelStopsWaiting() {
    service.prompt(message(USER_ID, "🎭 Feedback"));

    service.cancel(USER_ID);

    assertThat(service.isAwaiting(USER_ID)).isFalse();
  }

  @Test(description = "A disabled service is off")
  void disabledServiceIsOff() {
    assertThat(FeedbackService.disabled().enabled()).isFalse();
    assertThat(service.enabled()).isTrue();
  }

  @Test(description = "Logs carry neither the feedback text nor the sender's names")
  void logsHaveNoFeedbackTextOrNames() {
    User from = user(USER_ID);
    from.setLastName("PrivateLast");
    from.setUserName("private_username");
    Message feedback = message(USER_ID, TEXT);
    when(feedback.getFrom()).thenReturn(from);
    service.prompt(feedback);

    service.accept(feedback);
    when(sender.sendText(anyLong(), anyString())).thenReturn(Mono.just(false));
    clock.advance(Duration.ofMinutes(2));
    service.prompt(feedback);
    service.accept(feedback);

    List<String> lines = appender.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    assertThat(lines).isNotEmpty().allSatisfy(line -> assertThat(line)
        .doesNotContain(TEXT, "First", "PrivateLast", "private_username"));
  }

  private static User user(long id) {
    return new User(id, "First", false);
  }

  private static Message message(long userId, String text) {
    Message message = mock(Message.class);
    when(message.getFrom()).thenReturn(user(userId));
    when(message.getChatId()).thenReturn(userId);
    when(message.getText()).thenReturn(text);
    when(message.hasText()).thenReturn(text != null && !text.isEmpty());
    return message;
  }

  private static final class MutableClock extends Clock {

    private Instant now;

    private MutableClock(Instant start) {
      this.now = start;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public java.time.ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }
  }
}
