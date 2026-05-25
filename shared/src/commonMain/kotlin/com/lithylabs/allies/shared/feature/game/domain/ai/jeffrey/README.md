# Jeffrey AI

Jeffrey AI is a turn-scoped rule AI meant to grow from observed play style.
The goal is not to invent a complete strategy up front. The goal is to create
small rule concepts, connect them through a stable lifecycle, and add new
rules as Jeffrey describes how he plays.

This package contains the Jeffrey-specific session, memory, context, skills,
goals, and objectives. The generic rule-AI lifecycle lives in the sibling
`ai.rule` package.

Jeffrey is exposed to games through `PlayerController.JeffreyAi`. Fill-in AI
players are randomly assigned either `RandomAi` or `JeffreyAi`; random AI names
use `Captain`, and Jeffrey AI names use `Major`.

## Design Goals

- Keep Jeffrey strategy free standing from the game engine until the shape is
  stable.
- Convert play style into explicit rules over time.
- Store only useful analysis and planning facts in memory/context.
- Keep long-term memory separate from current turn context.
- Let goals own goal-specific analysis whenever possible.
- Let objectives represent broader intent, not just one action.
- Return one `GameAction` at a time because the game engine asks one move at a
  time.
- Fall back to ending the current phase when no objective can act.

## Turn Lifecycle

`JeffreyAi` is a turn-scoped `RuleAi` implementation. `GamePlayService` creates
one AI instance for the current AI player, seeds it, then asks for one action at
a time.

Construction receives:

- `AiConfig`
- `JeffreyMemory`
- `JeffreyAiContext`
- a list of skills
- `Random`

The expected turn flow is:

1. `GamePlayService` creates the AI from `PlayerController`.
2. The AI exposes `getMemoryId()` and `getActionHistoryIndex()`.
3. `GamePlayService` fetches requested action history when needed.
4. `GamePlayService` calls `seed(AiSeed)`.
5. `seed` runs analyzer skills against the latest state and action.
6. `firstAction()` creates the initial objective ledger and returns an action.
7. After the game engine applies the action, `nextAction(gameState, lastAction)`
   analyzes the latest result, evaluates the objective ledger, and returns the
   next action.
8. Calls continue until the AI returns a phase-ending action and eventually
   `EndTurn`.
9. `GamePlayService` can call `exportMemory()` to persist memory for the next
   turn.

`JeffreyRuleAi` remains as a direct wrapper around `RuleAi` for tests.

## Generic Rule AI Concepts

The framework is generic around the session type.

`AiSkill<Session>` is the marker for a capability used by `RuleAi`.

`AiAnalyzer<Session>` is a skill that extracts facts from the current
`GameState` and latest `GameAction` into the session memory/context.

`AiGoal<Session>` is a skill that creates objectives from the analyzed session
facts. A goal returns one instance of each objective type it owns so the AI
comment log can show what each goal decided.

`AiObjective<Session>` is a concrete turn objective that can produce phase
specific actions. It has three responsibilities:

- `processLastMove(session, lastAction, objectives)` updates the objective
  status after the latest applied action and current phase state. The objective
  list lets broader fallback objectives depend on more specific objective
  statuses.
- `createDraftAction`, `createAttackAction`, and `createFortifyAction` return
  the next `GameAction` for the current phase, or `null` when the objective
  cannot act.
- `commentReason(session)` explains the objective's current decision.

`RuleAi` owns the loops:

- analyze history
- ask analyzers to update facts
- ask goals to create initial objectives
- process objectives after each applied action
- sort objectives with `ObjectiveRanking`
- use the first ranked `Active` objective
- call `session.endPhaseAction()` if no objective can act

## Jeffrey Memory

`JeffreyMemory` is long-term AI storage. It should only contain information
needed across AI instances or across turns.

Current fields:

- `lastKnownActionIndex`: where the next AI construction should resume history
  analysis.
- `playerId`: the player this AI controls.
- `enemyPlayerId`: the remembered enemy player selected by the enemy goal.

Memory should not become a generic map of facts. Each long-term fact should be
named directly when it becomes useful.

## Jeffrey Context

`JeffreyAiContext` is mutable current-turn/current-board state. Analyzers and
goal skills update fields in place so adding one context field does not require
recreating the whole context object.

Current context fields:

- `phase`
- `nextActionIndex`
- `draftTroopsRemaining`
- `cardResourceGain`
- `ownedCountriesByPlayer`
- `legalAttacks`
- `continentClaims`
- `pickedContinentClaim`
- `killPathsByStartCountry`
- `pickedKillPath`
- `pickedKillCandidate`
- `pickedEnemy`

Context holds facts, not reusable services. Helpers such as `MapHelper` are
created by analyzers from the current `GameState` and `MapConfig` so they do not
become stale.

## Current Skill Order

`JeffreyAi` and `JeffreyRuleAi` currently provide these default combat skills:

1. `JeffreyBasicAnalyzer`
2. `JeffreyLegalAttackGoalAnalyzer`
3. `JeffreyContinentGoal`
4. `JeffreyTradeCardsGoal`
5. `JeffreyContinentCardGoal`
6. `JeffreyGetCardGoal`
7. `JeffreyDraftRandomlyGoal`
8. `JeffreyKillGoal`
9. `JeffreyEnemyGoal`
10. `JeffreyAttackRandomlyGoal`

They provide these default fortify skills:

1. `JeffreyBasicAnalyzer`
2. `JeffreyFortifyGoal`

Order matters when one skill depends on facts from an earlier skill. For
example, goal skills can rely on common facts collected by
`JeffreyBasicAnalyzer`.

## Analyzer Ownership

`JeffreyBasicAnalyzer` owns common facts used by multiple goals:

- current phase
- next action index
- draft troops remaining
- card resource gain
- countries owned by each player

`JeffreyLegalAttackGoalAnalyzer` owns legal attack facts:

- attacker country
- defender country
- attacker troops
- defender troops
- defender player id

`JeffreyContinentGoal` owns continent-goal analysis:

- continent claims
- Jeffrey's currently picked continent claim

`JeffreyKillGoal` owns kill-goal analysis:

- kill paths grouped by starting country
- picked affordable kill path

`JeffreyEnemyGoal` owns enemy selection:

- remembered enemy player
- player who broke a complete Jeffrey continent
- enemy with a breakable continent when that enemy cannot counter-break a
  Jeffrey continent from within two countries

`JeffreyTradeCardsGoal` is currently only a goal. It uses card facts collected
by `JeffreyBasicAnalyzer`.

`JeffreyGetCardGoal` is currently only a goal. It uses legal attack facts
collected by `JeffreyLegalAttackGoalAnalyzer`.

`JeffreyDraftRandomlyGoal` is currently only a goal. It uses existing context
facts and does not analyze new facts.

`JeffreyAttackRandomlyGoal` is currently only a goal. It uses legal attack
facts collected by `JeffreyLegalAttackGoalAnalyzer`.

## Trade Cards

`JeffreyTradeCardsGoal` applies when:

- the phase is draft
- Jeffrey has a tradeable card set

It creates a trade-card objective ranked above lower-priority draft objectives.

The objective succeeds after the selected `TradeCards` action is applied.

## Get Card

`JeffreyGetCardGoal` tries to satisfy the turn's card objective by capturing a
cheap adjacent country.

It considers legal attacks where the defender has one or two troops:

- one defender troop requires four attacker-country troops
- two defender troops requires six attacker-country troops

The goal prefers:

1. targets needing no draft
2. targets needing the fewest drafted troops
3. one-troop defenders before two-troop defenders
4. stronger attacker countries

It creates a `JeffreyGetCardObjective` with the selected attacker country,
defender country, and required troop count.

Draft phase behavior:

- returns an action when the target needs draft troops and the troops are
  available
- one `AdjustDraftTroops` action for the full needed amount

Attack phase behavior:

- returns an action when the selected attack is still legal and has
  enough troops
- one `AttackCountry` action against the selected target

Evaluation:

- conquered target: `Success`
- attack failed: remove that attack candidate and try the next candidate
- no remaining candidate: `NoAction`

## Random Drafting

Random drafting is the first concrete action-producing behavior.

`JeffreyDraftRandomlyGoal` applies when:

- the phase is draft
- Jeffrey has draft troops remaining
- Jeffrey owns at least one country

It creates a random draft objective.

`JeffreyRandomDraftObjective` represents the broader intent to place a fixed
number of troops across candidate countries. It does not simply represent one
draft action.

The objective chooses a hard-coded per-country limit at creation:

- base = `totalTroops / candidateCountryCount`
- max per country = `max(3, ceil(base * 1.2))`

This allows uneven random placement while avoiding unbounded stacking from the
random fallback. The objective returns draft actions until the specified troop
count has been placed or no valid candidate remains.

## Random Attacking

Random attacking is the first concrete attack-phase fallback behavior.

`JeffreyAttackRandomlyGoal` applies when:

- at least one legal attack exists

It creates a random attack objective from the currently legal attacks. The
objective returns attack actions while at least one original candidate is still
legal, and emits one `AttackCountry` action at a time.

## Continent Goal Design

The continent design is claim based. The context does not need a separate
`controlledByPlayer` field because a claim can represent the decision input.

A `JeffreyContinentClaim` contains:

- `continentId`
- `playerId`
- `insideTroops`
- `nearbyTroops`
- `strongestOpponentInsideTroops`
- `troopsToConquer`
- `strength`
- `isOwned`

Claim strength is 0 to 100.

- `100` means the player owns every country in the continent.
- `0` means the player has no useful troop presence in or near the continent.
- the player's inside troops count fully.
- the player's nearby troops within one or two countries count as partial support.
- opponent nearby troops are not counted because those troops may be pursuing a
  neighboring continent instead of defending this one.
- claims above 50 are stored in context.
- Jeffrey's picked continent claim is the cheapest applicable claim to conquer,
  with strength used as a tie-breaker.

`JeffreyContinentGoal.createObjectives()` returns the continent draft objective.
When a continent claim has been selected, the draft objective places draft
resources on the strongest owned country in that continent.

`JeffreyContinentGoal` also creates a continent capture objective whenever a
continent is selected. The capture objective builds one `AttackForest` from all
Jeffrey-owned countries on the board toward the unowned countries in the picked
continent. The forest is used only to rank attacks by cheapest path order; it is
not a requirement to prove that the whole continent can be captured. Outside
connector countries can appear naturally in the forest when they are part of the
cheapest path toward a continent target.

During draft, continent capture scans the forest order and drafts only when the
draft would make the cheapest reachable attack reach 90% full-battle win odds.
If the cheapest reachable attack is already at 90%, capture skips draft. During
attack, it keeps scanning the stored forest order and attacks the first live
target where Jeffrey still owns the attacker, the defender is still an enemy,
the countries are adjacent, Jeffrey-owned troops inside the continent minus the
defender's troops is at least 10, and the full-battle win odds are at least 90%.

`JeffreyFortifyGoal` is part of the post-combat skill list and creates the
fortify objective from the existing picked continent claim.

## Kill Goal Design

The kill goal explores one attack path that could eliminate a player.

For each opponent, the goal first checks whether each owned starting country has
enough local troops plus this turn's draft gain and optional card trade gain to
cover a lower-bound kill cost. The lower bound is the target player's country
troops plus the capture cost for each target country. Starts that cannot cover
that minimum cost with the 1.25 kill buffer are skipped before pathing.

`JeffreyKillPath` is optimized as a linked path object rather than an immutable
data class with copied lists. It stores:

- `startCountryId`
- current attacked country
- previous path reference
- `totalCost`
- killed player ids
- attacked countries

`AttackedCountry` stores:

- `countryId`
- `cost`
- `aggregateCost`
- `killedPlayerId`

`killedPlayerId` is set on the attacked country where that path first completes
the kill for a player. A path can contain multiple killed player ids when it
completes multiple opponents.

The context stores:

- `killPathsByStartCountry: MutableMap<String, MutableList<JeffreyKillPath>>`
- `pickedKillPath`
- `pickedKillCandidate`

The current pick logic looks for completed single kill paths that are affordable:

`ceil(path.totalCost * 1.25) + reserveTroops < countryTroops + playerResourceGain + cardResourceGain`

`reserveTroops` is the next card trade amount. If Jeffrey is using a card trade
this turn, the reserve is the trade amount after that trade; otherwise it is the
current `nextCardTradeBonus`.

The cheapest affordable completed kill candidate is stored as
`pickedKillCandidate`. Kill candidates currently contain one completed path.

`pickedKillPath` is populated from the selected candidate as compatibility state
for older kill-path consumers.

`JeffreyKillGoal.createObjectives()` currently returns a kill objective that
comments on the selected kill candidate, or explains why no kill objective can
act yet. The action-producing kill behavior is still future work.

## Helper Objects

`MapHelper` handles reusable map queries:

- group owned countries by player
- find countries within a distance
- count troops owned by a player in a country set
- determine whether all countries in a set are owned by a player

`ai.rule.helper.path` contains newer reusable attack planning helpers:

- `AttackPathFinder` finds cheapest linear paths to target countries using
  blocked owners, blocked countries, maximum depth, capture cost, and drafted
  troop cost rules.
- `AttackForestBuilder` builds a source-to-target attack forest by repeatedly
  selecting and merging candidate paths. It returns partial forests with
  `unreachableCountryIds` so goals can still reason about useful partial
  attacks.
- `AttackTarget` is the readable tree node: a source owns the targets it should
  attack next.

These helpers are generic and are not Jeffrey-specific. They are available for
continent-capture planning and future kill, break-continent, and counterattack
planning.

`KillPathCreator` handles path creation:

- receives starting countries with per-start maximum path costs
- receives one target player's completion country set
- grows paths until the cheapest completed kill path is found or paths dead-end
- blocks movement through Jeffrey-owned countries
- uses country troop count plus one capture cost as attack cost

`KillPathCreator` currently returns Jeffrey path objects, so it lives in
`ai.rule.helper` but is still coupled to Jeffrey path data.

## Adding New Behavior

When adding a new Jeffrey-style rule:

1. Decide whether it needs new facts.
2. Add those facts to `JeffreyAiContext` or `JeffreyMemory`.
3. Prefer goal-owned analysis when the facts only matter to that goal.
4. Use `JeffreyBasicAnalyzer` only for common facts shared by many goals.
5. Add an `AiGoal` when the behavior can produce an objective.
6. Add an `AiObjective` when the behavior needs to emit one or more actions.
7. Keep `EndDraft`, `EndAttack`, and `EndTurn` as fallback actions from the
   session, not as objectives.

The intended direction is incremental: add one clear play-style concept, make
the facts visible in context, create an objective only when the goal has enough
information to act, and then let future play sessions refine the rule.
