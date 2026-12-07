package io.starter.service.telegram;

import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.starter.config.TelegramE2EConfiguration;
import io.starter.model.telegram.BotReplies;
import io.starter.model.telegram.BotReply;

import it.tdlight.Init;
import it.tdlight.client.AuthenticationData;
import it.tdlight.client.AuthenticationSupplier;
import it.tdlight.client.SimpleTelegramClient;
import it.tdlight.client.SimpleTelegramClientBuilder;
import it.tdlight.client.SimpleTelegramClientFactory;
import it.tdlight.jni.TdApi;

/**
 * Telegram test-environment user that only works from a saved session. It never logs in: a missing or
 * expired session fails fast and points to the {@code telegramLogin} task.
 */
public final class TelegramUserClient implements AutoCloseable {

  private static final Duration READY_TIMEOUT = Duration.ofSeconds(30);
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

  private final SimpleTelegramClientFactory factory;
  private final SimpleTelegramClient client;
  private final BlockingQueue<TdApi.Message> incoming;
  private final TdApi.User me;

  private TelegramUserClient(SimpleTelegramClientFactory factory, SimpleTelegramClient client,
                             BlockingQueue<TdApi.Message> incoming) {
    this.factory = factory;
    this.client = client;
    this.incoming = incoming;
    this.me = await(client.getMeAsync(), REQUEST_TIMEOUT, "getMe");
  }

  public static TelegramUserClient open(TelegramE2EConfiguration config) {
    String noSession = "No Telegram session in " + config.sessionDir()
        + "; run ./gradlew :modules:springless-integration-testng:telegramLogin";
    try {
      Init.init();
    } catch (Exception e) {
      throw new IllegalStateException("TDLight native library failed to load", e);
    }
    BlockingQueue<TdApi.Message> incoming = new LinkedBlockingQueue<>();
    CompletableFuture<Void> ready = new CompletableFuture<>();
    SimpleTelegramClientFactory factory = new SimpleTelegramClientFactory();
    SimpleTelegramClientBuilder builder = factory.builder(TelegramSettings.create(config));
    builder.addUpdateHandler(TdApi.UpdateNewMessage.class, update -> incoming.add(update.message));
    builder.addUpdateHandler(TdApi.UpdateAuthorizationState.class, update -> {
      TdApi.AuthorizationState state = update.authorizationState;
      if (state instanceof TdApi.AuthorizationStateReady) {
        ready.complete(null);
      } else if (SessionAuthorization.needsInteractiveLogin(state)) {
        ready.completeExceptionally(new IllegalStateException(
            noSession + " (state " + state.getClass().getSimpleName() + ")"));
      }
    });
    builder.setClientInteraction((parameter, info) ->
        CompletableFuture.failedFuture(new IllegalStateException(noSession + " (asked for " + parameter + ")")));
    AuthenticationSupplier<AuthenticationData> sessionOnly =
        () -> CompletableFuture.failedFuture(new IllegalStateException(noSession));
    SimpleTelegramClient client = builder.build(sessionOnly);
    try {
      await(ready, READY_TIMEOUT, "authorization");
      return new TelegramUserClient(factory, client, incoming);
    } catch (RuntimeException e) {
      closeQuietly(client, factory);
      throw e;
    }
  }

  public TdApi.User me() {
    return me;
  }

  public BotReply sendAndAwaitReply(String botUsername, String text, Duration timeout) {
    String username = botUsername.startsWith("@") ? botUsername.substring(1) : botUsername;
    TdApi.Chat chat = await(client.send(new TdApi.SearchPublicChat(username)), REQUEST_TIMEOUT,
        "search @" + username);
    TdApi.SendMessage request = new TdApi.SendMessage();
    request.chatId = chat.id;
    TdApi.InputMessageText content = new TdApi.InputMessageText();
    content.text = new TdApi.FormattedText(text, new TdApi.TextEntity[0]);
    request.inputMessageContent = content;
    TdApi.Message sent = await(client.sendMessage(request, true), REQUEST_TIMEOUT, "send message");

    long deadline = System.nanoTime() + timeout.toNanos();
    try {
      while (true) {
        long left = deadline - System.nanoTime();
        TdApi.Message message = left > 0 ? incoming.poll(left, TimeUnit.NANOSECONDS) : null;
        if (message == null) {
          throw new AssertionError("No reply from @" + username + " within " + timeout.toSeconds() + "s");
        }
        if (BotReplies.isReplyFrom(message, chat.id, sent.id)) {
          return BotReplies.toReply(message);
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while waiting for @" + username, e);
    }
  }

  @Override
  public void close() throws Exception {
    try {
      client.closeAndWait();
    } finally {
      factory.close();
    }
  }

  private static <T> T await(CompletableFuture<T> future, Duration timeout, String what) {
    try {
      return future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
    } catch (ExecutionException e) {
      if (e.getCause() instanceof RuntimeException runtime) {
        throw runtime;
      }
      throw new IllegalStateException("Telegram " + what + " failed", e.getCause());
    } catch (TimeoutException e) {
      throw new IllegalStateException("Telegram " + what + " timed out after " + timeout.toSeconds() + "s", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted during Telegram " + what, e);
    }
  }

  private static void closeQuietly(SimpleTelegramClient client, SimpleTelegramClientFactory factory) {
    try {
      client.closeAndWait();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } finally {
      factory.close();
    }
  }
}
