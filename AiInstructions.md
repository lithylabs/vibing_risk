# Initial Prompt Instructions
* Plan First.  Before writing code, examine code and provide a clear design of 
what will be changed.  Provide options and ask questions to provide clarity and 
options.  Wait for explicit instruction to implement.
* Write code only after design was approved.  If while coding you need to vary 
the design, STOP. Do not make an assumptions.  Ask clarifying questions, before 
proceeding.
* When the user explicitly says "implement", proceed with the approved design 
and do not re-ask for permission unless the implementation requires changing the 
design.
* Keep requested UI changes scoped to the named component.  If a change is 
requested for one component, do not update adjacent components unless the 
approved design explicitly calls for it.

# Project Summary
* This is a Risk-style game project with shared domain logic, a Compose client, 
and backend/server adapters.
* `composeApp` owns UI, controllers, app navigation, and the `GameClient` 
boundary that the UI uses to play a game.
* `shared` owns game rules, game state models, service request/response models, 
and in-memory service stores used by tests/local flows.
* `backend` owns deployable backend adapters, Dynamo-backed stores, the Lambda 
entrypoint, and the shared `GameServiceEndpoint` HTTP-style pipeline.
* `server` owns the local Ktor adapter.  It should delegate to 
`GameServiceEndpoint` for game API request handling instead of duplicating 
backend transport behavior.
* Player ids are strings everywhere.  Human game player ids are simple strings 
like `"0"`; AI player ids are strings like `"Ai0"`.
* For Risk/game-rule behavior, put the rule in shared/domain logic when possible 
and keep Compose UI as a consumer of derived state.
* When reviewing project naming, exclude package names unless the user 
explicitly asks to rename packages.
* The gameplay call stack should stay conceptually simple:
  * UI/controllers call `GameClient`.
  * `LocalGameClient` runs local games in process.  `RemoteGameClient` talks to 
  `GameApi` and reconciles remote events for the UI.
  * `GameApi` is the client-side transport API; `HttpGameApi` converts typed 
  calls into `GameServiceRequest` posts.
  * `GameServiceEndpoint` owns transport concerns: JSON decode/encode, common 
  headers, error-to-status mapping, and request logging for both Ktor and 
  Lambda.
  * `GameService` owns typed game service operations: login, matchmaking, join, 
  leave, submit action, and event polling.  It gathers and persists resources, 
  then delegates game processing to domain logic.
  * `GameRunner` owns timeline execution for submitted player actions and AI 
  follow-up actions.  It coordinates deterministic randomness and emits 
  `GameStep` values.
  * `GameLogic` owns Risk rules, validation, state transitions, and derived 
  rule calculations.
  * `GameProjector` owns privacy-aware projection from authoritative 
  `GameState`/`GameStep` values to player-visible `GameView`/`GameViewStep` 
  values.

## Game Timeline Design

- The latest `GameStep` is the source of truth for current game state. `GameEntity` is metadata only.
- Gameplay/submit paths must not require loading full step history; full history may exceed storage page limits.
- When prior context is needed, pass explicit bounded context (`previousAction`, `aiActionsThisTurn`, step windows), not an assumed complete action history.
- Review/replay/history loading should be treated as a paged/windowed timeline problem, separate from continue-play.
- Remote optimistic updates are only valid when the client can reproduce the server result without hidden information.

# Architecture Guidelines
* Prefer StateFlow as the notification mechanism for UI/session state.  Do not 
publish state snapshots through the event bus when consumers can observe the 
relevant StateFlow directly.
* Event buses should carry domain/cross-controller events, not mirrored UI 
state updates.
* Avoid mirrored mutable controller fields plus copied UiState fields.  Prefer 
one source of truth in the state object, updated with `_state.update { 
it.copy(...) }`.
* Prefer extending existing systems before creating new ones.  For errors, 
recovery, reset, UI state, config, and domain codes, first identify the existing 
mechanism and explain why it is or is not sufficient.
* If replacing an existing model or event, explain why the existing one is being 
replaced and how the new version maps to the old behavior.
* Error handling should use existing ErrorCode infrastructure where available.  
New game-logic error codes must be prefixed with "game".
* Recovery/reset behavior should be treated as one flow unless there is a 
concrete case where they must differ.  Avoid parallel reset/error models.
* For large histories/timelines, avoid copying lists into state updates.  Use a 
stable read-only `List` reference in UiState backed by controller-owned mutable 
storage, and publish concrete index/cursor fields to trigger StateFlow updates.
* Document stable mutable-backed references with KDoc explaining ownership, 
read-only UI usage, and which cursor fields signal changes.
* For history viewers, render lazily by indexing into the stable timeline 
reference.  Do not eagerly map the whole history into display strings.
* Deployment scripts should stay simple and rely on existing config files when 
the user says the deploy info already exists in config.
* Do not add parameters to deploy scripts when the user has specified fixed 
deployment values.

# Coding Style
* When writing code, clarity is most important.  It should be easy to read and 
understand what is happening.  Give suggestions on how to make code better.  
Don’t change code without asking.
* Keep implementations simple.  Do not introduce new models, event types, or 
split flows unless there is a clear behavioral difference that justifies the 
extra structure.
* Prefer direct `_state.update { it.copy(...) }` call sites over wrapper helpers 
like `updateState`, so state mutations are easy to search for.
* UI dialogs should preserve existing useful behavior unless explicitly removed.  
When changing a dialog’s purpose, carry forward existing controls and flows that 
still apply.
* For game UI changes, distinguish between informational states, actionable 
states, and blocking states.  Blocking states should make the required action 
obvious and disable only the actions that would violate game rules.
* When adding visual status messaging, use color consistently:
  * error/blocking = error color
  * available/valid/success = green
  * neutral/informational = normal secondary text
* After implementation, run the narrowest meaningful regression command.  For 
Compose UI changes, run `./gradlew :composeApp:test 
:composeApp:compileKotlinWasmJs`.
* If Gradle fails because of sandbox access to `~/.gradle`, rerun with 
escalation rather than treating it as a project failure.
