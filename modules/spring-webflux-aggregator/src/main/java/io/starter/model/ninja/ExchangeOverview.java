package io.starter.model.ninja;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response of the poe.ninja exchange overview: prices are in {@code lines}, item names in {@code items},
 * joined by id. Prices are expressed in the {@code core.primary} currency.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class ExchangeOverview {

  private static final String CHAOS = "chaos";

  @JsonProperty("core")
  private Core core;
  @JsonProperty("lines")
  private List<Line> lines;
  @JsonProperty("items")
  private List<Item> items;

  /**
   * Named chaos prices. Empty when the response is not priced in chaos, so another currency is never
   * taken for chaos.
   */
  public List<Currency> toCurrencies() {
    if (core == null || !CHAOS.equals(core.getPrimary()) || lines == null || items == null) {
      return List.of();
    }
    Map<String, String> names = items.stream()
        .filter(item -> item.getId() != null && item.getName() != null)
        .collect(Collectors.toMap(Item::getId, Item::getName, (first, second) -> first));
    return lines.stream()
        .map(line -> {
          String name = names.get(line.getId());
          return name == null ? null : new Currency(name, line.getPrimaryValue());
        })
        .filter(Objects::nonNull)
        .toList();
  }

  @Data
  @AllArgsConstructor
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Core {
    @JsonProperty("primary")
    private String primary;
  }

  @Data
  @AllArgsConstructor
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Line {
    @JsonProperty("id")
    private String id;
    @JsonProperty("primaryValue")
    private double primaryValue;
  }

  @Data
  @AllArgsConstructor
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Item {
    @JsonProperty("id")
    private String id;
    @JsonProperty("name")
    private String name;
  }
}
