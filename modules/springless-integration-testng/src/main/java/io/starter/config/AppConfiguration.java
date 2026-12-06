package io.starter.config;

import org.aeonbits.owner.Config;

@Config.LoadPolicy(Config.LoadType.MERGE)
@Config.Sources({"system:env", "system:properties"})
public interface AppConfiguration extends Config {

  @Key("A8R_BASE_URL")
  @DefaultValue("http://localhost:8080")
  String a8rBaseUrl();

  @Key("WEBHOOK_URL")
  @DefaultValue("http://localhost:5050")
  String webhookUrl();
}
