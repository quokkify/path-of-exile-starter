package io.starter.service.telegram.web;

/**
 * What Telegram Web shows after loading: the chat list (logged in), the login screen, or neither yet.
 */
public enum WebSessionState {
  READY,
  LOGGED_OUT,
  NOT_LOADED;

  public static WebSessionState of(boolean chatListVisible, boolean loginScreenVisible) {
    if (chatListVisible) {
      return READY;
    }
    return loginScreenVisible ? LOGGED_OUT : NOT_LOADED;
  }
}
