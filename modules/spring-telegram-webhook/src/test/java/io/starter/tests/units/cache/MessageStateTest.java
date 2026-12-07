package io.starter.tests.units.cache;

import io.starter.cache.state.MessageState;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression guard for #1164: the forms of a command that Telegram clients really send are recognised.
 */
@Epic("Telegram Webhook")
@Feature("Command recognition")
public class MessageStateTest {

  @DataProvider
  Object[][] recognised() {
    return new Object[][] {
        {"/start", MessageState.WELCOME},
        {"/START", MessageState.WELCOME},
        {" /start ", MessageState.WELCOME},
        {"/start@some_bot", MessageState.WELCOME},
        {"/start hello", MessageState.WELCOME},
        {"/start@some_bot hello", MessageState.WELCOME},
        {MessageState.START.value, MessageState.START},
        {"Start", MessageState.START},
        {"start", MessageState.START},
        {"Settings", MessageState.SETTINGS},
        {"/settings", MessageState.SETTINGS},
        {"/Settings@some_bot", MessageState.SETTINGS},
        {"/help", MessageState.HELP},
        {"/help@some_bot", MessageState.HELP},
        {"/settings extra", MessageState.SETTINGS},
        {"/help\nme", MessageState.HELP},
        {" /HELP ", MessageState.HELP},
        {"Feedback", MessageState.FEEDBACK},
    };
  }

  @Test(dataProvider = "recognised")
  void recognisesCommand(String text, MessageState expected) {
    assertThat(MessageState.byText(text)).isEqualTo(expected);
  }

  @DataProvider
  Object[][] unknown() {
    return new Object[][] {
        {null}, {""}, {"   "}, {"/unknown"}, {"/helpme"}, {"/settingsx"}, {"help"}, {"hello"},
        {"/started"}, {"/startle me"}, {"Start now"}, {"💎"},
    };
  }

  @Test(dataProvider = "unknown")
  void everythingElseIsNoCommand(String text) {
    assertThat(MessageState.byText(text)).isEqualTo(MessageState.NO_CMD);
  }

  @DataProvider
  Object[][] payloads() {
    return new Object[][] {
        {"/start skills", "skills"},
        {"/start@some_bot  Vendor ", "Vendor"},
        {"/START divination", "divination"},
        {"/start", ""},
        {"/start@some_bot", ""},
        {"/settings skills", ""},
        {"skills", ""},
        {null, ""},
    };
  }

  @Test(dataProvider = "payloads")
  void readsStartPayload(String text, String expected) {
    assertThat(MessageState.startPayload(text)).isEqualTo(expected);
  }
}
