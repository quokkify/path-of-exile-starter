package io.starter.generator.messages;

import lombok.experimental.UtilityClass;

@UtilityClass
public class Markdown {

  /** Makes text from data safe inside a message sent with the legacy "Markdown" parse mode. */
  public static String escape(String text) {
    return text == null ? null : text.replaceAll("([_*`\\[])", "\\\\$1");
  }
}
