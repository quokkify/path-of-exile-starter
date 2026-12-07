package io.starter.mapper;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.starter.entity.LeagueEntity;
import io.starter.entity.LeagueKind;
import io.starter.model.path_of_exile.League;
import io.starter.service.DataAccessService;

import org.springframework.stereotype.Service;

@Service
public class LeagueEntityMapper implements Function<List<League>, List<LeagueEntity>> {

  private static final String PERMANENT_CATEGORY = "Standard";
  private static final String HARDCORE_RULE = "Hardcore";

  private final DataAccessService dataAccessService;

  public LeagueEntityMapper(DataAccessService dataAccessService) {
    this.dataAccessService = dataAccessService;
  }

  /** Which of the selectable leagues this one is, or null when a user cannot choose it. */
  public static LeagueKind kindOf(League league) {
    League.Category category = league.getCategory();
    if (category == null) {
      return null;
    }
    Set<String> rules = league.getRules() == null
        ? Set.of()
        : league.getRules().stream()
            .map(rule -> rule == null ? null : rule.getId())
            .collect(Collectors.toSet());
    boolean plain = rules.isEmpty();
    boolean hardcore = rules.equals(Set.of(HARDCORE_RULE));
    if (Boolean.TRUE.equals(category.getCurrent())) {
      return plain ? LeagueKind.LEAGUE : hardcore ? LeagueKind.LEAGUE_HARDCORE : null;
    }
    if (PERMANENT_CATEGORY.equals(category.getId())) {
      return plain ? LeagueKind.STANDARD : hardcore ? LeagueKind.HARDCORE : null;
    }
    return null;
  }

  @Override
  public List<LeagueEntity> apply(List<League> data) {
    if (data == null || data.isEmpty()) {
      return List.of();
    }
    return data.stream()
        .map(league -> {
          LeagueEntity leagueEntity = Optional
              .ofNullable(dataAccessService.findLeagueByName(league.getId()))
              .orElseGet(LeagueEntity::new);
          leagueEntity.setName(league.getId());
          return leagueEntity;
        })
        .toList();
  }
}
