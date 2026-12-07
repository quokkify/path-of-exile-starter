package io.starter.tests.units.handler.callback.recipes;

import io.starter.cache.state.CallbackState;
import io.starter.constants.Constants;
import io.starter.entity.LeagueEntity;
import io.starter.entity.UniqueJewelEntity;
import io.starter.entity.VendorRecipeEntity;
import io.starter.handler.UpdateHandler;
import io.starter.model.aggregator.VendorRecipeDiagnostic;
import io.starter.model.aggregator.VendorRecipeItemDiagnostic;
import io.starter.model.telegram.TelegramFacade;
import io.starter.service.DivinationRecipeService;
import io.starter.tests.units.handler.callback.BaseCallbackTest;

import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

public class InteractionsTest extends BaseCallbackTest {

  @Test(description = "Bot should react on clicking button 'Anima Stone'")
  void testUserInteractionInAnimaStoneMenu() {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));
    String callbackQueryId = String.valueOf(faker.number().positive());
    VendorRecipeEntity recipe = new VendorRecipeEntity(Constants.Recipes.ANIMA_STONE, 120.0, 55.0);
    UniqueJewelEntity might = new UniqueJewelEntity(Constants.Recipes.PRIMORDIAL_MIGHT, 20.0);
    UniqueJewelEntity harmony = new UniqueJewelEntity(Constants.Recipes.PRIMORDIAL_HARMONY, 30.0);
    UniqueJewelEntity eminence = new UniqueJewelEntity(Constants.Recipes.PRIMORDIAL_EMINENCE, 15.0);

    when(leagueEntity.getName()).thenReturn("Keepers");
    when(callbackQuery.getData()).thenReturn(CallbackState.ANIMA_STONE.value);
    when(callbackQuery.getId()).thenReturn(callbackQueryId);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(dataAccessService.findVendorRecipeByNameAndLeague(Constants.Recipes.ANIMA_STONE, leagueEntity))
        .thenReturn(java.util.Optional.of(recipe));
    when(dataAccessService.findUniqueJewelByNameAndLeague(Constants.Recipes.PRIMORDIAL_MIGHT, leagueEntity))
        .thenReturn(java.util.Optional.of(might));
    when(dataAccessService.findUniqueJewelByNameAndLeague(Constants.Recipes.PRIMORDIAL_HARMONY, leagueEntity))
        .thenReturn(java.util.Optional.of(harmony));
    when(dataAccessService.findUniqueJewelByNameAndLeague(Constants.Recipes.PRIMORDIAL_EMINENCE, leagueEntity))
        .thenReturn(java.util.Optional.of(eminence));
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    EditMessageText expected = callbackAnswerService.onClickAnimaStone(callbackQuery);
    EditMessageText actual = (EditMessageText) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(EditMessageText.PATH);
    assertThat(actual.getText()).contains("Anima Stone profit");
    assertThat(actual.getText()).contains(Constants.Recipes.PRIMORDIAL_MIGHT);
    assertThat(actual.getText()).contains(Constants.Recipes.PRIMORDIAL_HARMONY);
    assertThat(actual.getText()).contains(Constants.Recipes.PRIMORDIAL_EMINENCE);
    assertThat(actual).isEqualTo(expected);
  }

  @Test(description = "Bot should react on clicking button 'Vendor Recipes'")
  void testUserInteractionInVendorRecipesMenu() {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));
    String callbackQueryId = String.valueOf(faker.number().positive());
    VendorRecipeEntity cheap = new VendorRecipeEntity("Cheap Recipe", 10.0, 3.0);
    VendorRecipeEntity expensive = new VendorRecipeEntity("Expensive Recipe", 100.0, 20.0);

    when(leagueEntity.getName()).thenReturn("Testing League");
    when(callbackQuery.getData()).thenReturn(CallbackState.VENDOR_RECIPES.value);
    when(callbackQuery.getId()).thenReturn(callbackQueryId);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(userDao.readRecipePage(user)).thenReturn(1);
    doNothing().when(userDao).saveRecipePage(user, 1);
    when(dataAccessService.findAllVendorRecipes(leagueEntity)).thenReturn(java.util.List.of(cheap, expensive));
    when(a8rService.getVendorRecipeDiagnostics("Testing League")).thenReturn(Mono.just(java.util.List.of()));
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    EditMessageText expected = callbackAnswerService.onClickVendorRecipes(callbackQuery);
    EditMessageText actual = (EditMessageText) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(EditMessageText.PATH);
    assertThat(actual.getText()).contains("Cheap Recipe");
    assertThat(actual.getText()).contains("Ingredients");
    assertThat(actual.getText()).doesNotContain("Recipe:");
    assertThat(actual.getText()).contains(":");
    assertThat(actual.getText()).doesNotContain("Craft cost");
    assertThat(actual.getText()).doesNotContain("Profit");
    assertThat(actual.getText()).doesNotContain("Result price");
    assertThat(actual).isEqualTo(expected);
  }

  /** Regression guard for #1166: after the start-up warm-up the first opening already shows ingredients. */
  @Test(description = "Vendor Recipes shows ingredients on the first opening after the warm-up")
  void testFirstOpeningOfVendorRecipesShowsIngredientsAfterWarmUp() {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    VendorRecipeItemDiagnostic ingredient =
        new VendorRecipeItemDiagnostic("Orb of Testing", 2, "currency", 1, 5.0, "ok");
    VendorRecipeDiagnostic diagnostic = new VendorRecipeDiagnostic(
        "warm-recipe", "Warm Recipe", null, java.util.List.of(ingredient), false, false);

    when(leagueEntity.getName()).thenReturn("Warm League");
    when(callbackQuery.getData()).thenReturn(CallbackState.VENDOR_RECIPES.value);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(userDao.readRecipePage(user)).thenReturn(1);
    when(dataAccessService.findAllVendorRecipes(leagueEntity))
        .thenReturn(java.util.List.of(new VendorRecipeEntity("Warm Recipe", 10.0, 3.0)));
    when(a8rService.getVendorRecipeDiagnostics("Warm League")).thenReturn(Mono.just(java.util.List.of(diagnostic)));

    callbackAnswerService.warmVendorDiagnostics(java.util.List.of("Warm League"));
    // a request made by the click itself would still be in flight when the message is built
    when(a8rService.getVendorRecipeDiagnostics("Warm League")).thenReturn(Mono.never());
    EditMessageText actual = callbackAnswerService.onClickVendorRecipes(callbackQuery);

    assertThat(actual.getText()).contains("Orb of Testing x2").doesNotContain("n/a");
  }

  @Test(description = "The warm-up waits longer for the aggregator than a button press does", timeOut = 10_000)
  void testWarmUpToleratesSlowAggregator() throws InterruptedException {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    VendorRecipeItemDiagnostic ingredient =
        new VendorRecipeItemDiagnostic("Orb of Patience", 1, "currency", 1, 5.0, "ok");
    VendorRecipeDiagnostic diagnostic = new VendorRecipeDiagnostic(
        "slow-recipe", "Slow Recipe", null, java.util.List.of(ingredient), false, false);
    java.util.concurrent.CountDownLatch loaded = new java.util.concurrent.CountDownLatch(1);

    when(leagueEntity.getName()).thenReturn("Slow League");
    when(callbackQuery.getData()).thenReturn(CallbackState.VENDOR_RECIPES.value);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(userDao.readRecipePage(user)).thenReturn(1);
    when(dataAccessService.findAllVendorRecipes(leagueEntity))
        .thenReturn(java.util.List.of(new VendorRecipeEntity("Slow Recipe", 10.0, 3.0)));
    // slower than the 2 s a button press is allowed to wait
    when(a8rService.getVendorRecipeDiagnostics("Slow League"))
        .thenReturn(Mono.delay(java.time.Duration.ofMillis(2500))
            .thenReturn(java.util.List.of(diagnostic))
            .doFinally(signal -> loaded.countDown()));

    callbackAnswerService.warmVendorDiagnostics(java.util.List.of("Slow League"));
    assertThat(loaded.await(8, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
    when(a8rService.getVendorRecipeDiagnostics("Slow League")).thenReturn(Mono.never());
    EditMessageText actual = callbackAnswerService.onClickVendorRecipes(callbackQuery);

    assertThat(actual.getText()).contains("Orb of Patience x1");
  }

  @Test(description = "A failed load of recipe details is retried on the next opening")
  void testFailedLoadOfVendorRecipeDetailsIsRetried() {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    VendorRecipeItemDiagnostic ingredient =
        new VendorRecipeItemDiagnostic("Orb of Retry", 1, "currency", 1, 5.0, "ok");
    VendorRecipeDiagnostic diagnostic = new VendorRecipeDiagnostic(
        "retry-recipe", "Retry Recipe", null, java.util.List.of(ingredient), false, false);

    when(leagueEntity.getName()).thenReturn("Retry League");
    when(callbackQuery.getData()).thenReturn(CallbackState.VENDOR_RECIPES.value);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(userDao.readRecipePage(user)).thenReturn(1);
    when(dataAccessService.findAllVendorRecipes(leagueEntity))
        .thenReturn(java.util.List.of(new VendorRecipeEntity("Retry Recipe", 10.0, 3.0)));
    when(a8rService.getVendorRecipeDiagnostics("Retry League"))
        .thenReturn(Mono.error(new IllegalStateException("aggregator is not reachable")));
    callbackAnswerService.onClickVendorRecipes(callbackQuery);

    when(a8rService.getVendorRecipeDiagnostics("Retry League")).thenReturn(Mono.just(java.util.List.of(diagnostic)));
    EditMessageText actual = callbackAnswerService.onClickVendorRecipes(callbackQuery);

    assertThat(actual.getText()).contains("Orb of Retry x1");
  }

  @Test(description = "Bot should react on clicking button 'Divination Recipes'")
  void testUserInteractionInDivinationRecipesMenu() {
    LeagueEntity leagueEntity = mock(LeagueEntity.class);
    UpdateHandler handler = spy(new UpdateHandler(messageAnswerService, callbackAnswerService, userDao));
    TelegramFacade bot = spy(new TelegramFacade(handler, callbackCache, messageCache));
    String callbackQueryId = String.valueOf(faker.number().positive());
    DivinationRecipeService.DivinationRecipeProjection recipe = new DivinationRecipeService.DivinationRecipeProjection(
        "the_sephirot",
        "The Sephirot",
        11,
        "Divine Orb",
        10,
        149.0,
        170.0,
        1639.0,
        1700.0,
        61.0,
        3.72
    );

    when(leagueEntity.getName()).thenReturn("Mirage");
    when(callbackQuery.getData()).thenReturn(CallbackState.DIVINATION_RECIPES.value);
    when(callbackQuery.getId()).thenReturn(callbackQueryId);
    when(userDao.readLeague(user)).thenReturn(leagueEntity);
    when(divinationRecipeService.findProfitableRecipes(leagueEntity)).thenReturn(java.util.List.of(recipe));
    BotApiMethod<?> botApiMethod = bot.handleOnUpdate(update);

    EditMessageText expected = callbackAnswerService.onClickDivinationRecipes(callbackQuery);
    EditMessageText actual = (EditMessageText) botApiMethod;
    assertThat(botApiMethod.getMethod()).isEqualTo(EditMessageText.PATH);
    assertThat(actual.getText()).contains("The Sephirot");
    assertThat(actual.getText()).contains("Best Recipe");
    assertThat(actual).isEqualTo(expected);
  }
}
