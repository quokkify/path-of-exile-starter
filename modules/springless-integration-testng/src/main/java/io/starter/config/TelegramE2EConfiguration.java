package io.starter.config;

import org.aeonbits.owner.Config;

@Config.LoadPolicy(Config.LoadType.MERGE)
@Config.Sources({"system:env", "system:properties"})
public interface TelegramE2EConfiguration extends Config {

  @Key("TG_API_ID")
  int apiId();

  @Key("TG_API_HASH")
  String apiHash();

  @Key("TG_SESSION_DIR")
  @DefaultValue(".telegram-session")
  String sessionDir();

  @Key("E2E_TELEGRAM_BOT_USERNAME")
  String botUsername();

  @Key("TG_REPLY_TIMEOUT_SECONDS")
  @DefaultValue("30")
  int replyTimeoutSeconds();
}
