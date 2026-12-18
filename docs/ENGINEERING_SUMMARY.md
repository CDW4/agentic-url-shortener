# Engineering summary

## Outcome

A runnable Spring Boot prototype that turns a plain-English requirement into a reviewed,
tested, documented and signed-off Java/Spring URL shortener, under explicit orchestration
and governance. Four scenarios (greenfield, brownfield, ambiguous, rollback) run for real
with `gradle e2eTest`; the web page runs the same engine interactively.

## Plan and rationale

1. **Constrain what agents can produce.** Code comes from reviewed recipes; agents choose,
   order, apply and verify them. This makes the output production-quality and auditable, and
   puts the engineering effort where the assignment puts it: orchestration and governance.
2. **Make the orchestrator the only decision-maker.** Agents return results or typed
   problems (transient, unavailable, gate failed, needs input); the orchestrator decides.
3. **Make every step reversible and visible.** git checkpoints, generation counter, audit
   chain, metrics.
4. **Keep people in charge of the risky parts.** Policy decides which steps need a named
   person; approvals are bound to the exact plan.

## How the assignment maps to the code

| Requirement | Where |
|---|---|
| 1 Requirement understanding | `RequirementsAgent`, `catalog/knowledge.yaml`: capabilities, blocking/non-blocking questions, assumptions for vague words, out-of-scope items, refusal of unmappable requests |
| 2 Task decomposition | `DesignAgent`: work items ordered by dependencies, shared files and required files; `Orchestrator.expand` turns them into graph stages |
| 3 Codebase reasoning | `CodebaseAgent`: modules, endpoints, tables, tests to re-run, pre-flight of every edit |
| 4 Orchestration | `Orchestrator` (see [ARCHITECTURE.md](ARCHITECTURE.md)): graph, entry/exit gates, parallel paths and joins, context and lineage, approvals, retries, fallback, rollback, safe stop, policy, audit, metrics, re-planning |
| 5 Engineering output | `catalog/recipes/`, `ImplementationAgent`, `DocsAgent`: Java code, Flyway migrations, unit and integration tests, OpenAPI contract, README, CHANGELOG, ADRs |
| 6 Validation and risk control | `RiskAgent`, `IntegrateAgent`, `TestAgent`, `SecurityAgent`, `ContractAgent`, `policy.yaml` |
| 7 Controlled autonomy | approvals and release sign-off (`Orchestrator.decide`), autonomy limits in `policy.yaml` |
| 8 Final summary | `report.md` per run, this document |

## Testing approach

| Level | What | How |
|---|---|---|
| Engine | Control flow: approvals, reject, questions and re-plan, retry, fallback, rollback, terminal rollback, brownfield analysis, ordering, refusal | `OrchestratorTest` (9), Gradle replaced by `FakeBuildTool`; seconds |
| Guardrails | Approval rules, change control, security/secret/compliance scan, approver names, audit tamper detection | `PolicyTest` (5) |
| End to end | The four scenarios with real Gradle builds of the generated service | `EndToEndScenariosTest` (`gradle e2eTest`) |
| Generated service | 73-94 unit and integration tests per run, ≥ 85% line coverage gate, SpotBugs + FindSecBugs | Run by the engine's `tests` and `security_scan` stages |
| Web page | Basic, questions, reject and failure paths in a browser against the running app | Checked with Playwright during development |

## Risks and how they are validated

| Risk | Mitigation | Validated by |
|---|---|---|
| A change compiles but breaks behaviour | Tests gate; rollback to checkpoint; redo once; then safe stop | Rollback drill, `secondBadChange...` test |
| Agents write where they should not | Change control in design and again before each change is applied | `PolicyTest.agentsCannotTouchProtectedPaths` |
| Insecure code or secrets ship | Policy scan + SpotBugs; blocking severities stop the release | `PolicyTest.scanFinds...`, scenario reports |
| Breaking API change | Contract compared with the previous release | Brownfield scenario |
| Approval reused for something else | Approvals bound to the plan hash; release approval withdrawn on re-plan | Ambiguous scenario |
| Silent tampering with the record | Hash-chained audit log | `PolicyTest.editingAnAuditEntry...` |
| A flaky tool blocks or skips checks | Bounded retries; fallback scanner still scans | Brownfield scenario |
| Ambiguity guessed wrongly | Blocking questions; defaults only for non-blocking ones, written down | Ambiguous scenario |

## Assumptions

- Requests are about the URL shortener domain covered by the catalogue.
- One person (the reviewer) answers and approves; identity is the name given (no login).
- Gradle, Java 21 and git are installed where the engine runs.

## Limitations and trade-offs

- **Catalogue-bound.** Only capabilities with a reviewed recipe can be built; anything else
  is refused. This is deliberate (safety and quality over breadth).
- **Keyword requirements analysis.** Explainable and testable, but phrasing outside the
  triggers is missed.
- **No authentication on the engine's API or page.** Approver names are trusted. A real
  deployment needs SSO and roles.
- **Runs live in memory** while the app runs; their files persist in `runs/` but the app
  does not reload them after a restart.
- **One machine.** Verification runs Gradle locally; no queue or distributed workers.
- **The shortener on the web page is a browser stand-in** that shows only the features the
  run built; the real generated service is in `runs/<id>/workspace` and can be started with
  `gradle bootRun`.

## Use of AI assistance

Built with Claude (Anthropic) as a coding assistant, as the assignment allows. Design
decisions, scope and review were human-directed; all behaviour is covered by the tests above.

## Next steps

- Persist runs (database) and resume after restart.
- Authentication, roles and four-eyes approval for releases.
- Optional LLM analyst for requirements, constrained to the catalogue's schema.
- CI pipeline running `gradle test` on every push and `gradle e2eTest` nightly.
