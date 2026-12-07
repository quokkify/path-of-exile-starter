# Current league by a mark, not by a fixed id

Status: approved (short design for a small change).

## Why

Settings offers four leagues: Standard, Hardcore, the running challenge league and its hardcore
variant. The bot found them by fixed row ids (1, 2, 9, 10). The aggregator adds a new challenge
league as new rows, so after a league change the same database kept offering the league that ended.

## Approaches

1. **A mark in the `leagues` table, set by the aggregator** (chosen). The game's league list says
   which leagues belong to the running challenge league (`category.current`) and which rules they
   have. The aggregator already loads that list.
2. Guess in the bot from league names (highest id without an `SSF`/`HC`/`Ruthless` prefix). No
   schema change, but it depends on a naming scheme the game can change.
3. The mark plus moving users of an ended league to the new one. Rejected for now: in the game the
   characters of an ended league move to Standard, so an automatic move is a product decision.

## Design

- `leagues.kind` (nullable): `STANDARD`, `HARDCORE`, `LEAGUE`, `LEAGUE_HARDCORE`.
- The aggregator sets it on every load of the league list:
  - category `Standard`: no rules is `STANDARD`, only the `Hardcore` rule is `HARDCORE`;
  - `category.current`: no rules is `LEAGUE`, only the `Hardcore` rule is `LEAGUE_HARDCORE`;
  - anything else (SSF, Ruthless, events) has no kind.
- A league that has a kind but is missing from the loaded list loses it. An empty list (the game's
  API could not be reached) changes nothing, and neither does a list that marks no league at all:
  that is a response in a shape this code does not know, and the aggregator logs a warning.
- The bot resolves a Settings choice by kind. While no league has a kind at all (a database the
  aggregator has not updated yet) it uses the old fixed ids.
- A choice that has no league right now (between two challenge leagues) changes nothing when
  pressed: the user keeps the current league.
- A user whose league has ended keeps it; Settings then shows no selected league until the user
  picks one.

## Not in scope

- Moving users off an ended league.
- Offering SSF or Ruthless leagues.
