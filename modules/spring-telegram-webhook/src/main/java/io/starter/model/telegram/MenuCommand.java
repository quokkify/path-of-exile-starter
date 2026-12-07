package io.starter.model.telegram;

/** One entry of the bot command menu: the command without the slash and its description. */
public record MenuCommand(String command, String description) {
}
