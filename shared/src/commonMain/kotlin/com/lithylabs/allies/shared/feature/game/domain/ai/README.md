# AI Package Design

This package owns the game AI concepts. The AI should be easy to watch while it
plays: we should be able to see what it wanted to do, what concrete objective it
picked, why it acted, and why an objective succeeded, was replaced, or failed.

## Core Concepts

The AI starts from broad goals, then turns those goals into concrete objectives
for the current turn.

Broad goals are reusable strategy categories:

- Get a card
- Capture a continent
- Kill a player
- Form an alliance
- Retaliate

Objectives are concrete attempts generated from those goals for the current
turn:

- Get a card by capturing Brazil from Peru.
- Capture South America.
- Kill Blue through the Brazil path.

An objective is not a fixed list of future actions. The board changes after
every action, especially after attacks. An objective stores intent and decision
rules, then creates the next action from the current state.

## Turn Start

At the start of an AI turn, the AI analyzes the board and creates a list of
concrete objectives for the turn.

The objective list is the turn ledger. Objectives stay in the list after they
succeed or cannot act so the AI's reasoning can be inspected later.

Example objective list:

- GetCard: capture Brazil from Peru
- CaptureContinent: capture South America
- KillPlayer: kill Blue through the Brazil path

## Objective Status

Each objective has one of these statuses:

- `Active`: the objective is still valid and can be selected if it returns an
  action for the current phase.
- `NoAction`: the objective cannot produce a useful action for
  the current phase.
- `Success`: the objective accomplished what it wanted. It should no longer act.

Status controls orchestration. Detailed reasons belong in logging and
inspection, not in the main AI loop.

Examples:

- `GetCard(Peru -> Brazil)` attacks and fails. The GetCard objective removes
  that candidate from its internal list and reprocesses the current phase.
- `KillPlayer(Blue through Brazil)` takes heavy losses. The objective becomes
  `NoAction` for the current phase.

## Objective Ranking

Picking an objective is phase dependent. Each objective processes the latest
move and sets its current phase status. Objective classes are then sorted with
the central `ObjectiveRanking`, and the first `Active` objective is selected.

Examples:

- A GetCard objective may return a draft action when it needs troops drafted,
  and an attack action when it is ready to attack.
- A KillPlayer objective may eventually return draft or attack actions while the
  kill path is still viable.
- `NoAction` and `Success` objectives should return `null` actions.

## Action Loop

Each time the AI needs an action:

1. Process every objective against the latest state and last action in ranking
   order.
2. Sort the whole objective list with `ObjectiveRanking`.
3. Use the first ranked `Active` objective's action.
4. If no objective is `Active`, end the phase.

The loop does not need a separate active-objective special case. The sorted
objective list decides what acts next.

`RuleAi` runs combat analysis once at the start of the AI turn, keeps those
objectives through draft and attack, then runs fortify analysis when attack
ends. Between analysis windows, `AiSession.syncTurnState` keeps cheap facts such
as phase, action index, and remaining draft troops current.

## Phase-Specific Actions

Objectives should create actions with phase-specific methods instead of one
generic action method.

Conceptual API:

- `createDraftAction()`
- `createAttackAction()`
- `createFortifyAction()`

This keeps each objective readable. The orchestrator handles phase dispatch once
instead of every objective repeating a `when (phase)` block.

Default phase actions return `null`. Objectives override only the phases they
can use.

## Path Planning Helpers

Reusable attack path helpers live in `ai.rule.helper.path`. They are intended
for goals that need to reason about projected attack routes without coupling to
one AI personality.

`AttackPathFinder` finds cheapest linear attack paths from candidate sources to
requested target countries. It applies path rules such as blocked owners,
blocked countries, maximum depth, and capture cost. When a source includes draft
troops, the finder only applies the draft troop multiplier to the portion of the
path that actually needs drafted capacity.

`AttackForestBuilder` repeatedly uses `AttackPathFinder` to build a readable
source-to-target forest. It starts from the largest available root, merges each
selected path into the forest, and reports `unreachableCountryIds` when only a
partial plan is possible.

The path package is currently a reusable planning layer. Existing Jeffrey kill
path behavior still uses its older Jeffrey-specific helper until that behavior
is migrated deliberately.

## GetCard Example

Turn start creates:

- `GetCard: capture Brazil from Peru`

Draft phase:

- The objective checks whether all remaining draft troops can raise a card
  attack to the target odds.
- It creates one draft action for all remaining draft troops on the best target.
- If a higher-ranked objective already drafted, GetCard succeeds without
  spending more draft this turn.

Attack phase:

- The objective attacks only targets at or above its minimum win probability.
- It returns an attack action.
- It creates an attack action from Peru to Brazil.

If the attack succeeds:

- The objective becomes `Success`.
- Other goals can still continue if they are stronger and still useful.

If the attack fails:

- The GetCard objective removes that attack candidate from its list.
- If another qualifying capture remains, the objective can stay `Active`.
- If no qualifying capture remains, the objective becomes `NoAction`.

If no card attack is strong enough this turn, the goal can store a desired
fortify request so the fortify phase can move connected owned troops toward the
best future card attack.

## KillPlayer Example

Turn start creates:

- `KillPlayer: kill Blue through the Brazil path`

Draft phase:

- The objective drafts toward the selected kill path if needed.

Attack phase:

- The objective attacks along the selected path.
- After each attack, it reevaluates remaining troops, losses, and remaining path
  cost.

If losses make the kill too expensive:

- The objective becomes `NoAction`.
- The sorted objective list lets the next strongest active objective act.

## Inspection

The objective list should make the AI's turn easy to inspect.

Example after a few actions:

- `Kill Blue through Brazil`: `NoAction`, reason `losses too high`
- `GetCard Peru -> Brazil`: `Active`, reason `card attack failed, trying next target`
- `Capture South America`: `Active`, ranked below urgent card actions

This gives a direct view of what the AI tried, what happened, and what it is
currently choosing between.
