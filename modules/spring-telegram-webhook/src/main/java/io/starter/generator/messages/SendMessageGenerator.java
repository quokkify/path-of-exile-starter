package io.starter.generator.messages;

import java.util.List;

import lombok.experimental.UtilityClass;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.MessageEntity;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;

@UtilityClass
public class SendMessageGenerator {

  public static SendMessage generate(String text,
                                     long chatId) {
    return SendMessage.builder()
        .chatId(chatId)
        .parseMode("Markdown")
        .text(text)
        .build();
  }

  public static SendMessage generate(String text, long chatId, InlineKeyboardMarkup keyboardMarkup) {
    SendMessage message = generate(text, chatId);
    message.setReplyMarkup(keyboardMarkup);
    return message;
  }

  /** Text is sent as is, without a parse mode; formatting comes only from the given entities. */
  public static SendMessage generateWithEntities(String text,
                                                 long chatId,
                                                 ReplyKeyboardMarkup keyboard,
                                                 List<MessageEntity> entities) {
    return SendMessage.builder()
        .chatId(chatId)
        .text(text)
        .entities(entities)
        .replyMarkup(keyboard)
        .build();
  }

  public static SendMessage generate(String text, long chatId, ReplyKeyboardMarkup keyboard) {
    SendMessage message = generate(text, chatId);
    message.setReplyMarkup(keyboard);
    return message;
  }
}
