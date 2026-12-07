package io.starter.tests.units.dao;

import io.starter.constants.CurrencyDisplay;
import io.starter.constants.League;
import io.starter.dao.UserDao;
import io.starter.entity.LeagueEntity;
import io.starter.entity.LeagueKind;
import io.starter.entity.UserEntity;
import io.starter.repo.LeagueRepository;
import io.starter.repo.UserRepository;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.telegram.telegrambots.meta.api.objects.User;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Epic("Telegram Webhook")
@Feature("User settings")
public class UserDaoTest {

  private static final long USER_ID = 42L;

  private CurrencyDisplay readCurrencyWithStoredValue(String stored) {
    UserRepository userRepository = mock(UserRepository.class);
    UserEntity entity = new UserEntity();
    entity.setCurrencyDisplay(stored);
    when(userRepository.findByUserId(USER_ID)).thenReturn(entity);
    User user = User.builder().id(USER_ID).firstName("t").isBot(false).build();
    return new UserDao(userRepository, mock(LeagueRepository.class)).readCurrency(user);
  }

  @Test(description = "Regression guard: an invalid stored currency falls back to CHAOS instead of failing")
  void invalidStoredCurrencyFallsBackToChaos() {
    assertThat(readCurrencyWithStoredValue("NOT_A_CURRENCY")).isEqualTo(CurrencyDisplay.CHAOS);
  }

  @Test(description = "A valid stored currency is returned")
  void validStoredCurrencyIsReturned() {
    assertThat(readCurrencyWithStoredValue("DIVINE")).isEqualTo(CurrencyDisplay.DIVINE);
  }

  @Test(description = "The name of a selectable league comes from the loaded league list")
  void leagueNameIsReadFromLoadedLeagues() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    LeagueEntity covens = new LeagueEntity();
    covens.setName("Covens");
    when(leagueRepository.findById(League.LEAGUE.id)).thenReturn(covens);
    UserDao dao = new UserDao(mock(UserRepository.class), leagueRepository);

    assertThat(dao.readLeagueName(League.LEAGUE)).isEqualTo("Covens");
    assertThat(dao.readLeagueName(League.LEAGUE_HARDCORE)).isNull();
  }

  @Test(description = "The league marked by the aggregator wins over the fixed id, so a new league is picked up")
  void markedLeagueWinsOverFixedId() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    when(leagueRepository.existsByKindIsNotNull()).thenReturn(true);
    when(leagueRepository.findById(League.LEAGUE.id)).thenReturn(league(League.LEAGUE.id, "Covens"));
    when(leagueRepository.findFirstByKindOrderByIdDesc(LeagueKind.LEAGUE)).thenReturn(league(17L, "Mirage"));
    UserDao dao = new UserDao(mock(UserRepository.class), leagueRepository);

    assertThat(dao.readLeagueName(League.LEAGUE)).isEqualTo("Mirage");
    // marks exist but none for this choice: the old id is not trusted any more
    assertThat(dao.readLeagueName(League.LEAGUE_HARDCORE)).isNull();
  }

  @Test(description = "Choosing the league stores the marked one")
  void savesMarkedLeague() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    UserRepository userRepository = mock(UserRepository.class);
    UserEntity entity = new UserEntity();
    LeagueEntity mirage = league(17L, "Mirage");
    when(userRepository.findByUserId(USER_ID)).thenReturn(entity);
    when(leagueRepository.existsByKindIsNotNull()).thenReturn(true);
    when(leagueRepository.findFirstByKindOrderByIdDesc(LeagueKind.LEAGUE)).thenReturn(mirage);
    User user = User.builder().id(USER_ID).firstName("t").isBot(false).build();

    new UserDao(userRepository, leagueRepository).saveLeague(user, League.LEAGUE);

    assertThat(entity.getLeague()).isSameAs(mirage);
  }

  @Test(description = "Between two challenge leagues the choice has no league: the user keeps the current one")
  void unresolvedChoiceKeepsUsersLeague() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    UserRepository userRepository = mock(UserRepository.class);
    UserEntity entity = new UserEntity();
    LeagueEntity hardcore = league(League.HARDCORE.id, "Hardcore");
    entity.setLeague(hardcore);
    when(userRepository.findByUserId(USER_ID)).thenReturn(entity);
    when(leagueRepository.existsByKindIsNotNull()).thenReturn(true);
    when(leagueRepository.findById(League.STANDARD.id)).thenReturn(league(League.STANDARD.id, "Standard"));
    User user = User.builder().id(USER_ID).firstName("t").isBot(false).build();

    new UserDao(userRepository, leagueRepository).saveLeague(user, League.LEAGUE);

    assertThat(entity.getLeague()).isSameAs(hardcore);
  }

  @Test(description = "The selected choice is the one whose league the user has; an ended league is none of them")
  void selectedLeagueFollowsMarks() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    UserRepository userRepository = mock(UserRepository.class);
    UserEntity entity = new UserEntity();
    when(userRepository.findByUserId(USER_ID)).thenReturn(entity);
    when(leagueRepository.existsByKindIsNotNull()).thenReturn(true);
    when(leagueRepository.findFirstByKindOrderByIdDesc(LeagueKind.LEAGUE)).thenReturn(league(17L, "Mirage"));
    User user = User.builder().id(USER_ID).firstName("t").isBot(false).build();
    UserDao dao = new UserDao(userRepository, leagueRepository);

    LeagueEntity mirage = league(17L, "Mirage");
    mirage.setKind(LeagueKind.LEAGUE);
    entity.setLeague(mirage);
    assertThat(dao.readSelectedLeague(user)).isEqualTo(League.LEAGUE);

    entity.setLeague(league(League.LEAGUE.id, "Covens"));
    assertThat(dao.readSelectedLeague(user)).isNull();
  }

  @Test(description = "Before the aggregator has marked any league the fixed ids still work")
  void selectedLeagueFallsBackToFixedIds() {
    LeagueRepository leagueRepository = mock(LeagueRepository.class);
    UserRepository userRepository = mock(UserRepository.class);
    UserEntity entity = new UserEntity();
    entity.setLeague(league(League.HARDCORE.id, "Hardcore"));
    when(userRepository.findByUserId(USER_ID)).thenReturn(entity);
    when(leagueRepository.findById(League.HARDCORE.id)).thenReturn(league(League.HARDCORE.id, "Hardcore"));
    User user = User.builder().id(USER_ID).firstName("t").isBot(false).build();

    assertThat(new UserDao(userRepository, leagueRepository).readSelectedLeague(user)).isEqualTo(League.HARDCORE);
  }

  private static LeagueEntity league(long id, String name) {
    LeagueEntity entity = new LeagueEntity();
    entity.setId(id);
    entity.setName(name);
    return entity;
  }
}
