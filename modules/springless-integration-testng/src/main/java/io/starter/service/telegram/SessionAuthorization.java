package io.starter.service.telegram;

import it.tdlight.jni.TdApi;

public final class SessionAuthorization {

  private SessionAuthorization() {
  }

  /**
   * A saved session goes straight from parameter setup to ready; any other state means TDLib wants
   * interactive input (phone, code, 2FA password, email, ...) or the session is gone.
   */
  public static boolean needsInteractiveLogin(TdApi.AuthorizationState state) {
    return !(state instanceof TdApi.AuthorizationStateReady
        || state instanceof TdApi.AuthorizationStateWaitTdlibParameters);
  }
}
