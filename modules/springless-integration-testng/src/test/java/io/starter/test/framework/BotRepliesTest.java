package io.starter.test.framework;

import java.util.List;

import io.starter.model.telegram.BotReplies;
import io.starter.model.telegram.BotReply;

import it.tdlight.jni.TdApi;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class BotRepliesTest {

  private static final long BOT_CHAT = 42;
  private static final long SENT_ID = 10;

  @Test
  void acceptsIncomingBotMessageAfterSent() {
    assertThat(BotReplies.isReplyFrom(message(BOT_CHAT, 11, false), BOT_CHAT, SENT_ID)).isTrue();
  }

  @Test
  void ignoresMessagesOlderThanSent() {
    assertThat(BotReplies.isReplyFrom(message(BOT_CHAT, 9, false), BOT_CHAT, SENT_ID)).isFalse();
  }

  @Test
  void ignoresOutgoingMessages() {
    assertThat(BotReplies.isReplyFrom(message(BOT_CHAT, 11, true), BOT_CHAT, SENT_ID)).isFalse();
  }

  @Test
  void ignoresOtherChats() {
    assertThat(BotReplies.isReplyFrom(message(43, 11, false), BOT_CHAT, SENT_ID)).isFalse();
  }

  @Test
  void extractsTextAndReplyKeyboard() {
    TdApi.Message message = message(BOT_CHAT, 11, false);
    message.content = text("👋\nGreetings, Exile Yaraslau!");
    TdApi.ReplyMarkupShowKeyboard keyboard = new TdApi.ReplyMarkupShowKeyboard();
    keyboard.rows = new TdApi.KeyboardButton[][] {
        {keyboardButton("🎗 Start"), keyboardButton("⚙ Settings")},
        {keyboardButton("Feedback")}
    };
    message.replyMarkup = keyboard;

    assertThat(BotReplies.toReply(message)).isEqualTo(new BotReply("👋\nGreetings, Exile Yaraslau!",
        BotReply.Keyboard.REPLY, List.of("🎗 Start", "⚙ Settings", "Feedback")));
  }

  @Test
  void extractsInlineKeyboard() {
    TdApi.Message message = message(BOT_CHAT, 11, false);
    message.content = text("What options do you want to choose ?");
    TdApi.ReplyMarkupInlineKeyboard keyboard = new TdApi.ReplyMarkupInlineKeyboard();
    keyboard.rows = new TdApi.InlineKeyboardButton[][] {
        {inlineButton("Skills"), inlineButton("Vendor recipes")}
    };
    message.replyMarkup = keyboard;

    BotReply reply = BotReplies.toReply(message);

    assertThat(reply.keyboard()).isEqualTo(BotReply.Keyboard.INLINE);
    assertThat(reply.buttons()).containsExactly("Skills", "Vendor recipes");
  }

  @Test
  void nonTextMessageHasEmptyTextAndNoButtons() {
    TdApi.Message message = message(BOT_CHAT, 11, false);
    message.content = new TdApi.MessagePhoto();

    assertThat(BotReplies.toReply(message)).isEqualTo(new BotReply("", BotReply.Keyboard.NONE, List.of()));
  }

  private static TdApi.Message message(long chatId, long id, boolean outgoing) {
    TdApi.Message message = new TdApi.Message();
    message.chatId = chatId;
    message.id = id;
    message.isOutgoing = outgoing;
    return message;
  }

  private static TdApi.MessageText text(String value) {
    TdApi.MessageText content = new TdApi.MessageText();
    content.text = new TdApi.FormattedText(value, new TdApi.TextEntity[0]);
    return content;
  }

  private static TdApi.KeyboardButton keyboardButton(String label) {
    TdApi.KeyboardButton button = new TdApi.KeyboardButton();
    button.text = label;
    return button;
  }

  private static TdApi.InlineKeyboardButton inlineButton(String label) {
    TdApi.InlineKeyboardButton button = new TdApi.InlineKeyboardButton();
    button.text = label;
    return button;
  }
}
