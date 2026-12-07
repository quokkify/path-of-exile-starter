package io.starter.entity;

/**
 * Role of a league among the ones a user can choose. The aggregator sets it from the game's
 * league list, so the current temporary league is found without knowing its name or id.
 */
public enum LeagueKind {
  STANDARD,
  HARDCORE,
  LEAGUE,
  LEAGUE_HARDCORE
}
