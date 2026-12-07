package io.starter.model.telegram;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;

import io.starter.cache.CallbackCache;
import io.starter.cache.MessageCache;
import io.starter.cache.state.CallbackState;
import io.starter.cache.state.MessageState;
import io.starter.handler.UpdateHandler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;

@Component
@Slf4j
public class TelegramFacade {

  private final UpdateHandler updateHandler;
  private final BiConsumer<Message, MessageState> messageConsumer;
  private final BiConsumer<CallbackQuery, CallbackState> callbackConsumer;
  private final Function<User, CallbackState> callbackHandler;
  private final Function<User, MessageState> messageHandler;

  public TelegramFacade(UpdateHandler updateHandler,
                        CallbackCache callbackCache,
                        MessageCache messageCache) {
    this.updateHandler = updateHandler;
    this.messageConsumer = messageCache::saveState;
    this.callbackConsumer = callbackCache::saveState;
    this.messageHandler = messageCache::getCurrentState;
    this.callbackHandler = callbackCache::getCurrentState;
  }

  public BotApiMethod<?> handleOnUpdate(Update update) {
    if (update.hasCallbackQuery()) {
      return handleOnCallback(update.getCallbackQuery());
    }
    return handleOnMessage(update.getMessage());
  }

  // INFO lines name only the recognised command or button: no user id, names or message text
  private BotApiMethod<?> handleOnMessage(Message message) {
    final MessageState state = Objects.requireNonNull(MessageState.byText(message.getText()));
    log.info("Message received, command [{}]", state);
    final User user = message.getFrom();
    messageConsumer.accept(message, state);
    return updateHandler.handleOnUpdate(message, messageHandler.apply(user));
  }

  private BotApiMethod<?> handleOnCallback(CallbackQuery callback) {
    final CallbackState state = Objects.requireNonNull(CallbackState.byData(callback.getData()));
    log.info("Callback received, action [{}]", state);
    final User user = callback.getFrom();
    callbackConsumer.accept(callback, state);
    return updateHandler.handleOnUpdate(callback, callbackHandler.apply(user));
  }
}
