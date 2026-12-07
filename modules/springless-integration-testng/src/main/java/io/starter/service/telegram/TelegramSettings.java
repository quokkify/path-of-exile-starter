package io.starter.service.telegram;

import java.nio.file.Path;

import io.starter.config.TelegramE2eConfig;

import it.tdlight.client.APIToken;
import it.tdlight.client.TDLibSettings;

public final class TelegramSettings {

  private TelegramSettings() {
  }

  public static TDLibSettings create() {
    TDLibSettings settings = TDLibSettings.create(new APIToken(TelegramE2eConfig.apiId(), TelegramE2eConfig.apiHash()));
    settings.setUseTestDatacenter(true);
    Path sessionDir = Path.of(TelegramE2eConfig.sessionDir());
    settings.setDatabaseDirectoryPath(sessionDir.resolve("data"));
    settings.setDownloadedFilesDirectoryPath(sessionDir.resolve("downloads"));
    return settings;
  }
}
