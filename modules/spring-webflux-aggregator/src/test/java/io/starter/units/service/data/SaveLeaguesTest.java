package io.starter.units.service.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.starter.entity.LeagueEntity;
import io.starter.entity.LeagueKind;
import io.starter.model.path_of_exile.League;
import io.starter.repo.LeaguesRepository;
import io.starter.repo.ProcessedSkillsRepository;
import io.starter.repo.RatesRepository;
import io.starter.repo.SkillsRepository;
import io.starter.repo.UniqueJewelsRepository;
import io.starter.repo.VendorRecipeRepository;
import io.starter.service.DataAccessService;

import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SaveLeaguesTest {

  private final List<LeagueEntity> stored = new ArrayList<>();
  private LeaguesRepository leaguesRepository;
  private DataAccessService service;

  @BeforeMethod
  void setUp() {
    stored.clear();
    leaguesRepository = mock(LeaguesRepository.class);
    when(leaguesRepository.findAll()).thenReturn(stored);
    when(leaguesRepository.findByName(anyString())).thenAnswer(call ->
        stored.stream().filter(league -> league.getName().equals(call.getArgument(0))).findFirst().orElse(null));
    when(leaguesRepository.saveAll(anyList())).thenAnswer(call -> {
      List<LeagueEntity> saved = call.getArgument(0);
      saved.stream().filter(league -> !stored.contains(league)).forEach(stored::add);
      return saved;
    });
    service = new DataAccessService(
        mock(ProcessedSkillsRepository.class), mock(SkillsRepository.class), mock(RatesRepository.class),
        mock(UniqueJewelsRepository.class), leaguesRepository, mock(VendorRecipeRepository.class));
  }

  @Test(description = "A new challenge league takes the mark over from the one that ended")
  void newLeagueTakesTheMarkOver() {
    stored.add(entity("Standard", LeagueKind.STANDARD));
    stored.add(entity("Covens", LeagueKind.LEAGUE));
    stored.add(entity("Hardcore Covens", LeagueKind.LEAGUE_HARDCORE));

    service.saveLeagues(List.of(
        league("Standard", "Standard", null),
        league("Mirage", "Mirage", true),
        league("Hardcore Mirage", "Mirage", true, "Hardcore")));

    assertThat(kindOf("Standard")).isEqualTo(LeagueKind.STANDARD);
    assertThat(kindOf("Mirage")).isEqualTo(LeagueKind.LEAGUE);
    assertThat(kindOf("Hardcore Mirage")).isEqualTo(LeagueKind.LEAGUE_HARDCORE);
    assertThat(kindOf("Covens")).isNull();
    assertThat(kindOf("Hardcore Covens")).isNull();
  }

  @Test(description = "A league list that could not be loaded leaves the marks as they are")
  void emptyListKeepsMarks() {
    stored.add(entity("Covens", LeagueKind.LEAGUE));

    service.saveLeagues(List.of());
    service.saveLeagues(null);

    assertThat(kindOf("Covens")).isEqualTo(LeagueKind.LEAGUE);
    verify(leaguesRepository, never()).saveAll(anyList());
  }

  @Test(description = "A list in a shape that marks nothing is not trusted: the marks stay")
  void listWithoutAnyKindKeepsMarks() {
    stored.add(entity("Standard", LeagueKind.STANDARD));
    stored.add(entity("Covens", LeagueKind.LEAGUE));

    service.saveLeagues(List.of(
        League.builder().id("Standard").build(),
        League.builder().id("Mirage").build()));

    assertThat(kindOf("Standard")).isEqualTo(LeagueKind.STANDARD);
    assertThat(kindOf("Covens")).isEqualTo(LeagueKind.LEAGUE);
    assertThat(kindOf("Mirage")).isNull();
  }

  private LeagueKind kindOf(String name) {
    return stored.stream().filter(league -> league.getName().equals(name)).findFirst().orElseThrow().getKind();
  }

  private static LeagueEntity entity(String name, LeagueKind kind) {
    LeagueEntity entity = new LeagueEntity();
    entity.setName(name);
    entity.setKind(kind);
    return entity;
  }

  private static League league(String id, String category, Boolean current, String... rules) {
    return League.builder()
        .id(id)
        .category(League.Category.builder().id(category).current(current).build())
        .rules(Arrays.stream(rules).map(rule -> League.Rule.builder().id(rule).build()).toList())
        .build();
  }
}
