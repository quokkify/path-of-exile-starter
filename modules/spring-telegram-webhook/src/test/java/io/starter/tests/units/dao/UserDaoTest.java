package io.starter.tests.units.dao;

import io.starter.constants.CurrencyDisplay;
import io.starter.dao.UserDao;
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
}
