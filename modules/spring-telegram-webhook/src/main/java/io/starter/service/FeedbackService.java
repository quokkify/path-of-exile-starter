package io.starter.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import io.starter.config.FeedbackSettings;
import io.starter.constants.Constants;
import io.starter.generator.messages.SendMessageGenerator;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;

/**
 * Collects one feedback message from a user and delivers it to the owner's chat.
 * Waiting state and the per-user limit live in memory; a restart forgets them.
 */
@Service
@Slf4j
public class FeedbackService {

  private static final Duration MIN_INTERVAL = Duration.ofSeconds(60);

  private final FeedbackSettings settings;
  private final TelegramSender sender;
  private final Clock clock;
  private final Set<Long> awaiting = ConcurrentHashMap.newKeySet();
  private final ConcurrentMap<Long, Instant> lastAccepted = new ConcurrentHashMap<>();

  @Autowired
  public FeedbackService(FeedbackSettings settings, TelegramSender sender) {
    this(settings, sender, Clock.systemUTC());
  }

  public FeedbackService(FeedbackSettings settings, TelegramSender sender, Clock clock) {
    this.settings = settings;
    this.sender = sender;
    this.clock = clock;
  }

  /** A service that is off: used where no feedback chat is configured. */
  public static FeedbackService disabled() {
    return new FeedbackService(FeedbackSettings.disabled(), null, Clock.systemUTC());
  }

  public boolean enabled() {
    return settings.enabled();
  }

  public boolean isAwaiting(long userId) {
    return awaiting.contains(userId);
  }

  public void cancel(long userId) {
    awaiting.remove(userId);
  }

  /** Invites the user to write, or refuses when the previous feedback was less than a minute ago. */
  public SendMessage prompt(Message message) {
    long userId = message.getFrom().getId();
    if (isTooFrequent(userId)) {
      awaiting.remove(userId);
      return SendMessageGenerator.generate(Constants.Feedback.TOO_FREQUENT, message.getChatId());
    }
    awaiting.add(userId);
    return SendMessageGenerator.generate(Constants.Feedback.PROMPT, message.getChatId());
  }

  /**
   * Takes the message of a waiting user as feedback. Returns a reply when the message cannot be taken, or
   * {@code null} when delivery has started (the user then gets a separate message with the outcome) or when the
   * user is no longer waiting because another message was taken first.
   */
  public SendMessage accept(Message message) {
    long chatId = message.getChatId();
    if (!message.hasText() || StringUtils.isBlank(message.getText())) {
      return SendMessageGenerator.generate(Constants.Feedback.TEXT_ONLY, chatId);
    }
    String text = message.getText();
    User from = message.getFrom();
    long userId = from.getId();
    if (text.length() > Constants.Feedback.MAX_LENGTH) {
      // waiting ends: a client splits a long paste into several messages and the tail must not be taken
      awaiting.remove(userId);
      return SendMessageGenerator.generate(Constants.Feedback.TOO_LONG, chatId);
    }
    String forwarded = format(from, text);
    // one message per invitation, also when two messages of the user are handled at the same time
    if (!awaiting.remove(userId)) {
      return null;
    }
    Instant acceptedAt = clock.instant();
    lastAccepted.put(userId, acceptedAt);
    sender.sendText(settings.chatId().getAsLong(), forwarded)
        .flatMap(delivered -> {
          if (delivered) {
            log.info("Feedback delivered to the owner's chat");
            return sender.sendText(chatId, Constants.Feedback.THANKS);
          }
          // a failed delivery does not count towards the limit
          lastAccepted.remove(userId, acceptedAt);
          log.warn("Feedback was not delivered to the owner's chat");
          return sender.sendText(chatId, Constants.Feedback.NOT_DELIVERED);
        })
        .subscribe(sent -> { }, error -> log.warn("Feedback delivery failed: {}", error.getClass().getSimpleName()));
    return null;
  }

  /** The message the owner receives; plain text, the feedback itself is not changed. */
  public static String format(User from, String text) {
    StringBuilder sender = new StringBuilder(from.getFirstName());
    if (StringUtils.isNotBlank(from.getLastName())) {
      sender.append(' ').append(from.getLastName());
    }
    sender.append(" (");
    if (StringUtils.isNotBlank(from.getUserName())) {
      sender.append('@').append(from.getUserName()).append(", ");
    }
    sender.append("id ").append(from.getId()).append(')');
    return "📝 Feedback\nFrom: " + sender + "\n\n" + text;
  }

  private boolean isTooFrequent(long userId) {
    Instant last = lastAccepted.get(userId);
    if (last == null) {
      return false;
    }
    if (Duration.between(last, clock.instant()).compareTo(MIN_INTERVAL) < 0) {
      return true;
    }
    lastAccepted.remove(userId, last);
    return false;
  }
}
