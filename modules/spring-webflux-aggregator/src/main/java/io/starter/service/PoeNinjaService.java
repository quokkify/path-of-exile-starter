package io.starter.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import io.starter.client.AbstractWebClientService;
import io.starter.config.NinjaConfiguration;
import io.starter.model.ninja.Currency;
import io.starter.model.ninja.ExchangeOverview;
import io.starter.model.ninja.Lines;
import io.starter.model.ninja.Skill;
import io.starter.model.ninja.UniqueJewel;
import io.starter.type.SkillTypeReference;
import io.starter.type.TypeRefFactory;
import io.starter.type.UniqueJewelTypeReference;

import lombok.extern.log4j.Log4j2;
import org.aeonbits.owner.ConfigFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

@Service
@Log4j2
public class PoeNinjaService extends AbstractWebClientService {

  private static final NinjaConfiguration CONFIG =
      ConfigFactory.create(NinjaConfiguration.class, System.getProperties());

  private static final String ITEMS = "/poe1/api/economy/stash/current/item/overview";
  private static final String EXCHANGE = "/poe1/api/economy/exchange/current/overview";
  private static final String CURRENCY = "Currency";
  // poe.ninja serves these types only from the exchange overview, in a different response shape
  private static final Set<String> EXCHANGE_TYPES = Set.of(CURRENCY, "DivinationCard");

  public PoeNinjaService(JsonMapper jsonMapper) {
    super(
        jsonMapper,
        CONFIG.useMockServerAsProxy(),
        CONFIG.useMockServerAsFallback(),
        CONFIG.baseUrl(),
        CONFIG.realUrl()
    );
  }

  public Mono<ResponseEntity<Lines<Skill>>> getSkills(String league) {
    return fetch(ITEMS, league, "SkillGem", SkillTypeReference::new);
  }

  public Mono<ResponseEntity<Lines<UniqueJewel>>> getUniqueJewels(String league) {
    return getUniqueItems(league, "UniqueJewel");
  }

  public Mono<ResponseEntity<Lines<UniqueJewel>>> getUniqueItems(String league, String type) {
    if (EXCHANGE_TYPES.contains(type)) {
      return fetchExchange(league, type, currency -> UniqueJewel.builder()
          .name(currency.getName())
          .chaosEquivalent(currency.getChaosEquivalent())
          .build());
    }
    return fetch(ITEMS, league, type, UniqueJewelTypeReference::new);
  }

  public Mono<ResponseEntity<Lines<Currency>>> getRates(String league) {
    return fetchExchange(league, CURRENCY, Function.identity());
  }

  public static String pathFor(String type) {
    return EXCHANGE_TYPES.contains(type) ? EXCHANGE : ITEMS;
  }

  private <T> Mono<ResponseEntity<Lines<T>>> fetchExchange(String league, String type, Function<Currency, T> mapper) {
    return get(EXCHANGE, Map.of("league", league, "type", type), new ParameterizedTypeReference<ExchangeOverview>() {
    })
        .map(response -> {
          ExchangeOverview overview = response.getBody();
          List<T> lines = overview == null
              ? List.of()
              : overview.toCurrencies().stream().map(mapper).toList();
          return ResponseEntity.status(response.getStatusCode()).body(new Lines<>(lines));
        })
        .onErrorResume(error -> emptyLines(EXCHANGE, league, type, error));
  }

  private <T> Mono<ResponseEntity<Lines<T>>> fetch(
      String path,
      String league,
      String type,
      TypeRefFactory<T> typeRefFactory
  ) {
    return get(path, Map.of("league", league, "type", type), typeRefFactory.get())
        .onErrorResume(error -> emptyLines(path, league, type, error));
  }

  private <T> Mono<ResponseEntity<Lines<T>>> emptyLines(String path, String league, String type, Throwable error) {
    log.warn(
        "Unable to load Poe Ninja data (path='{}', league='{}', type='{}'). Returning empty lines.",
        path,
        league,
        type,
        error
    );
    return Mono.just(ResponseEntity.ok(new Lines<>(List.of())));
  }
}
