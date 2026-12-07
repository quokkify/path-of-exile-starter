package io.starter.model.telegram;

import java.util.List;

public record BotReply(String text, Keyboard keyboard, List<String> buttons) {

  public enum Keyboard {
    NONE,
    REPLY,
    INLINE
  }

  public BotReply {
    buttons = List.copyOf(buttons);
  }
}
