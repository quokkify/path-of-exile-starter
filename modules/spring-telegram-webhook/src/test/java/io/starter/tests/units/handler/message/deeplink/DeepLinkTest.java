package io.starter.tests.units.handler.message.deeplink;

import java.util.List;
import java.util.stream.IntStream;

import io.starter.cache.state.CallbackState;
import io.starter.cache.state.MessageState;
import io.starter.constants.Constants;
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

import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class DeepLinkTest {

  private static final long CHAT_ID = 42L;

  private DataAccessService dataAccessService;
  private DivinationRecipeService divinationRecipeService;
  private Message message;
  private LeagueEntity league;
  private UpdateHandler handler;

  @BeforeMethod
  void setUp() {
    dataAccessService = mock(DataAccessService.class);
    divinationRecipeService = mock(DivinationRecipeService.class);
    UserDao userDao = mock(UserDao.class);
    SettingsService settingsService = mock(SettingsService.class);
    message = mock(Message.class);
    User user = mock(User.class);
    league = new LeagueEntity();
    league.setName("Covens");

    when(message.getFrom()).thenReturn(user);
    when(message.getChatId()).thenReturn(CHAT_ID);
    when(message.isUserMessage()).thenReturn(true);
    when(user.getFirstName()).thenReturn("Tester");
    when(userDao.readLeague(user)).thenReturn(league);
    when(userDao.readSkillPage(user)).thenReturn(1);

    handler = new UpdateHandler(
        new MessageAnswerService(settingsService, userDao, dataAccessService),
        new CallbackAnswerService(
            dataAccessService, divinationRecipeService, userDao, settingsService, mock(A8rService.class)),
        userDao);
  }

  @Test(description = "/start skills opens Skills at once, with the buttons of the section")
  void startSkillsOpensSkills() {
    when(dataAccessService.findAllSkills(league)).thenReturn(IntStream.range(0, 20)
        .mapToObj(i -> Skill.builder().name("skill-" + i).chaosEquivalentProfit(10 + i).build())
        .toList());

    SendMessage actual = send("/start skills");

    assertThat(actual.getChatId()).isEqualTo(String.valueOf(CHAT_ID));
    assertThat(actual.getText()).contains("Covens", "skill-0");
    assertThat(callbackData(actual)).contains(
        CallbackState.SKILLS_NEXT.value, CallbackState.REFRESH_SKILLS.value, CallbackState.BACK_TO_SECTIONS.value);
  }

  @Test(description = "/start vendor opens Vendor Recipes; the payload case does not matter")
  void startVendorOpensVendorRecipes() {
    when(dataAccessService.findAllVendorRecipes(league)).thenReturn(List.of());

    SendMessage actual = send("/start VENDOR");

    assertThat(actual.getText()).isEqualTo("Vendor recipes are not available for league 'Covens'.");
    assertThat(callbackData(actual)).containsExactly(
        CallbackState.BACK_TO_SECTIONS.value, CallbackState.REFRESH_VENDOR_RECIPES.value);
  }

  @Test(description = "/start divination opens Divination Recipes")
  void startDivinationOpensDivinationRecipes() {
    when(divinationRecipeService.findProfitableRecipes(league)).thenReturn(List.of());

    SendMessage actual = send("/start@some_bot divination");

    assertThat(callbackData(actual)).containsExactly(
        CallbackState.BACK_TO_SECTIONS.value, CallbackState.REFRESH_DIVINATION_RECIPES.value);
  }

  @DataProvider
  Object[][] notSections() {
    return new Object[][] {{"/start"}, {"/start hello"}, {"/start skills now"}, {"/start settings"}};
  }

  @Test(description = "Any other /start greets as before", dataProvider = "notSections")
  void otherPayloadsGreet(String text) {
    SendMessage actual = send(text);

    assertThat(actual.getText()).contains("Greetings, Exile Tester");
    assertThat(actual.getText()).doesNotContain(Constants.General.QUESTION);
  }

  private SendMessage send(String text) {
    when(message.getText()).thenReturn(text);
    return (SendMessage) handler.handleOnUpdate(message, MessageState.byText(text));
  }

  private static List<String> callbackData(SendMessage message) {
    InlineKeyboardMarkup keyboard = (InlineKeyboardMarkup) message.getReplyMarkup();
    return keyboard.getKeyboard().stream().flatMap(List::stream)
        .map(InlineKeyboardButton::getCallbackData).filter(data -> !data.isEmpty()).toList();
  }
}
