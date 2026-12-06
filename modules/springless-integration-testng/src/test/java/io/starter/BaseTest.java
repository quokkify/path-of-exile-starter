package io.starter;

import io.starter.config.AppConfiguration;
import io.starter.steps.HealthSteps;

import dev.quokkify.config.ConfigRegistry;

public abstract class BaseTest {

  protected static final AppConfiguration CONFIG = ConfigRegistry.get(AppConfiguration.class);

  protected final HealthSteps aggregatorSteps = new HealthSteps(CONFIG.a8rBaseUrl());
  protected final HealthSteps webhookSteps = new HealthSteps(CONFIG.webhookUrl());
}
