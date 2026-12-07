package io.starter.dao;

import java.util.Objects;

import io.starter.constants.CurrencyDisplay;
import io.starter.constants.League;
import io.starter.entity.LeagueEntity;
import io.starter.entity.UserEntity;
import io.starter.repo.LeagueRepository;
import io.starter.repo.UserRepository;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.message.MaybeInaccessibleMessage;
import org.telegram.telegrambots.meta.api.objects.message.Message;

@Slf4j
@Service
public class UserDao {

  private final UserRepository userRepository;
  private final LeagueRepository leagueRepository;

  @Autowired
  public UserDao(UserRepository userRepository,
                 LeagueRepository leagueRepository) {
    this.userRepository = userRepository;
    this.leagueRepository = leagueRepository;
  }

  public void save(UserEntity userEntity) {
    userRepository.save(userEntity);
  }

  public void saveLastMessageId(User user,
                                Message message) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    entity.setLastMessageId(message.getMessageId());
    save(entity);
  }

  public void saveLastMessageId(User user,
                                MaybeInaccessibleMessage message) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    entity.setLastMessageId(message.getMessageId());
    save(entity);
  }

  public void saveLeague(User user,
                         League setting) {
    UserEntity userEntity = userRepository.findByUserId(user.getId());
    LeagueEntity leagueEntity = resolve(setting);
    if (Objects.isNull(leagueEntity)) {
      // no such league right now, as between two challenge leagues: the user keeps the current one
      return;
    }
    userEntity.setLeague(leagueEntity);
    save(userEntity);
  }

  /** Name of a selectable league from the loaded league list; null while it is not loaded. */
  public String readLeagueName(League league) {
    LeagueEntity leagueEntity = resolve(league);
    return leagueEntity == null ? null : leagueEntity.getName();
  }

  /** Which of the four choices the user's league is; null for any other league, such as an ended one. */
  public League readSelectedLeague(User user) {
    LeagueEntity selected = readLeague(user);
    if (selected == null || selected.getId() == null) {
      return null;
    }
    if (selected.getKind() != null) {
      return League.byKind(selected.getKind());
    }
    if (leagueRepository.existsByKindIsNotNull()) {
      return null;
    }
    for (League league : League.values()) {
      if (league.id == selected.getId()) {
        return league;
      }
    }
    return null;
  }

  /**
   * The league behind a choice: the one the aggregator marked. The fixed id is used only while
   * no league is marked at all, which is a database the aggregator has not updated yet.
   */
  private LeagueEntity resolve(League league) {
    if (leagueRepository.existsByKindIsNotNull()) {
      return leagueRepository.findFirstByKindOrderByIdDesc(league.kind);
    }
    return leagueRepository.findById(league.id);
  }

  public LeagueEntity readLeague(User user) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    return entity.getLeague();
  }

  public int readSkillPage(User user) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    return entity.getSkillPage();
  }

  public void saveSkillPage(User user, int page) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    entity.setSkillPage(page);
    save(entity);
  }

  public int readRecipePage(User user) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    return Objects.requireNonNullElse(entity.getRecipePage(), 1);
  }

  public void saveRecipePage(User user, int page) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    entity.setRecipePage(page);
    save(entity);
  }

  public CurrencyDisplay readCurrency(User user) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    if (entity == null || entity.getCurrencyDisplay() == null) {
      return CurrencyDisplay.CHAOS;
    }
    try {
      return CurrencyDisplay.valueOf(entity.getCurrencyDisplay());
    } catch (IllegalArgumentException e) {
      log.warn("Unknown stored currency display '{}' for user {}, using CHAOS",
          entity.getCurrencyDisplay(), user.getId(), e);
      return CurrencyDisplay.CHAOS;
    }
  }

  public void saveCurrency(User user, CurrencyDisplay currencyDisplay) {
    UserEntity entity = userRepository.findByUserId(user.getId());
    entity.setCurrencyDisplay(currencyDisplay.name());
    save(entity);
  }

  public void saveWhenNotExist(User user) {
    UserEntity userEntity = userRepository.findByUserId(user.getId());
    LeagueEntity leagueEntity = resolveDefaultLeague();
    if (Objects.isNull(userEntity)) {
      userEntity = new UserEntity();
      userEntity.setLeague(leagueEntity);
      userEntity.setUserId(user.getId());
      userEntity.setFirstName(user.getFirstName());
      userEntity.setUserName(Objects.requireNonNullElse(user.getUserName(), StringUtils.EMPTY));
      userEntity.setLastName(Objects.requireNonNullElse(user.getLastName(), StringUtils.EMPTY));
      userEntity.setSkillPage(1);
      userEntity.setRecipePage(1);
      userEntity.setCurrencyDisplay(CurrencyDisplay.CHAOS.name());
      save(userEntity);
    }
  }

  private LeagueEntity resolveDefaultLeague() {
    LeagueEntity leagueEntity = leagueRepository.findById(League.STANDARD.id);
    if (Objects.isNull(leagueEntity)) {
      leagueEntity = leagueRepository.findByName("Standard");
    }
    if (Objects.isNull(leagueEntity)) {
      leagueEntity = leagueRepository.findAll().stream().findFirst().orElse(null);
    }
    if (Objects.isNull(leagueEntity)) {
      throw new IllegalStateException("No leagues are present in DB, cannot initialize user");
    }
    return leagueEntity;
  }
}
