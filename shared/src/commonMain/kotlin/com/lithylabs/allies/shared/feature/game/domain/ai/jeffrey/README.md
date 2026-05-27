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
4. `JeffreyStrandedGetCardGoal`
5. `JeffreyTradeCardsGoal`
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
- whether the current player has conquered a country this turn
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

`JeffreyGetCardGoal` is both an analyzer and a goal. It uses legal attack facts
collected by `JeffreyLegalAttackGoalAnalyzer`; when no card attack is good
enough this turn, it can store a specific desired fortify for the fortify phase.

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

`JeffreyGetCardGoal` is a last-resort card objective. It tries to capture any
adjacent country when the full-battle win probability is at least 50%.

The goal ranks targets by highest win probability, then cheaper defenders,
stronger attackers, and stable country ids. During draft it uses all remaining
draft troops on the best target that can be raised to at least 80% odds. If a
trade would make that possible, the higher-ranked trade objective can act first
and GetCard waits for the extra draft resources.

If no current attack can reach 50% and no draft/trade path can reach 80%, the
goal records a `desiredFortify` request for the connected owned source that can
most improve the best future card attack. Fortify may use that request only
after continent-specific fortify moves fail.

Draft phase behavior:

- returns an action only when all remaining draft troops can raise the selected
  target to at least 80% odds
- one `AdjustDraftTroops` action for all remaining draft troops
- succeeds without drafting when a higher-ranked objective has already drafted

Attack phase behavior:

- returns an action when the selected attack is still legal and has at least 50%
  win odds
- one `AttackCountry` action against the selected target

Evaluation:

- conquered target: `Success`
- already conquered a country this turn: `Success`
- attack failed: remove that attack candidate and try the next candidate
- no remaining candidate: `NoAction`

`JeffreyStrandedGetCardGoal` finds no-draft card attacks from owned stacks that
are disconnected from the picked continent network. It analyzes all possible
stranded attacks and stores them in `strandedGetCardTargets`.

Stranded card targets require:

- one defender troop with at least three attacker-country troops
- two defender troops with at least four attacker-country troops

The objective never drafts. During attack it tries the first stored target. If a
stranded attack fails, that target is removed from context and recorded as
failed for the turn, so the same failed attack is not reintroduced by the next
analysis pass. If all stranded targets fail, `ContinentCapture` can resume
attacking three-plus troop targets in the same turn.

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
If stranded get-card targets exist, continent capture still allows one- and
two-troop defenders but yields on three-plus troop defenders until the stranded
target list is empty. If `playerConquered` is already true, capture stops for
the turn.
Forest execution orders smaller sibling branches first. After a conquered leaf
branch, continent capture can immediately adjust the attack move to return
excess troops to the attacker while keeping the shared forest safety reserve on
the captured country.

`JeffreyFortifyGoal` is part of the post-combat skill list and creates the
fortify objective from the existing picked continent claim. Fortify only acts
from that continent plan; if no continent-specific move exists, it succeeds
without producing a fallback fortify.

For an uncaptured continent, fortify tries these moves in order:

- move the largest connected external source into an owned continent country
- merge disconnected external owned stacks together using the shortest owned path
- prepare the weakest unowned continent country; if the largest stack is already
  adjacent to that target, move the second largest connected stack into it

For a captured continent, fortify tries these moves in order:

- move the largest non-border internal stack to the weakest open border
- if the largest stack is already on a border, move another internal stack to a
  different weak border

## Kill Goal Design

The kill goal builds full-player kill candidates with `AttackForestBuilder`.
For each opponent, it uses every Jeffrey-owned country as a root and every
country owned by the opponent as a required target. A candidate is only kept when
the forest can reach every target country.

Kill affordability first checks whether root deficits can be funded. Each root
sums the cost of the targets assigned below that root and applies
`AttackForestConfig.ATTACK_COST_SAFETY_MULTIPLIER`. Draft troops plus optional
trade troops are treated as one shared draft pool. If a root does not already
have its required troops, the deficit is paid from that pool; if the pool goes
negative, the kill is rejected.

After root deficits are funded, viability is checked against Jeffrey's total
post-kill troop position:

`allOwnedTroops - requiredRootTroops + unusedDraftPool + cardValue`

That value must be at least the kill buffer. The kill buffer is half of the
target player's largest country stack, rounded up, with a minimum of 15 troops.
Card value is the next trade bonus divided by three, multiplied by the number of
cards gained from the kill. If the kill does not leave Jeffrey with at least
five cards and force a trade, the card value is halved.

The cheapest affordable full-kill candidate is stored as `pickedKillCandidate`.
The candidate stores:

- `killedPlayerId`
- target country ids
- root country ids
- `AttackForest`
- total attack cost
- kill buffer
- estimated card value
- remaining troops after the kill viability calculation
- per-root plans with current troops, required troops, and draft needed

`JeffreyKillPlayerObjective` executes the stored forest. During draft, it drafts
into the first root that is still below its required troop count. During attack,
it scans the forest execution order, which prefers smaller sibling branches, and
attacks the first live target where Jeffrey still owns the attacker, the defender
is still an enemy, the countries are adjacent, and the full-battle odds from
`CombatHandler` are at least 90%. After a conquered leaf branch, it can emit an
immediate `AdjustAttackMove` to return excess troops to the attacker. The
captured country keeps `ceil(subtreeCost *
AttackForestConfig.ATTACK_COST_SAFETY_MULTIPLIER) +
AttackForestConfig.BRANCH_TROOP_BUFFER`. If an attack fails or no valid forest
attack remains, the objective stops so a later AI pass can build a new candidate
from the updated board.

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
- `AttackForestExecutor` orders execution by smaller sibling branches first and
  creates post-conquest attack-move adjustments for completed branches.
- `AttackTarget` is the readable tree node: a source owns the targets it should
  attack next. It exposes subtree cost helpers used by forest execution.

These helpers are generic and are not Jeffrey-specific. They are available for
continent-capture planning and future kill, break-continent, and counterattack
planning.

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
