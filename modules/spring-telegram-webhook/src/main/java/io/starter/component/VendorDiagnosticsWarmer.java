package io.starter.component;

import java.util.List;

import io.starter.entity.LeagueEntity;
import io.starter.repo.LeagueRepository;
import io.starter.service.CallbackAnswerService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Loads vendor recipe details at start-up, so the first opening of Vendor Recipes already shows ingredients.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class VendorDiagnosticsWarmer implements ApplicationRunner {

  private final LeagueRepository leagueRepository;
  private final CallbackAnswerService callbackAnswerService;

  @Override
  public void run(ApplicationArguments args) {
    try {
      List<String> leagueNames = leagueRepository.findAll().stream().map(LeagueEntity::getName).toList();
      callbackAnswerService.warmVendorDiagnostics(leagueNames);
    } catch (RuntimeException e) {
      // the bot works without the warm-up: details are then loaded on the first opening
      log.warn("Vendor recipe details were not preloaded", e);
    }
  }
}
