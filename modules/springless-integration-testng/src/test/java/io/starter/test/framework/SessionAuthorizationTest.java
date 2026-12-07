package io.starter.test.framework;

import io.starter.service.telegram.SessionAuthorization;

import it.tdlight.jni.TdApi;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class SessionAuthorizationTest {

  @Test
  void readyAndParameterSetupDoNotNeedLogin() {
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateReady())).isFalse();
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateWaitTdlibParameters()))
        .isFalse();
  }

  @Test
  void passwordStateLeftByInterruptedLoginNeedsLogin() {
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateWaitPassword())).isTrue();
  }

  @Test
  void everyOtherInteractiveStateNeedsLogin() {
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateWaitPhoneNumber())).isTrue();
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateWaitCode())).isTrue();
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateWaitEmailAddress())).isTrue();
    assertThat(SessionAuthorization.needsInteractiveLogin(new TdApi.AuthorizationStateLoggingOut())).isTrue();
  }
}
