# Code tour

Read in this order; each file is short.

1. **`catalog/knowledge.yaml`, `catalog/policy.yaml`, one `catalog/recipes/*/recipe.yaml`.**
   The data: what phrases mean, what needs approval, what a reviewed change looks like.
2. **`agents/Agent.java`.** The contract every agent follows: return a `Result`, or throw
   `Transient`, `GateFailed` or `NeedsInput` (or `BuildTool.Unavailable`).
3. **`engine/Orchestrator.java`.** The heart. Start with `start` (builds the graph), then
   `tick` (entry gates: dependencies, approvals, error budget, parallelism), then `execute`
   and `finish` (which outcome happened, discard stale results), then `succeeded`,
   `failedAttempt` (retry), `unavailable` (fallback), `gateFailed` → `rollback` /
   `safeStop`, then `answer` → `replan` and `decide` (approve/reject).
4. **`agents/RequirementsAgent.java` → `DesignAgent.java` → `ImplementationAgent.java`
   (+ `RecipeApplier.java`) → `TestAgent.java`.** One request's path from text to tested code.
5. **`policy/Policy.java`.** How approval reasons, change control and scans are computed.
6. **`engine/AuditLog.java`, `engine/Workspace.java`.** The hash chain; git checkpoints.
7. **`web/RunController.java`** and **`resources/static/app.js`.** How the page talks to it.
8. **`test/.../OrchestratorTest.java`.** Each test is one behaviour, readable as a spec.

## Questions an interviewer may ask

- *Why not let an LLM write the code?* Unreviewed generated code cannot be "production-grade"
  or audited. Recipes keep agents inside defined autonomy boundaries; the orchestration,
  gates and governance are the same either way, and an LLM could be added for analysis.
- *What makes this non-linear?* The graph is expanded at run time by design; stages run in
  parallel and join; failures move the run backwards (rollback) or restart it (re-plan).
- *How do you stop a stale result from a cancelled stage?* The generation counter: every
  stage remembers the generation it started in; a mismatch means "discard".
- *How do you prove the log was not edited?* Each entry contains the previous hash;
  `AuditLog.verify` recomputes the chain.
