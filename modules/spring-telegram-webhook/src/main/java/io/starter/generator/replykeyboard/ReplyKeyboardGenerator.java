package io.starter.generator.replykeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.starter.generator.replykeyboard.buttons.KeyboardButtonGenerator;
import io.starter.generator.replykeyboard.rows.KeyboardRowGenerator;

import lombok.experimental.UtilityClass;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

@UtilityClass
public class ReplyKeyboardGenerator {

  public static ReplyKeyboardMarkup replyMenu(List<String> line1,
                                              List<String> line2) {
    // an empty line gives no row: Telegram does not need a row without buttons
    List<KeyboardRow> keyboard = new ArrayList<>(Stream.of(line1, line2)
        .filter(line -> !line.isEmpty())
        .map(line -> KeyboardRowGenerator.generate(line.stream().map(KeyboardButtonGenerator::generate).toList()))
        .toList());
    ReplyKeyboardMarkup replyKeyboardMarkup = buildReplyKeyboard();
    replyKeyboardMarkup.setKeyboard(keyboard);
    replyKeyboardMarkup.setResizeKeyboard(true);
    return replyKeyboardMarkup;
  }

  private ReplyKeyboardMarkup buildReplyKeyboard() {
    return ReplyKeyboardMarkup.builder()
        .selective(true)
        .resizeKeyboard(true)
        .oneTimeKeyboard(false)
        .build();
  }
}
