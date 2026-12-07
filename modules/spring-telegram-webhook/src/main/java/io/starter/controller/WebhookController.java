package io.starter.controller;

import java.util.Objects;

import io.starter.model.telegram.Telegram;
import io.starter.security.WebhookSecret;
import io.starter.service.CallbackAcknowledger;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;

@RestController
@Slf4j
public class WebhookController {

  private final Telegram telegram;
  private final ObjectMapper telegramObjectMapper;
  private final WebhookSecret webhookSecret;
  private final CallbackAcknowledger callbackAcknowledger;

  public WebhookController(
      Telegram telegram, ObjectMapper telegramObjectMapper, WebhookSecret webhookSecret,
      CallbackAcknowledger callbackAcknowledger) {
    this.telegram = telegram;
    this.telegramObjectMapper = telegramObjectMapper;
    this.webhookSecret = webhookSecret;
    this.callbackAcknowledger = callbackAcknowledger;
  }

  @PostMapping("/")
  public ResponseEntity<BotApiMethod<?>> onUpdateReceived(
      @RequestHeader(name = "X-Telegram-Bot-Api-Secret-Token", required = false) String secret,
      @RequestBody byte[] payload) {
    if (!webhookSecret.matches(secret)) {
      log.warn("Rejected webhook request with missing or invalid secret token");
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
    Update update;
    try {
      update = telegramObjectMapper.readValue(payload, Update.class);
    } catch (Exception exception) {
      log.error("Failed to deserialize telegram update payload", exception);
      return ResponseEntity.ok().build();
    }
    if (update.hasCallbackQuery()) {
      CallbackQuery callbackQuery = update.getCallbackQuery();
      log.info("Telegram has catch callback with id ['{}']", callbackQuery.getId());
      callbackAcknowledger.acknowledge(callbackQuery.getId());
    } else if (Objects.isNull(update.getMessage())) {
      log.warn("Telegram has catch update without message, update id ['{}'], type ['{}']",
          update.getUpdateId(), updateType(update));
      return ResponseEntity.ok().build();
    } else {
      Message message = update.getMessage();
      log.info("Telegram has catch message with id ['{}']", message.getMessageId());
    }
    return ResponseEntity.ok(telegram.consumeUpdate(update));
  }

  private static String updateType(Update update) {
    if (update.hasEditedMessage()) {
      return "edited_message";
    } else if (update.hasChannelPost()) {
      return "channel_post";
    } else if (update.hasEditedChannelPost()) {
      return "edited_channel_post";
    } else if (update.hasInlineQuery()) {
      return "inline_query";
    } else if (update.hasChosenInlineQuery()) {
      return "chosen_inline_result";
    } else if (update.hasShippingQuery()) {
      return "shipping_query";
    } else if (update.hasPreCheckoutQuery()) {
      return "pre_checkout_query";
    } else if (update.hasPoll()) {
      return "poll";
    } else if (update.hasPollAnswer()) {
      return "poll_answer";
    } else if (update.hasMyChatMember()) {
      return "my_chat_member";
    } else if (update.hasChatMember()) {
      return "chat_member";
    } else if (update.hasChatJoinRequest()) {
      return "chat_join_request";
    }
    return "unknown";
  }
}
