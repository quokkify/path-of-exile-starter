package io.starter.config;

import org.aeonbits.owner.Config;

import static org.aeonbits.owner.Config.Sources;

@Sources("system:env")
public interface HttpTimeoutConfiguration extends Config {

  @Key("HTTP_CONNECT_TIMEOUT_MS")
  @DefaultValue("5000")
  long connectTimeoutMs();

  @Key("HTTP_RESPONSE_TIMEOUT_MS")
  @DefaultValue("30000")
  long responseTimeoutMs();
}
