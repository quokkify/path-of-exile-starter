package io.starter.handler;

import java.util.Locale;
import java.util.Map;

import io.starter.cache.state.CallbackState;
import io.starter.cache.state.MessageState;
import io.starter.dao.UserDao;
import io.starter.service.CallbackAnswerService;
import io.starter.service.FeedbackService;
import io.starter.service.MessageAnswerService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.MaybeInaccessibleMessage;
import org.telegram.telegrambots.meta.api.objects.message.Message;

@Component
@Slf4j
public class UpdateHandler {

  private static final Map<String, CallbackState> DEEP_LINK_SECTIONS = Map.of(
      "skills", CallbackState.SKILLS,
      "vendor", CallbackState.VENDOR_RECIPES,
      "divination", CallbackState.DIVINATION_RECIPES);

  private final MessageAnswerService messageAnswerService;
  private final CallbackAnswerService callbackAnswerService;
  private final UserDao userDao;
  private final FeedbackService feedbackService;

  /** Feedback off: for callers that do not configure a feedback chat. */
  public UpdateHandler(MessageAnswerService messageAnswerService,
                       CallbackAnswerService callbackAnswerService,
                       UserDao userDao) {
    this(messageAnswerService, callbackAnswerService, userDao, FeedbackService.disabled());
  }

  @Autowired
  public UpdateHandler(MessageAnswerService messageAnswerService,
                       CallbackAnswerService callbackAnswerService,
                       UserDao userDao,
                       FeedbackService feedbackService) {
    this.userDao = userDao;
    this.messageAnswerService = messageAnswerService;
    this.callbackAnswerService = callbackAnswerService;
    this.feedbackService = feedbackService;
  }

  public BotApiMethod<?> handleOnUpdate(Message message, MessageState state) {
    final User user = message.getFrom();
    userDao.saveWhenNotExist(user);
    userDao.saveLastMessageId(user, message);
    if (feedbackService.enabled() && message.isUserMessage()) {
      if (state == MessageState.FEEDBACK) {
        return feedbackService.prompt(message);
      }
      if (feedbackService.isAwaiting(user.getId())) {
        if (state == MessageState.NO_CMD && !isCommand(message.getText())) {
          return feedbackService.accept(message);
        }
        // a menu button or a command ends the waiting and is handled as usual
        feedbackService.cancel(user.getId());
      }
    }
    return switch (state) {
      case WELCOME -> onStart(message);
      case START -> messageAnswerService.onClickStart(message);
      case SETTINGS -> messageAnswerService.onClickSettings(message);
      case HELP -> messageAnswerService.onHelp(message);
      // only in a private chat: in a group this would answer every message, join and pin
      // FEEDBACK reaches the switch only when the feedback is off or the chat is not private
      case NO_CMD, FEEDBACK -> message.isUserMessage() ? messageAnswerService.onUnknownInput(message) : null;
    };
  }

  /** "/start skills" (a deep link) opens the section at once; any other "/start" greets. */
  private BotApiMethod<?> onStart(Message message) {
    String payload = MessageState.startPayload(message.getText()).toLowerCase(Locale.ROOT);
    CallbackState section = DEEP_LINK_SECTIONS.get(payload);
    return section == null
        ? messageAnswerService.onFirstStart(message)
        : callbackAnswerService.openSection(message, section);
  }

  private static boolean isCommand(String text) {
    return text != null && text.strip().startsWith("/");
  }

  public BotApiMethod<?> handleOnUpdate(CallbackQuery callback, CallbackState state) {
    final User user = callback.getFrom();
    final MaybeInaccessibleMessage message = callback.getMessage();
    userDao.saveWhenNotExist(user);
    userDao.saveLastMessageId(user, message);
    return switch (state) {
      case SETTING_STANDARD,
          SETTING_LEAGUE,
          SETTING_HARDCORE,
          SETTING_LEAGUE_HARDCORE,
          SETTING_CURRENCY_CHAOS,
          SETTING_CURRENCY_DIVINE
          -> callbackAnswerService.onClickSetting(callback);
      case SKILLS, REFRESH_SKILLS, SKILLS_PREVIOUS, SKILLS_NEXT -> callbackAnswerService.onClickSkills(callback);
      case VENDOR_RECIPES, REFRESH_VENDOR_RECIPES, VENDOR_RECIPES_PREVIOUS, VENDOR_RECIPES_NEXT
          -> callbackAnswerService.onClickVendorRecipes(callback);
      case DIVINATION_RECIPES, REFRESH_DIVINATION_RECIPES -> callbackAnswerService.onClickDivinationRecipes(callback);
      case ANIMA_STONE, REFRESH_ANIMA_STONE -> callbackAnswerService.onClickAnimaStone(callback);
      case BACK_TO_SECTIONS -> messageAnswerService.onClickBack(callback);
      default -> null;
    };
  }
}
