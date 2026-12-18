# Scenarios

Each scenario ran for real with `gradle e2eTest`: Gradle compiled and tested the generated
service. Results are in `examples/runs/<scenario>/` (report, metrics, audit log, git history).
Approvals were given by a named reviewer in the test; on the web page you give them.

| Scenario | Request | What it shows | Generated tests | Coverage | Approvals | Recovery | Time |
|---|---|---|---|---|---|---|---|
| Greenfield | "Build a URL shortener: paste a long link, get a short one, with an optional custom ending and click counts." | Full lifecycle from nothing to v1.0.0 | 73 pass | 96.2% | 4 | - | 37 s |
| Brownfield | "Links should expire after a while. BUG-142: link preview bots inflate our click counts." (+ faults) | Code analysis of an existing v1.0.0, enhancement + bug fix, backward-compatible contract; a transient error retried and a tool outage handled by fallback | 94 pass | 96.5% | 2 | 1 retry, 1 fallback, MTTR 10.6 s | 34 s |
| Ambiguous | "Build a URL shortener. We need to handle way more traffic, have better analytics, and it should be secure too." | Clarifying questions, defaults for non-blocking ones, out-of-scope items, a change of mind mid-run and re-planning | 86 pass | 96.9% | 5 of 6 (1 withdrawn by the re-plan) | 1 re-plan | 28 s |
| Rollback drill | "Build a URL shortener where links can expire." (+ bad change) | A change that compiles but breaks a test; tests gate fails; rollback to the checkpoint; redo with the same approvals | 81 pass | 96.4% | 5 (4 reused) | 1 rollback, MTTR 26.8 s | 54 s |

## 1. Greenfield

- **Decomposition:** requirements maps the text to the core service (4 changes); risk
  register (6 risks); design orders scaffold → domain → storage → API.
- **Orchestration:** approvals for scaffold (build change), storage (database migration) and
  API (authentication); integrate joins; tests, security and contract run in parallel.
- **Validation:** compiles; 73 tests pass with 96.2% line coverage; SpotBugs + policy scan
  clean; OpenAPI contract created; release signed off; tagged `v1.0.0`.

## 2. Brownfield

- Starts from an existing v1.0.0 service (tagged, with its API contract).
- **Codebase reasoning:** for each change, the modules (packages), endpoints, tables and
  existing tests to re-run, plus a pre-flight that every edit anchor matches exactly once.
- **Decomposition:** link expiration (enhancement, database migration, needs approval) and
  bot filtering (bug fix, no approval); design orders them because both edit the same files.
- **Reliability:** the first test attempt hits an injected transient error and is retried;
  SpotBugs is "down", so the fallback scanner runs the policy rules.
- **Validation:** 94 tests; the contract check compares with v1.0.0: operations added, none
  removed. Released as `v1.1.0` (minor version: new behaviour, backward compatible).

## 3. Ambiguous

- "Way more traffic" and "better analytics" are **blocking** questions; "secure too" is not
  blocking, so its default (security headers) is assumed and written down.
- Horizontal scaling is listed **out of scope** with the reason (needs infrastructure).
- The vague words ("better", "secure", "way more") are recorded as assumptions.
- After planning, the product owner changes analytics from unique visitors to campaign
  tracking: the run **re-plans**, the pending approval is withdrawn, and the new plan is
  approved and built.

## 4. Rollback drill

- The last change is made to carry a failing test (fault injection).
- The tests gate fails; the orchestrator resets the workspace to `pre_implementation`,
  redoes every change (the 4 approvals are **reused** because the plan is unchanged) and the
  second time everything passes.
- With `bad_change_twice`, the second failure ends in a **terminal rollback and safe stop**
  (covered by `OrchestratorTest.secondBadChangeEndsInTerminalRollbackAndSafeStop`).

## Reproduce

```bash
gradle e2eTest && scripts/export-examples.sh
```

or use the web page: the examples "Basic", "Busy and secure", "Expiring links" and
"Something breaks" follow the same paths.
