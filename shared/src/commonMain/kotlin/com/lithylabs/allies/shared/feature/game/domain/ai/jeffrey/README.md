# Jeffrey AI

Jeffrey AI is a turn-scoped rule AI meant to grow from observed play style.
The goal is not to invent a complete strategy up front. The goal is to create
small rule concepts, connect them through a stable lifecycle, and add new
rules as Jeffrey describes how he plays.

This package contains the Jeffrey-specific session, memory, context, skills,
goals, and plans. The generic rule-AI lifecycle lives in the sibling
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
- Let plans represent broader intent, not just one action.
- Return one `GameAction` at a time because the game engine asks one move at a
  time.
- Fall back to ending the current phase when no plan can act.

## Turn Lifecycle

`JeffreyRuleAi` is constructed once for one AI turn. It receives:

- `mapConfig`
- new `GameStep`s since the last known action index
- a `JeffreyAiSession`
- a list of skills
- optional `Random`

Construction performs history analysis only. It does not create plans or emit
actions.

The expected turn flow is:

1. The caller reads `JeffreyMemory.lastKnownActionIndex`.
2. The caller passes all newer `GameStep`s into a new `JeffreyRuleAi`.
3. `RuleAi` analyzes those steps during construction.
4. The caller invokes `firstStep()`.
5. `firstStep()` asks goal skills for plans and returns the first action.
6. After the game engine applies that action, the caller invokes
   `nextStep(lastStep)` with the resulting latest step.
7. `nextStep()` analyzes that step and creates the next action.
8. Calls continue until `EndTurn` is returned.
9. The caller keeps `currentMemory` for the next AI turn.

## Generic Rule AI Concepts

The framework is generic around the session type.

`AiSkill<Session>` is the marker for a capability used by `RuleAi`.

`AiAnalyzer<Session>` is a skill that extracts facts from a `GameStep` into the
session memory/context.

`AiGoal<Session>` is a skill that may create an `AiPlan` from the analyzed
session facts. A goal returns `null` when it does not apply.

`AiPlan<Session>` is a turn-local intent that can produce concrete actions. It
has one priority signal and two responsibilities:

- `strength` controls plan ordering. Higher strength plans are considered
  first.
- `isFeasible(session)` checks whether the plan can still act from the current
  facts.
- `createAction(session, random)` emits the next `GameAction`.

`RuleAi` owns the loops:

- analyze history
- ask analyzers to update facts
- ask goals to create plans
- sort plans by descending strength
- use the strongest feasible plan
- replan when no current plan is feasible
- call `session.endPhaseAction()` if no feasible plan exists

## Jeffrey Memory

`JeffreyMemory` is long-term AI storage. It should only contain information
needed across AI instances or across turns.

Current fields:

- `lastKnownActionIndex`: where the next AI construction should resume history
  analysis.
- `playerId`: the player this AI controls.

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

Context holds facts, not reusable services. Helpers such as `MapHelper` are
created by analyzers from the current `GameState` and `MapConfig` so they do not
become stale.

## Current Skill Order

`JeffreyRuleAi` currently provides these default skills:

1. `JeffreyBasicAnalyzer`
2. `JeffreyLegalAttackGoalAnalyzer`
3. `JeffreyContinentGoal`
4. `JeffreyDraftRandomlyGoal`
5. `JeffreyKillGoal`
6. `JeffreyAttackRandomlyGoal`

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

`JeffreyDraftRandomlyGoal` is currently only a goal. It uses existing context
facts and does not analyze new facts.

`JeffreyAttackRandomlyGoal` is currently only a goal. It uses legal attack
facts collected by `JeffreyLegalAttackGoalAnalyzer`.

## Random Drafting

Random drafting is the first concrete action-producing behavior.

`JeffreyDraftRandomlyGoal` applies when:

- the phase is draft
- Jeffrey has draft troops remaining
- Jeffrey owns at least one country

It creates a `JeffreyRandomDraftPlan`.

`JeffreyRandomDraftPlan` represents the broader intent to place a fixed number
of troops across candidate countries. It does not simply represent one draft
action.

The plan chooses a hard-coded per-country limit at plan creation:

- base = `totalTroops / candidateCountryCount`
- max per country = `max(3, ceil(base * 1.2))`

This allows uneven random placement while avoiding unbounded stacking from the
random fallback. The plan remains feasible until the specified troop count has
been placed or no valid candidate remains.

## Random Attacking

Random attacking is the first concrete attack-phase fallback behavior.

`JeffreyAttackRandomlyGoal` applies when:

- the phase is attack
- at least one legal attack exists

It creates a `JeffreyRandomAttackPlan` from the currently legal attacks. The
plan remains feasible while at least one original candidate is still legal, and
emits one `AttackCountry` action at a time.

## Continent Goal Design

The continent design is claim based. The context does not need a separate
`controlledByPlayer` field because a claim can represent the decision input.

A `JeffreyContinentClaim` contains:

- `continentId`
- `playerId`
- `insideTroops`
- `nearbyTroops`
- `strength`
- `isOwned`

Claim strength is 0 to 100.

- `100` means the player owns every country in the continent.
- `0` means the player has no useful troop presence in or near the continent.
- inside troops count fully.
- nearby troops within one or two countries count as partial support.
- claims above 50 are stored in context.
- Jeffrey's picked continent claim is the strongest applicable Jeffrey claim.

The current `JeffreyContinentGoal.createPlan()` returns `null`. The analyzer is
in place so future continent plans can use the same claim facts.

## Kill Goal Design

The kill goal explores attack paths that could eliminate players.

For each owned starting country, the path creator grows attack paths through
countries not owned by Jeffrey. There is no troop restriction on starting
countries because troops may be drafted onto any owned country before the kill
attempt.

`JeffreyKillPath` is optimized as a linked path object rather than an immutable
data class with copied lists. It stores:

- `startCountryId`
- current attacked country
- previous path reference
- `totalCost`
- `currentCountryId`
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

The current pick logic looks for completed kill paths that are affordable:

`path.totalCost * 1.25 < countryTroops + playerResourceGain + cardResourceGain`

The cheapest affordable completed kill candidate is stored as
`pickedKillCandidate`. A candidate can be either one completed path or two
disjoint paths from different starting countries that together cover every
country owned by the target player. Two-path affordability is calculated by
per-start deficits so troops already sitting on one start country do not count
toward another start country's path.

`pickedKillPath` is still populated for one-path candidates as compatibility
state for older kill-path consumers.
`JeffreyKillGoal.createPlan()` currently returns `null`.

## Helper Objects

`MapHelper` handles reusable map queries:

- group owned countries by player
- find countries within a distance
- count troops owned by a player in a country set
- determine whether all countries in a set are owned by a player

`KillPathCreator` handles path creation:

- receives starting countries
- receives completion groups, such as countries owned by each opponent
- grows paths until all completion groups have a kill path or paths dead-end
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
5. Add an `AiGoal` when the behavior can produce a plan.
6. Add an `AiPlan` when the behavior needs to emit one or more actions.
7. Keep `EndDraft`, `EndAttack`, and `EndTurn` as fallback actions from the
   session, not as plans.

The intended direction is incremental: add one clear play-style concept, make
the facts visible in context, create a plan only when the goal has enough
information to act, and then let future play sessions refine the rule.
