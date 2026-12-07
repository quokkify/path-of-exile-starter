package io.starter.service;

import java.util.List;

import io.starter.cache.state.CallbackState;
import io.starter.cache.state.MessageState;
import io.starter.constants.Constants;
import io.starter.constants.Emoji;
import io.starter.dao.UserDao;
import io.starter.entity.LeagueEntity;
import io.starter.generator.messages.EditMessageGenerator;
import io.starter.generator.messages.SendMessageGenerator;
import io.starter.generator.replykeyboard.InlineKeyboardGenerator;
import io.starter.generator.replykeyboard.ReplyKeyboardGenerator;
import io.starter.generator.replykeyboard.buttons.InlineKeyboardButtonGenerator;
import io.starter.generator.replykeyboard.rows.InlineKeyboardRowGenerator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;

@Slf4j
@Service
public class MessageAnswerService {

  private final SettingsService settingsService;
  private final UserDao userDao;
  private final DataAccessService dataAccessService;
  private final FeedbackService feedbackService;

  /** Feedback off: for callers that do not configure a feedback chat. */
  public MessageAnswerService(SettingsService settingsService, UserDao userDao, DataAccessService dataAccessService) {
    this(settingsService, userDao, dataAccessService, FeedbackService.disabled());
  }

  @Autowired
  public MessageAnswerService(SettingsService settingsService,
                              UserDao userDao,
                              DataAccessService dataAccessService,
                              FeedbackService feedbackService) {
    this.settingsService = settingsService;
    this.userDao = userDao;
    this.dataAccessService = dataAccessService;
    this.feedbackService = feedbackService;
  }

  public SendMessage onUnknownInput(Message message) {
    return SendMessageGenerator.generate(Constants.General.UNKNOWN_INPUT, message.getChatId(), menuKeyboard());
  }

  public SendMessage onHelp(Message message) {
    String text = feedbackService.enabled()
        ? Constants.General.HELP + Constants.General.HELP_FEEDBACK
        : Constants.General.HELP;
    return SendMessageGenerator.generate(text, message.getChatId(), menuKeyboard());
  }

  /** The Feedback button is shown only when a feedback chat is configured. */
  private ReplyKeyboardMarkup menuKeyboard() {
    List<String> line1 = List.of(MessageState.START.value, MessageState.SETTINGS.value);
    List<String> line2 = feedbackService.enabled() ? List.of(MessageState.FEEDBACK.value) : List.of();
    return ReplyKeyboardGenerator.replyMenu(line1, line2);
  }

  public SendMessage onFirstStart(Message message) {
    String firstName = message.getFrom().getFirstName();
    String beforeName = Constants.General.WELCOME_BEFORE_NAME.formatted(Emoji.WAVING_HAND);
    String text = beforeName + firstName + Constants.General.WELCOME_AFTER_NAME;
    // The name goes in as a bold entity, not as Markdown: characters like _ * ` [ in it stay plain text
    MessageEntity boldName = MessageEntity.builder()
        .type("bold")
        .offset(beforeName.length())
        .length(firstName.length())
        .build();
    return SendMessageGenerator.generateWithEntities(text, message.getChatId(), menuKeyboard(), List.of(boldName));
  }

  public SendMessage onClickStart(Message message) {
    String inlineMessage = Constants.General.QUESTION;
    InlineKeyboardMarkup inlineKeyboard = keyboardOnClickStart(message.getFrom());
    return SendMessageGenerator.generate(inlineMessage, message.getChatId(), inlineKeyboard);
  }

  /** Turns the message with an open section back into the section choice. */
  public EditMessageText onClickBack(CallbackQuery callbackQuery) {
    return EditMessageGenerator.generate(
        callbackQuery.getMessage(), Constants.General.QUESTION, keyboardOnClickStart(callbackQuery.getFrom()));
  }

  private InlineKeyboardMarkup keyboardOnClickStart(User user) {
    String skillsButtonText = resolveSkillsButtonText(user);
    InlineKeyboardButton button1 = InlineKeyboardButtonGenerator
        .generate(skillsButtonText, CallbackState.SKILLS.value);
    InlineKeyboardButton button2 = InlineKeyboardButtonGenerator
        .generate(Constants.Start.VENDOR_RECIPES, CallbackState.VENDOR_RECIPES.value);
    InlineKeyboardButton button3 = InlineKeyboardButtonGenerator
        .generate(Constants.Start.DIVINATION_RECIPES, CallbackState.DIVINATION_RECIPES.value);
    List<InlineKeyboardButton> row1 = List.of(button1, button2, button3);
    List<InlineKeyboardRow> keyboard = InlineKeyboardRowGenerator.generate(row1);
    return InlineKeyboardGenerator.withRows(keyboard);
  }

  private String resolveSkillsButtonText(User user) {
    try {
      LeagueEntity league = userDao.readLeague(user);
      if (league == null) {
        return Constants.Start.SKILLS;
      }
      return dataAccessService.findDivineOrbChaosRate(league)
          .map(rate -> Constants.Start.SKILLS_WITH_DIVINE_RATE.formatted(Math.round(rate)))
          .orElse(Constants.Start.SKILLS);
    } catch (Exception e) {
      Long userId = user == null ? null : user.getId();
      log.warn("Failed to resolve skills button text for user {}, using default", userId, e);
      return Constants.Start.SKILLS;
    }
  }

  public SendMessage onClickSettings(Message message) {
    String inlineMessage = settingsService.generateInlineMessage(message.getFrom());
    InlineKeyboardMarkup inlineKeyboard = settingsService.generateKeyboard();
    return SendMessageGenerator.generate(inlineMessage, message.getChatId(), inlineKeyboard);
  }
}
