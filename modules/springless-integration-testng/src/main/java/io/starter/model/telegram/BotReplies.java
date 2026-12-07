package io.starter.model.telegram;

import java.util.Arrays;
import java.util.List;

import it.tdlight.jni.TdApi;

public final class BotReplies {

  private BotReplies() {
  }

  public static boolean isReplyFrom(TdApi.Message message, long botChatId, long afterMessageId) {
    return message.chatId == botChatId && !message.isOutgoing && message.id > afterMessageId;
  }

  public static BotReply toReply(TdApi.Message message) {
    String text = message.content instanceof TdApi.MessageText messageText ? messageText.text.text : "";
    return new BotReply(text, keyboard(message.replyMarkup), buttons(message.replyMarkup));
  }

  private static BotReply.Keyboard keyboard(TdApi.ReplyMarkup markup) {
    return switch (markup) {
      case TdApi.ReplyMarkupShowKeyboard _ -> BotReply.Keyboard.REPLY;
      case TdApi.ReplyMarkupInlineKeyboard _ -> BotReply.Keyboard.INLINE;
      case null, default -> BotReply.Keyboard.NONE;
    };
  }

  private static List<String> buttons(TdApi.ReplyMarkup markup) {
    return switch (markup) {
      case TdApi.ReplyMarkupShowKeyboard keyboard -> Arrays.stream(keyboard.rows)
          .flatMap(Arrays::stream)
          .map(button -> button.text)
          .toList();
      case TdApi.ReplyMarkupInlineKeyboard keyboard -> Arrays.stream(keyboard.rows)
          .flatMap(Arrays::stream)
          .map(button -> button.text)
          .toList();
      case null, default -> List.of();
    };
  }
}
