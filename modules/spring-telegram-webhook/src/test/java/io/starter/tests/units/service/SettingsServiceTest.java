package io.starter.tests.units.service;

import java.util.List;

import io.starter.cache.state.CallbackState;
import io.starter.constants.CurrencyDisplay;
import io.starter.constants.League;
import io.starter.dao.UserDao;
import io.starter.entity.LeagueEntity;
import io.starter.service.SettingsService;

import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class SettingsServiceTest {

  private UserDao userDao;
  private User user;
  private SettingsService service;

  @BeforeMethod
  void setUp() {
    userDao = mock(UserDao.class);
    user = mock(User.class);
    service = new SettingsService(userDao);
    LeagueEntity selected = new LeagueEntity();
    selected.setId(League.LEAGUE.id);
    when(userDao.readLeague(user)).thenReturn(selected);
    when(userDao.readCurrency(user)).thenReturn(CurrencyDisplay.CHAOS);
  }

  @Test(description = "Settings name the current temporary league instead of the word League")
  void showsCurrentLeagueNames() {
    when(userDao.readLeagueName(League.LEAGUE)).thenReturn("Covens");
    when(userDao.readLeagueName(League.LEAGUE_HARDCORE)).thenReturn("Hardcore Covens");

    assertThat(service.generateInlineMessage(user))
        .contains("➡️ Standard \n", "➡️ Covens ⭐\n", "➡️ Hardcore \n", "➡️ Hardcore Covens \n")
        .doesNotContain("League Hardcore");
    assertThat(buttons()).extracting(InlineKeyboardButton::getText)
        .containsExactly("Standard", "Covens", "Hardcore", "Hardcore Covens", "Chaos Orbs", "Divine Orbs");
    assertThat(buttons()).extracting(InlineKeyboardButton::getCallbackData).containsExactly(
        CallbackState.SETTING_STANDARD.value, CallbackState.SETTING_LEAGUE.value,
        CallbackState.SETTING_HARDCORE.value, CallbackState.SETTING_LEAGUE_HARDCORE.value,
        CallbackState.SETTING_CURRENCY_CHAOS.value, CallbackState.SETTING_CURRENCY_DIVINE.value);
  }

  @Test(description = "Without a loaded league name the generic words stay")
  void fallsBackToGenericNames() {
    when(userDao.readLeagueName(League.LEAGUE)).thenReturn(null);
    when(userDao.readLeagueName(League.LEAGUE_HARDCORE)).thenReturn("  ");

    assertThat(service.generateInlineMessage(user)).contains("➡️ League ⭐\n", "➡️ League Hardcore \n");
    assertThat(buttons()).extracting(InlineKeyboardButton::getText).contains("League", "League Hardcore");
  }

  @Test(description = "Markdown characters of a league name stay text and do not break the message")
  void escapesMarkdownInLeagueName() {
    when(userDao.readLeagueName(League.LEAGUE)).thenReturn("SSF_R*Covens");

    assertThat(service.generateInlineMessage(user)).contains("➡️ SSF\\_R\\*Covens ⭐\n");
    assertThat(buttons()).extracting(InlineKeyboardButton::getText).contains("SSF_R*Covens");
  }

  @Test(description = "A league outside the four choices is shown without a selected league")
  void unknownLeagueHasNoSelectedLeague() {
    LeagueEntity other = new LeagueEntity();
    other.setId(3L);
    when(userDao.readLeague(user)).thenReturn(other);

    assertThat(service.generateInlineMessage(user)).containsOnlyOnce("⭐\n").contains("Chaos Orbs ⭐");
  }

  private List<InlineKeyboardButton> buttons() {
    return service.generateKeyboard().getKeyboard().stream().flatMap(List::stream).toList();
  }
}
