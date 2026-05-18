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

The objective list is the turn ledger. Objectives stay in the list even after
they succeed, are replaced, or fail so the AI's reasoning can be inspected later.

Example objective list:

- GetCard: capture Brazil from Peru
- CaptureContinent: capture South America
- KillPlayer: kill Blue through the Brazil path

## Objective Status

Each objective has one of these statuses:

- `Active`: the objective is still valid and can be selected if its phase
  strength is high enough.
- `Success`: the objective accomplished what it wanted. It should no longer act.
- `Replace`: this exact objective should stop, but its goal should create a new
  objective for the same broad goal.
- `Failed`: this objective should stop, and its goal should not create a
  replacement for now.

Status controls orchestration. Detailed reasons belong in logging and
inspection, not in the main AI loop.

Examples:

- `GetCard(Peru -> Brazil)` attacks and fails. If Peru is now too weak, the
  objective becomes `Replace`. The GetCard goal can append a new objective such
  as `GetCard(Egypt -> North Africa)`.
- `KillPlayer(Blue through Brazil)` takes heavy losses. The objective becomes
  `Failed` because kill attempts are not retried by searching for another
  objective in the same turn.

## Phase Strength

Picking an objective is phase dependent. Each objective exposes phase strength
for the current phase:

- `-1`: do not select this objective in this phase.
- `0..100`: selectable priority, where higher values act first.

Examples:

- A GetCard objective may have draft strength when it needs troops drafted, and
  attack strength when it is ready to attack.
- A KillPlayer objective may have high draft strength if drafting enables the
  kill path, and very high attack strength while the path is still viable.
- Completed, replaced, and failed objectives should return `-1` for every phase.

## Action Loop

Each time the AI needs an action:

1. Evaluate every `Active` objective against the latest state and last action.
2. If an objective becomes `Replace`, ask that objective's goal for a
   replacement and append the replacement to the objective list.
3. Sort the whole objective list by `getPhaseStrength(currentPhase)`.
4. Look at the first objective.
5. If its strength is at least `0`, ask it to create the action for the current
   phase.
6. If its strength is `-1`, no objective wants to act in this phase, so end the
   phase.

Terminal objectives stay in the ledger for inspection but are not re-evaluated.
They return `-1` phase strength so sorting keeps them from acting again.

The loop does not need a separate active-objective special case. The sorted
objective list decides what acts next.

The current `RuleAi` implementation still runs analyzer skills before each
`nextAction` call so existing facts stay correct. The design direction is to
keep expensive analysis at turn/objective creation time and let objectives do
cheap per-action evaluation where possible.

## Phase-Specific Actions

Objectives should create actions with phase-specific methods instead of one
generic action method.

Conceptual API:

- `createDraftAction()`
- `createAttackAction()`
- `createFortifyAction()`

This keeps each objective readable. The orchestrator handles phase dispatch once
instead of every objective repeating a `when (phase)` block.

Default phase actions end the current phase. Objectives override only the phases
they can use.

## GetCard Example

Turn start creates:

- `GetCard: capture Brazil from Peru`

Draft phase:

- The objective needs two troops in Peru.
- It returns positive draft strength.
- It creates one draft action for the full needed troop count.

Attack phase:

- The objective is ready to attack.
- It returns positive attack strength.
- It creates an attack action from Peru to Brazil.

If the attack succeeds:

- The objective becomes `Success`.
- Other goals can still continue if they are stronger and still useful.

If the attack fails and Peru is too weak:

- The objective becomes `Replace`.
- The GetCard goal creates and appends a replacement objective if another cheap
  capture is available.
- The original objective remains in the list as `Replace` for inspection.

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

- The objective becomes `Failed`.
- The goal does not create a replacement kill objective for the turn.
- The sorted objective list lets the next strongest active objective act.

## Inspection

The objective list should make the AI's turn easy to inspect.

Example after a few actions:

- `Kill Blue through Brazil`: `Failed`, reason `losses too high`
- `GetCard Peru -> Brazil`: `Replace`, reason `attack failed, source too weak`
- `GetCard Egypt -> North Africa`: `Active`, attack strength `82`
- `Capture South America`: `Active`, attack strength `70`

This gives a direct view of what the AI tried, what happened, and what it is
currently choosing between.
