package io.starter.test.framework;

import io.starter.service.telegram.web.WebSessionState;

import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WebSessionStateTest {

  @Test
  void chatListMeansReadyEvenIfLoginMarkupLingers() {
    assertThat(WebSessionState.of(true, false)).isEqualTo(WebSessionState.READY);
    assertThat(WebSessionState.of(true, true)).isEqualTo(WebSessionState.READY);
  }

  @Test
  void loginScreenWithoutChatListMeansLoggedOut() {
    assertThat(WebSessionState.of(false, true)).isEqualTo(WebSessionState.LOGGED_OUT);
  }

  @Test
  void neitherMeansNotLoadedNotLoggedOut() {
    assertThat(WebSessionState.of(false, false)).isEqualTo(WebSessionState.NOT_LOADED);
  }
}
