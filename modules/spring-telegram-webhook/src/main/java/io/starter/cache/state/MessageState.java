package io.starter.cache.state;

import java.util.regex.Pattern;

import io.starter.constants.Emoji;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;

@AllArgsConstructor
public enum MessageState {

  NO_CMD(StringUtils.EMPTY),
  WELCOME("/start"),
  START("%s Start".formatted(Emoji.YELLOW_RIBBON)),
  SETTINGS("%s Settings".formatted(Emoji.GEAR)),
  FEEDBACK("%s Feedback".formatted(Emoji.PERFORMING_ARTS));

  public final String value;

  // "/start", "/start@bot_name" (groups) and "/start payload" (deep links)
  private static final Pattern START_COMMAND =
      Pattern.compile("/start(@\\w+)?(\\s.*)?", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

  public static MessageState byText(String text) {
    if (text == null) {
      return NO_CMD;
    }
    String input = text.strip();
    if (START_COMMAND.matcher(input).matches()) {
      return WELCOME;
    }
    for (MessageState state : MessageState.values()) {
      if (state != NO_CMD && (state.value.equalsIgnoreCase(input) || state.label().equalsIgnoreCase(input))) {
        return state;
      }
    }
    return NO_CMD;
  }

  /** Button text without its leading emoji, as a user would type it. */
  private String label() {
    int separator = value.indexOf(' ');
    return separator < 0 ? value : value.substring(separator + 1);
  }
}
