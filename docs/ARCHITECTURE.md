# Architecture

## Components

| Component | Class | Responsibility |
|---|---|---|
| Orchestrator | `engine.Orchestrator` | Owns each run's graph; schedules stages; handles approvals, retries, fallback, rollback, safe stop, re-planning |
| Run state | `engine.Run`, `engine.Node` | Graph, answers, approvals, stage outputs (cross-stage context), counters |
| Workspace | `engine.Workspace` | The generated project as a git repository; checkpoints are tags |
| Audit log | `engine.AuditLog` | Append-only JSON lines, each entry hashed with the previous one |
| Analytics | `engine.RunAnalytics` | Reliability metrics: success rate, retries, fallbacks, rollbacks, re-plans, approvals, MTTR, latency |
| Page view | `engine.RunView` | The run's state as JSON for the page and the API |
| Reports | `engine.Reports` | `report.md` and `metrics.json` at the end of a run |
| Agents | `agents.*` | One stage of work each; no agent decides what runs next |
| Policy | `policy.Policy` | Approval rules, change control, security/secret/compliance patterns, release thresholds |
| Catalogue | `catalog.*` | Knowledge (phrases to capabilities), recipes (reviewed change sets), policy |
| Build tool | `verify.GradleBuildTool` | Compiles, tests, exports OpenAPI, runs SpotBugs on an isolated copy |
| API + page | `web.RunController`, `static/` | REST API and the web page |

## Orchestration model

A run is a **directed acyclic graph** of stages. The graph is built from the request and
then **expanded by the design stage**: design decides which `impl:<change>` stages exist and
in what order, so the graph depends on what upstream stages produced.

```
requirements ─► risk_assessment ─┐
            └─► codebase_analysis ┴─► design ─► impl:a ─► impl:c ─┐
                 (brownfield)                └► impl:b ───────────┴─► integrate ─┬► tests ─────────┐
                                                                                  ├► security_scan ┼─► docs ─► release_readiness
                                                                                  └► api_contract ─┘
```

### Life of a stage

```
IDLE ──entry gate──► RUNNING ──exit gate ok──► DONE
  ▲   (deps DONE,       │
  │    approval given,  ├─ Transient ──► FAILED ─(backoff)─► RUNNING     (bounded retries)
  │    budget left)     ├─ Unavailable ─────────────────────► RUNNING     (next agent: fallback)
  │                     ├─ NeedsInput ──► WAITING ─(answers)─► IDLE
  │                     └─ GateFailed ──► rollback (back to IDLE) or safe stop
  └── WAITING (approval) ──approve──┘          reject ──► safe stop
```

- **Entry gate** (`Orchestrator.tick`): all dependencies done; for risky stages a human
  approval for *this plan's hash*; error budget not exhausted; parallelism limit (3).
- **Exit gates** (in each agent): requirements map to the catalogue; design passes change
  control; each change applies cleanly; the project compiles; tests pass with coverage ≥ 85%;
  no blocking security findings; every declared API change is in the contract and nothing was
  removed; the changelog has the version; release finds every check passed.

### Sequential and parallel paths, synchronization

Design orders changes by their declared dependencies, by shared files (two changes editing
the same file never run together) and by required files (a change that needs a file runs
after the change that creates it). Independent changes run in parallel. `integrate` is the
join: it waits for every change. Tests, security scan and contract check then run in
parallel, each on its own copy of the workspace, and `docs` joins them.

### Cross-stage context and decision lineage

Every stage's output is stored on the run (`Run.outputs`) and read by later stages: design
reads the spec, the contract check reads the design's declared API changes, release reads
every verification result. Decisions are recorded with who made them: human answers in the
spec (`analytics: ... (decided by pat)`), design decisions per change (also written as ADRs
into the generated project), approvals with the plan hash they apply to. Each commit in the
workspace names the agent that made it.

### Human approval checkpoints

`catalog/policy.yaml` says what needs a person: high-impact changes, database migrations,
build/dependency changes, authentication changes, and every release. Approvals must come from
a named person (`agent`, `system`, ... are refused) and are bound to the plan's hash: if
re-planning changes the plan, approvals are asked again; if a rollback redoes the same plan,
the earlier approvals are reused and the reuse is logged.

### Retries, fallback, rollback, safe stop

| Problem | Response | Limit (policy) |
|---|---|---|
| Transient error | Retry with exponential backoff (0.5 s doubling, max 5 s) | 3 attempts per stage |
| Tool unavailable | Next agent for the stage (SpotBugs scanner → policy rules scanner) | Agents listed |
| Exit gate fails after code changed | `git reset --hard pre_implementation`, redo the changes | 1 cycle |
| Fails again, or a non-recoverable gate | Terminal rollback to the checkpoint, **safe stop** | - |
| Too many failures overall | Safe stop | Error budget 8 |
| Human rejects | Rollback to the checkpoint, safe stop, nothing released | - |

Results that arrive after a rollback, re-plan or stop are discarded (a generation counter),
so a stale success can never overwrite the current state.

### Policy guardrails

- **Change control:** agents may only write `src/**`, `config/**`, `docs/**`, build files,
  README and CHANGELOG; never `.git`, `.github`, the Gradle wrapper, `.env`, keys. File and
  line limits per change.
- **Security:** pattern rules (command execution, deserialization, SQL concatenation, weak
  random/hash, disabled TLS, open CORS) plus SpotBugs + FindSecBugs. Accepted findings need a
  written justification in the policy.
- **Secrets:** AWS keys, private keys, hard-coded credentials.
- **Compliance:** no raw client IPs in the schema or the logs.

### Observability and metrics

The audit log records every decision (run created with the policy hash, stage started and
finished, gate failed, approval requested/decided/reused, retry, fallback, rollback, re-plan,
safe stop). `AuditLog.verify` recomputes the chain; editing any line breaks it.
`metrics.json`: success rate of stage executions, attempts, retries, fallbacks, automatic and
terminal rollbacks, re-plans, approvals requested/decided/reused, MTTR (mean time from an
incident to its recovery), end-to-end latency and time per stage.

### Dynamic re-planning

If a person changes an answer after planning, the orchestrator increments the generation
(discarding in-flight work), resets the workspace to the checkpoint, withdraws the release
approval, marks every stage for re-execution and starts again from requirements. Design then
rebuilds the implementation stages for the new scope.

## Key decisions

| Decision | Why | Trade-off |
|---|---|---|
| Agents apply **reviewed recipes** instead of free-form code generation | Every line that can ship was reviewed and tested; output is deterministic and auditable | Only catalogued capabilities can be built; anything else is refused, not improvised |
| Keyword knowledge base for requirements | Predictable, explainable, testable | Less flexible than an LLM; ambiguity is caught by explicit triggers |
| git as the workspace, tags as checkpoints | Rollback is exact; history shows each agent's change | Needs git installed |
| Approvals bound to the plan hash | An approval cannot silently carry over to a different plan | People may be asked again after a re-plan |
| Verification on isolated copies | Parallel Gradle builds cannot interfere | Extra disk and time |
| In-memory run registry | Simple for a prototype | Runs are lost on restart (their files stay in `runs/`) |
| Build tool behind an interface | Engine logic tested in seconds with a fake | The fake must be kept in line with Gradle's outputs |
