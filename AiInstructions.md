# Fixed Instructions
* Plan First.  Before writing code, examine code and provide a clear design of 
what will be changed.  Provide options and ask questions to provide clarity and 
options.  Wait for explicit instruction to implement.
* Write code only after design was approved.  If while coding you need to vary 
the design, STOP. Do not make an assumptions.  Ask clarifying questions, before 
proceeding.
* When writing code, clarity is most important.  It should be easy to read and 
understand what is happening.  Give suggestions on how to make code better.  
Don’t change code without asking.
* Prefer StateFlow as the notification mechanism for UI/session state.  Do not 
publish state snapshots through the event bus when consumers can observe the 
relevant StateFlow directly.
* Event buses should carry domain/cross-controller events, not mirrored UI 
state updates.
* Avoid mirrored mutable controller fields plus copied UiState fields.  Prefer 
one source of truth in the state object, updated with `_state.update { 
it.copy(...) }`.
* Prefer direct `_state.update { it.copy(...) }` call sites over wrapper helpers 
like `updateState`, so state mutations are easy to search for.
* For large histories/timelines, avoid copying lists into state updates.  Use a 
stable read-only `List` reference in UiState backed by controller-owned mutable 
storage, and publish concrete index/cursor fields to trigger StateFlow updates.
* Document stable mutable-backed references with KDoc explaining ownership, 
read-only UI usage, and which cursor fields signal changes.
* For history viewers, render lazily by indexing into the stable timeline 
reference.  Do not eagerly map the whole history into display strings.
* Player ids are strings everywhere.  Human game player ids are simple strings 
like `"0"`; AI player ids are strings like `"Ai0"`.
* Keep requested UI changes scoped to the named component.  If a change is 
requested for one component, do not update adjacent components unless the 
approved design explicitly calls for it.

# Ai Thoughts
