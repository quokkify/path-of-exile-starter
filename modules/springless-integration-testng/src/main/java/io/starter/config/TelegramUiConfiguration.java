package io.starter.config;

import org.aeonbits.owner.Config;

@Config.LoadPolicy(Config.LoadType.MERGE)
@Config.Sources({"system:env", "system:properties"})
public interface TelegramUiConfiguration extends Config {

  @Key("TG_WEB_PROFILE_DIR")
  @DefaultValue(".telegram-web-profile")
  String profileDir();

  @Key("TG_WEB_URL")
  @DefaultValue("https://web.telegram.org/k/?test=1")
  String webUrl();

  @Key("TG_WEB_HEADLESS")
  @DefaultValue("false")
  boolean headless();

  @Key("E2E_TELEGRAM_USER_FIRST_NAME")
  String userFirstName();

  @Key("E2E_TELEGRAM_BOT_USERNAME")
  String botUsername();

  @Key("TG_REPLY_TIMEOUT_SECONDS")
  @DefaultValue("30")
  int replyTimeoutSeconds();
}
