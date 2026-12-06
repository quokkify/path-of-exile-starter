package io.starter.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

public final class WebhookSecret {

  private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{1,256}");

  private final byte[] expected;

  private WebhookSecret(String raw) {
    this.expected = raw.getBytes(StandardCharsets.UTF_8);
  }

  public static WebhookSecret of(String raw) {
    if (raw == null || !FORMAT.matcher(raw).matches()) {
      throw new IllegalStateException("TELEGRAM_BOT_SECRET_TOKEN is missing or malformed");
    }
    return new WebhookSecret(raw);
  }

  public boolean matches(String header) {
    if (header == null) {
      return false;
    }
    return MessageDigest.isEqual(expected, header.getBytes(StandardCharsets.UTF_8));
  }

  public String value() {
    return new String(expected, StandardCharsets.UTF_8);
  }

  @Override
  public String toString() {
    return "WebhookSecret[***]";
  }
}
