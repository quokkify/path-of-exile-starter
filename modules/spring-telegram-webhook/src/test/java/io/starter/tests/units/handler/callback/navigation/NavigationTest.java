package io.starter.tests.units.handler.callback.navigation;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.starter.cache.state.CallbackState;
import io.starter.dao.UserDao;
import io.starter.entity.LeagueEntity;
import io.starter.handler.UpdateHandler;
import io.starter.model.aggregator.Skill;
import io.starter.service.A8rService;
import io.starter.service.CallbackAnswerService;
import io.starter.service.DataAccessService;
import io.starter.service.DivinationRecipeService;
import io.starter.service.MessageAnswerService;
import io.starter.service.SettingsService;

import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.CallbackQuery;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.MaybeInaccessibleMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class NavigationTest {

  private static final String LEAGUE = "Covens";
  private static final int MESSAGE_ID = 77;
  private static final long CHAT_ID = 42L;

  private DataAccessService dataAccessService;
  private DivinationRecipeService divinationRecipeService;
  private UserDao userDao;
  private CallbackQuery callbackQuery;
  private LeagueEntity league;
  private UpdateHandler handler;

  @BeforeMethod
  void setUp() {
    dataAccessService = mock(DataAccessService.class);
    divinationRecipeService = mock(DivinationRecipeService.class);
    userDao = mock(UserDao.class);
    SettingsService settingsService = mock(SettingsService.class);
    callbackQuery = mock(CallbackQuery.class);
    User user = mock(User.class);
    MaybeInaccessibleMessage message = mock(MaybeInaccessibleMessage.class);
    league = new LeagueEntity();
    league.setName(LEAGUE);

    when(callbackQuery.getFrom()).thenReturn(user);
    when(callbackQuery.getMessage()).thenReturn(message);
    when(message.getChatId()).thenReturn(CHAT_ID);
    when(message.getMessageId()).thenReturn(MESSAGE_ID);
    when(userDao.readLeague(user)).thenReturn(league);
    when(userDao.readSkillPage(user)).thenReturn(1);

    handler = new UpdateHandler(
        new MessageAnswerService(settingsService, userDao, dataAccessService),
        new CallbackAnswerService(
            dataAccessService, divinationRecipeService, userDao, settingsService, mock(A8rService.class)),
        userDao);
  }

  @Test(description = "Skills without prices say so instead of drawing an empty table")
  void skillsWithoutDataShowText() {
    when(dataAccessService.findAllSkills(league)).thenReturn(List.of());

    EditMessageText actual = click(CallbackState.SKILLS);

    assertThat(actual.getText()).isEqualTo("No skill prices for league 'Covens' yet. Try again later.");
    assertThat(callbackData(actual)).doesNotContain(
        CallbackState.SKILLS_PREVIOUS.value, CallbackState.SKILLS_NEXT.value, CallbackState.CURRENT.value);
    assertThat(callbackData(actual)).contains(
        CallbackState.REFRESH_SKILLS.value, CallbackState.BACK_TO_SECTIONS.value);
  }

  @Test(description = "Markdown characters of a league name do not break the empty Skills text")
  void emptySkillsTextEscapesLeagueName() {
    league.setName("SSF_Covens");
    when(dataAccessService.findAllSkills(league)).thenReturn(List.of());

    assertThat(click(CallbackState.SKILLS).getText())
        .isEqualTo("No skill prices for league 'SSF\\_Covens' yet. Try again later.");
  }

  @Test(description = "A single page of skills has no arrows and no page counter")
  void singleSkillsPageHasNoPagination() {
    when(dataAccessService.findAllSkills(league)).thenReturn(skills(3));

    EditMessageText actual = click(CallbackState.SKILLS);

    assertThat(actual.getText()).contains("skill-0", "skill-2");
    assertThat(callbackData(actual)).doesNotContain(
        CallbackState.SKILLS_PREVIOUS.value, CallbackState.SKILLS_NEXT.value, CallbackState.CURRENT.value);
  }

  @Test(description = "Several pages of skills keep arrows and the page counter")
  void severalSkillsPagesKeepPagination() {
    when(dataAccessService.findAllSkills(league)).thenReturn(skills(20));

    EditMessageText actual = click(CallbackState.SKILLS);

    assertThat(callbackData(actual)).contains(
        CallbackState.SKILLS_PREVIOUS.value, CallbackState.CURRENT.value, CallbackState.SKILLS_NEXT.value,
        CallbackState.REFRESH_SKILLS.value, CallbackState.BACK_TO_SECTIONS.value);
    assertThat(buttonTexts(actual)).contains("1/2");
  }

  @Test(description = "Vendor recipes without data offer Back and no page counter")
  void emptyVendorRecipesOfferBack() {
    when(dataAccessService.findAllVendorRecipes(league)).thenReturn(List.of());

    EditMessageText actual = click(CallbackState.VENDOR_RECIPES);

    assertThat(callbackData(actual)).containsExactly(
        CallbackState.BACK_TO_SECTIONS.value, CallbackState.REFRESH_VENDOR_RECIPES.value);
  }

  @Test(description = "Divination recipes offer Back")
  void divinationRecipesOfferBack() {
    when(divinationRecipeService.findProfitableRecipes(league)).thenReturn(List.of());

    EditMessageText actual = click(CallbackState.DIVINATION_RECIPES);

    assertThat(callbackData(actual)).containsExactly(
        CallbackState.BACK_TO_SECTIONS.value, CallbackState.REFRESH_DIVINATION_RECIPES.value);
  }

  @Test(description = "Back turns the same message into the section choice")
  void backReturnsToSectionChoice() {
    EditMessageText actual = click(CallbackState.BACK_TO_SECTIONS);

    assertThat(actual.getMessageId()).isEqualTo(MESSAGE_ID);
    assertThat(actual.getChatId()).isEqualTo(String.valueOf(CHAT_ID));
    assertThat(actual.getText()).isEqualTo("What would you like to see?");
    assertThat(callbackData(actual)).containsExactly(
        CallbackState.SKILLS.value, CallbackState.VENDOR_RECIPES.value, CallbackState.DIVINATION_RECIPES.value);
  }

  @Test(description = "Back fits the 64 bytes Telegram allows for callback data")
  void backCallbackDataFitsTelegramLimit() {
    assertThat(CallbackState.BACK_TO_SECTIONS.value.getBytes(StandardCharsets.UTF_8))
        .hasSizeLessThanOrEqualTo(64);
  }

  private EditMessageText click(CallbackState state) {
    when(callbackQuery.getData()).thenReturn(state.value);
    return (EditMessageText) handler.handleOnUpdate(callbackQuery, state);
  }

  private static List<Skill> skills(int count) {
    return IntStream.range(0, count)
        .mapToObj(i -> Skill.builder().name("skill-" + i).chaosEquivalentProfit(10 + i).build())
        .toList();
  }

  private static List<String> callbackData(EditMessageText message) {
    return buttons(message).map(InlineKeyboardButton::getCallbackData).filter(data -> !data.isEmpty()).toList();
  }

  private static List<String> buttonTexts(EditMessageText message) {
    return buttons(message).map(InlineKeyboardButton::getText).toList();
  }

  private static Stream<InlineKeyboardButton> buttons(EditMessageText message) {
    InlineKeyboardMarkup keyboard = message.getReplyMarkup();
    return keyboard.getKeyboard().stream().flatMap(List::stream);
  }
}
