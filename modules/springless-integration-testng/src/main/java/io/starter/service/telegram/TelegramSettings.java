package io.starter.service.telegram;

import java.nio.file.Path;

import io.starter.config.TelegramE2EConfiguration;

import it.tdlight.client.APIToken;
import it.tdlight.client.TDLibSettings;

public final class TelegramSettings {

  private TelegramSettings() {
  }

  public static TDLibSettings create(TelegramE2EConfiguration config) {
    TDLibSettings settings = TDLibSettings.create(new APIToken(config.apiId(), config.apiHash()));
    settings.setUseTestDatacenter(true);
    Path sessionDir = Path.of(config.sessionDir());
    settings.setDatabaseDirectoryPath(sessionDir.resolve("data"));
    settings.setDownloadedFilesDirectoryPath(sessionDir.resolve("downloads"));
    return settings;
  }
}
