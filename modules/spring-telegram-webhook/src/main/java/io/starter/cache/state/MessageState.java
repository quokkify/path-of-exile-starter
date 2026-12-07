package io.starter.cache.state;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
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
  HELP("/help"),
  FEEDBACK("%s Feedback".formatted(Emoji.PERFORMING_ARTS));

  public final String value;

  // "/start", "/start@bot_name" (groups) and "/start payload" (deep links)
  private static final Pattern COMMAND = Pattern.compile("/(\\w+)(@\\w+)?(\\s.*)?", Pattern.DOTALL);
  private static final Map<String, MessageState> COMMANDS =
      Map.of("start", WELCOME, "settings", SETTINGS, "help", HELP);

  public static MessageState byText(String text) {
    if (text == null) {
      return NO_CMD;
    }
    String input = text.strip();
    Matcher command = COMMAND.matcher(input);
    if (command.matches()) {
      return COMMANDS.getOrDefault(command.group(1).toLowerCase(Locale.ROOT), NO_CMD);
    }
    for (MessageState state : MessageState.values()) {
      if (state != NO_CMD && (state.value.equalsIgnoreCase(input) || state.label().equalsIgnoreCase(input))) {
        return state;
      }
    }
    return NO_CMD;
  }

  /** Text after "/start": the payload of a deep link, or an empty string. */
  public static String startPayload(String text) {
    if (text == null) {
      return StringUtils.EMPTY;
    }
    Matcher command = COMMAND.matcher(text.strip());
    if (!command.matches() || !"start".equalsIgnoreCase(command.group(1)) || command.group(3) == null) {
      return StringUtils.EMPTY;
    }
    return command.group(3).strip();
  }

  /** Button text without its leading emoji, as a user would type it. */
  private String label() {
    int separator = value.indexOf(' ');
    return separator < 0 ? value : value.substring(separator + 1);
  }
}
