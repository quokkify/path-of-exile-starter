package io.starter.constants;

import io.starter.cache.state.CallbackState;
import io.starter.entity.LeagueKind;

public enum League {

  STANDARD(1L, CallbackState.SETTING_STANDARD, LeagueKind.STANDARD),
  LEAGUE(9L, CallbackState.SETTING_LEAGUE, LeagueKind.LEAGUE),
  HARDCORE(2L, CallbackState.SETTING_HARDCORE, LeagueKind.HARDCORE),
  LEAGUE_HARDCORE(10L, CallbackState.SETTING_LEAGUE_HARDCORE, LeagueKind.LEAGUE_HARDCORE);

  /** Row id in a database the aggregator has not marked yet; see {@link #kind}. */
  public final long id;
  public final CallbackState state;
  /** The mark the aggregator puts on the league of this choice. */
  public final LeagueKind kind;

  League(Long id, CallbackState state, LeagueKind kind) {
    this.id = id;
    this.state = state;
    this.kind = kind;
  }

  public static League byKind(LeagueKind kind) {
    for (League league : League.values()) {
      if (league.kind == kind) {
        return league;
      }
    }
    return null;
  }

  public static League byCallbackState(CallbackState state) {
    for (League league : League.values()) {
      if (league.state.equals(state)) {
        return league;
      }
    }
    return null;
  }
}
