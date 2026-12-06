package io.starter.telegram;

import java.util.List;

public record BotReply(String text, List<String> buttons) {

  public BotReply {
    buttons = List.copyOf(buttons);
  }
}
