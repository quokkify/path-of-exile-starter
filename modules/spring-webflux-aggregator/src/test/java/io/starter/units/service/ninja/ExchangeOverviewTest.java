package io.starter.units.service.ninja;

import java.util.List;

import io.starter.model.ninja.Currency;
import io.starter.model.ninja.ExchangeOverview;

import org.testng.annotations.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

public class ExchangeOverviewTest {

  private static final String CHAOS = "chaos";

  @Test
  void joinsPricesWithItemNames() {
    ExchangeOverview overview = overview(CHAOS,
        List.of(line("divine", 901.5), line("exalted", 6.49)),
        List.of(item("divine", "Divine Orb"), item("exalted", "Exalted Orb")));

    assertThat(overview.toCurrencies()).containsExactly(
        new Currency("Divine Orb", 901.5),
        new Currency("Exalted Orb", 6.49));
  }

  @Test
  void skipsPricesWithoutItemName() {
    ExchangeOverview overview = overview(CHAOS,
        List.of(line("divine", 901.5), line("unknown", 3)),
        List.of(item("divine", "Divine Orb")));

    assertThat(overview.toCurrencies()).containsExactly(new Currency("Divine Orb", 901.5));
  }

  @Test
  void pricesInAnotherPrimaryCurrencyAreNotTakenAsChaos() {
    ExchangeOverview overview = overview("divine",
        List.of(line("chaos", 0.0011)),
        List.of(item("chaos", "Chaos Orb")));

    assertThat(overview.toCurrencies()).isEmpty();
  }

  @Test
  void missingSectionsGiveNoPrices() {
    assertThat(new ExchangeOverview().toCurrencies()).isEmpty();
    assertThat(overview(CHAOS, null, null).toCurrencies()).isEmpty();
  }

  @Test
  void readsPoeNinjaExchangeResponse() {
    String json = """
        {"core":{"items":[{"id":"chaos","name":"Chaos Orb"}],"rates":{"divine":0.001109},
                 "primary":"chaos","secondary":"divine"},
         "lines":[{"id":"divine","primaryValue":901.5,"volumePrimaryValue":72274,"maxVolumeCurrency":"chaos",
                   "sparkline":{"totalChange":11.75,"data":[0,null]}}],
         "items":[{"id":"divine","name":"Divine Orb","image":"/gen/x.png","category":"Currency",
                   "detailsId":"divine-orb"}]}
        """;

    ExchangeOverview overview = JsonMapper.builder().build().readValue(json, ExchangeOverview.class);

    assertThat(overview.toCurrencies()).containsExactly(new Currency("Divine Orb", 901.5));
  }

  private static ExchangeOverview overview(String primary, List<ExchangeOverview.Line> lines,
                                           List<ExchangeOverview.Item> items) {
    return new ExchangeOverview(new ExchangeOverview.Core(primary), lines, items);
  }

  private static ExchangeOverview.Line line(String id, double primaryValue) {
    return new ExchangeOverview.Line(id, primaryValue);
  }

  private static ExchangeOverview.Item item(String id, String name) {
    return new ExchangeOverview.Item(id, name);
  }
}
