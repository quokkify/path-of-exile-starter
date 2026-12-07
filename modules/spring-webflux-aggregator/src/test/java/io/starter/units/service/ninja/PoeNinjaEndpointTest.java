package io.starter.units.service.ninja;

import io.starter.service.PoeNinjaService;

import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class PoeNinjaEndpointTest {

  @Test
  void currenciesAndDivinationCardsComeFromTheExchangeOverview() {
    assertThat(PoeNinjaService.pathFor("Currency")).isEqualTo("/poe1/api/economy/exchange/current/overview");
    assertThat(PoeNinjaService.pathFor("DivinationCard")).isEqualTo("/poe1/api/economy/exchange/current/overview");
  }

  @Test
  void gemsAndUniquesComeFromTheItemOverview() {
    assertThat(PoeNinjaService.pathFor("SkillGem")).isEqualTo("/poe1/api/economy/stash/current/item/overview");
    assertThat(PoeNinjaService.pathFor("UniqueJewel")).isEqualTo("/poe1/api/economy/stash/current/item/overview");
    assertThat(PoeNinjaService.pathFor("UniqueMap")).isEqualTo("/poe1/api/economy/stash/current/item/overview");
  }
}
