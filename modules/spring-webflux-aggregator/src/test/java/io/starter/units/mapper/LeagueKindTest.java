package io.starter.units.mapper;

import java.util.Arrays;
import java.util.List;

import io.starter.entity.LeagueKind;
import io.starter.mapper.LeagueEntityMapper;
import io.starter.model.path_of_exile.League;

import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class LeagueKindTest {

  private static final String HARDCORE = "Hardcore";
  private static final String SSF = "NoParties";
  private static final String RUTHLESS = "HardMode";

  // the shape of the game's league list: permanent leagues, then the running challenge league
  @DataProvider
  Object[][] leagues() {
    return new Object[][] {
        {league("Standard", "Standard", null), LeagueKind.STANDARD},
        {league("Hardcore", "Standard", null, HARDCORE), LeagueKind.HARDCORE},
        {league("Solo Self-Found", "Standard", null, SSF), null},
        {league("Hardcore SSF", "Standard", null, HARDCORE, SSF), null},
        {league("Ruthless", "Standard", null, RUTHLESS), null},
        {league("Covens", "Coven", true), LeagueKind.LEAGUE},
        {league("Hardcore Covens", "Coven", true, HARDCORE), LeagueKind.LEAGUE_HARDCORE},
        {league("SSF Covens", "Coven", true, SSF), null},
        {league("HC SSF Covens", "Coven", true, HARDCORE, SSF), null},
        {league("HC Ruthless Covens", "Coven", true, HARDCORE, RUTHLESS), null},
        {league("Some Event", "Event", null), null},
        {league("Old League", "Old", false), null},
        {League.builder().id("No category").build(), null},
        {League.builder().id("Null rule").category(League.Category.builder().id("Standard").build())
            .rules(Arrays.asList((League.Rule) null, new League.Rule())).build(), null},
    };
  }

  @Test(dataProvider = "leagues")
  void kindComesFromCategoryAndRules(League league, LeagueKind expected) {
    assertThat(LeagueEntityMapper.kindOf(league)).isEqualTo(expected);
  }

  private static League league(String id, String category, Boolean current, String... rules) {
    List<League.Rule> ruleList = Arrays.stream(rules).map(rule -> League.Rule.builder().id(rule).build()).toList();
    return League.builder()
        .id(id)
        .category(League.Category.builder().id(category).current(current).build())
        .rules(ruleList)
        .build();
  }
}
