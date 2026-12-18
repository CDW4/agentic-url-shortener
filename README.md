# Agentic Software Engineering System: URL Shortener

A Spring Boot app that takes a plain-English request and runs it through the software
lifecycle, from requirements to a released, tested Java/Spring URL shortener. Agents do the
work. An orchestrator decides what runs next. A person approves the risky steps and signs off
the release.

## Quick start

Needs **Java 17 or newer** (tested on 17, 21 and 25; check with `java -version`) and **git**.
Nothing else: the Gradle wrapper downloads Gradle 9 on the first run (about a minute).

```bash
git clone https://github.com/CDW4/agentic-url-shortener.git
cd agentic-url-shortener
./gradlew bootRun            # Windows: gradlew.bat bootRun
```

1. Open http://localhost:8080.
2. Click **Basic**, then **Build it**.
3. Click **Approve** on each step it asks about (about a minute; it really builds and tests the app).
   Click **Reject** instead and it rolls back and stops safely; **Resume from this step** carries on.
4. When it says your app is ready, shorten a link and click it.

Try **Something breaks** to watch it retry, fall back and roll back. Tests: `./gradlew test`
(seconds) or `./gradlew e2eTest` (all 6 scenarios with real builds, ~6 min).

If it won't start:

| You see | Do this |
|---|---|
| `Unsupported class file major version` or a Java version error | Use Java 17 or newer: set `JAVA_HOME` to that JDK, or pick it in your IDE |
| `Port 8080 was already in use` | `./gradlew bootRun --args='--server.port=8081'` and open port 8081 |

### In an IDE

Both need a **Java 17+ JDK** selected for the project (in IntelliJ also check **Settings → Build Tools → Gradle → Gradle JVM**). Run configurations are included.

| | IntelliJ IDEA (Community or Ultimate) | VS Code |
|---|---|---|
| Open | **File → Open**, pick the project folder, trust it, let Gradle import | **File → Open Folder**, install the recommended Java and Spring extensions when asked |
| Run the app | Pick **Run the app** in the top-right run menu, then ▶ | **Run and Debug** panel → **Run the app** → ▶ |
| Tests | **Unit tests** or **End-to-end scenarios** in the same menu | `./gradlew test` in the terminal (the **Testing** panel also runs the slow end-to-end tests) |

Then open http://localhost:8080 as above. If you run `AgenticApplication` another way, set the
working directory to the project folder (it reads `catalog/` and writes `runs/` from there).

## How it works

```mermaid
flowchart TD
    A[Request] --> B[Understand it]
    B --> C[Plan the changes]
    C --> D([Person approves risky changes])
    D --> E[Build the changes]
    E --> F[Tests] & G[Security] & H[API contract]
    F & G & H --> I[Docs]
    I --> J([Person signs off])
    J --> K[Release]
```

1. **Requirements** turns the text into known capabilities. If something is unclear, it asks.
2. **Design** decides the changes and their order, and adds them to the graph.
3. Risky changes **wait for a person**. Approve and the change runs; reject and the run rolls back and stops safely, then **Resume** carries on from that step
   with your earlier approvals still valid.
4. Each change is applied and committed to git. Independent changes run in parallel.
5. **Integrate** compiles the project. **Tests**, **security** and **API contract** then run in parallel.
6. **Docs**, then **release** after sign-off: a git tag, a report and metrics.

If something fails, the orchestrator retries it, switches to a backup tool, rolls back to a
checkpoint, or stops safely. Every step is written to an audit log that shows any edit.

## How it meets the brief

| Requirement | How |
|---|---|
| 1. Requirement understanding | Maps text to capabilities; asks about unclear points; writes down assumptions; lists out-of-scope items; refuses what it can't build |
| 2. Task decomposition | Design orders changes by dependency, shared files and required files |
| 3. Codebase reasoning | For existing code: finds affected modules, endpoints, tables and tests, and checks every edit before applying it |
| 4. Orchestration | Dependency graph with entry and exit gates, parallel paths and joins, shared context, approvals, retries, fallback, rollback, safe stop, policy, audit log, metrics, re-planning |
| 5. Engineering output | Java code, database migrations, unit and integration tests, OpenAPI contract, README, CHANGELOG, design records |
| 6. Validation and risk | Risk register; gates for compile, tests (≥ 85% coverage), security, secrets and API compatibility |
| 7. Controlled autonomy | Policy decides what needs a named person; approvals are tied to the exact plan |
| 8. Engineering summary | This README, plus a `report.md` for every run |

## Architecture

Four layers, like any Spring app: **the controller receives, the orchestrator decides, the
agents do the work, the policy says what is allowed.**

| Package | What |
|---|---|
| `web` | REST API and the web page |
| `engine` | `Orchestrator` (decisions), `Run`/`Node` (state), `Workspace` (git), `AuditLog`, `RunAnalytics` (metrics), `Reports` |
| `agents` | One class per stage. Agents report results or problems and never choose what runs next |
| `policy` | Approval rules, change control, security, secret and compliance checks |
| `catalog` | Loads `catalog/`: `knowledge.yaml` (phrases to capabilities), `policy.yaml`, `recipes/` (reviewed changes and their code) |
| `verify` | Runs Gradle: compile, tests and coverage, OpenAPI export, SpotBugs |

**Life of a stage.** The entry gate needs: dependencies done, approval if the step is risky,
error budget left, and fewer than 3 stages running. The exit gate needs the stage's check to
pass, for example the code compiles, tests pass, or there are no blocking findings.

**When things go wrong**

| Problem | Response | Limit |
|---|---|---|
| Temporary error | Retry, waiting longer each time | 3 attempts |
| Tool unavailable | Backup agent (SpotBugs → rules scanner) | - |
| A check fails after code changed | `git reset` to the checkpoint and redo | 1 time |
| Fails again, or a person rejects | Roll back and stop safely; nothing is released | After a reject, a person can resume from that step |
| Someone changes an answer | Discard the plan and re-plan; earlier approvals are withdrawn | - |
| Too many failures | Safe stop | 8 errors |

**Key decisions**

| Decision | Why | Trade-off |
|---|---|---|
| Agents apply reviewed recipes instead of free-form generated code | Every line that can ship was reviewed and tested; runs are repeatable and auditable | Only builds what the catalogue covers; anything else is refused, not improvised |
| One orchestrator makes every decision | One place to answer "why did this happen?" | It's the largest class |
| git workspace, tags as checkpoints | Rollback is exact; each commit names the agent that made it | Needs git |
| Approvals tied to a hash of the plan | An approval can't carry over to a different plan | People may be asked again after a re-plan |
| Build tool behind an interface | Real Gradle in runs; a fake in unit tests, so they finish in seconds | The fake must match Gradle's output |

### Why the agents use no language model

This was a deliberate choice. In a regulated setting, what ships has to be predictable and
reviewable. Here the intelligence is in the orchestration: planning, ordering, gating,
recovery and governance. A language model could replace the requirements agent behind the
same interface, with its output limited to the catalogue's capabilities, without changing
the engine.

## Scenarios

Each scenario ran for real: Gradle compiled and tested the generated service. The report,
metrics, audit log and git history for each one are in [`examples/runs/`](examples/runs).

```mermaid
%%{init: {"themeVariables": {"xyChart": {"plotColorPalette": "#4f46e5"}}}}%%
xychart-beta
    title "Tests passing per scenario"
    x-axis [Greenfield, Brownfield, Refactor, Tests + docs, Ambiguous, Rollback]
    y-axis "Tests" 0 --> 100
    bar [73, 94, 75, 81, 86, 81]
```

| Scenario | Request | Shows | Tests | Coverage | Recovery |
|---|---|---|---|---|---|
| [Greenfield](examples/runs/greenfield) | "Build a URL shortener: paste a long link, get a short one, with an optional custom ending and click counts." | Empty project to v1.0.0, 4 approvals | 73 pass | 96.2% | - |
| [Brownfield](examples/runs/brownfield) | "Links should expire after a while. BUG-142: link preview bots inflate our click counts." | Analyses existing v1.0.0; a feature plus a bug fix; API stays compatible; released as v1.1.0 | 94 pass | 96.5% | 1 retry, 1 fallback |
| [Refactor](examples/runs/refactor) | "Refactor LinkService: pull the daily click counting into its own class. No behaviour change." | Moves code into a new tested class; the API contract must stay identical; released as v1.0.1 | 75 pass | 96.2% | - |
| [Tests + docs](examples/runs/tests-docs) | "Support keeps asking why aliases are refused. Document the alias rules and test each one." | Adds a guide for API users and one test per rule; guardrails allow only test and doc files; API identical; v1.0.1 | 81 pass | 96.2% | - |
| [Ambiguous](examples/runs/ambiguous) | "We need to handle way more traffic, have better analytics, and it should be secure too." | Asks questions, writes down defaults, lists out-of-scope items, re-plans when an answer changes | 86 pass | 96.9% | 1 re-plan |
| [Rollback](examples/runs/rollback) | "Build a URL shortener where links can expire." plus a planted bad change | A test fails, it rolls back, redoes the work with the same approvals, and passes | 81 pass | 96.4% | 1 rollback |

## More on running

Each run is saved in `runs/<id>/`: `workspace/` (the generated service as a git repository),
`report.md`, `audit.jsonl` and `metrics.json`. To start the generated service:
`cd runs/<id>/workspace && SHORTENER_APIKEYS=change-me ../../../gradlew bootRun --args='--server.port=8081'`.

The same is available without the page: `POST /api/runs`, `GET /api/runs/{id}`,
`POST /api/runs/{id}/approvals/{stage}`, `POST /api/runs/{id}/answers`,
`GET /api/runs/{id}/report` and `GET /api/runs/{id}/audit`.

## Testing

| Level | What | Command |
|---|---|---|
| Engine | Approvals, reject and resume, questions and re-plan, retry, fallback, rollback, terminal rollback, brownfield, refactor, tests/docs only, ordering, refusal | `./gradlew test` (seconds) |
| Guardrails | Approval rules, protected paths, security and secret scans, approver names, audit tamper detection | `./gradlew test` |
| End to end | The 6 scenarios above with real Gradle builds | `./gradlew e2eTest` (~6 min) |
| Generated service | 73–94 tests per run, a coverage gate of 85% or more, SpotBugs + FindSecBugs | run by the engine |

CI on GitHub Actions runs both suites on every push.

## Risks, assumptions and limitations

- **Catalogue-bound:** it builds only what has a reviewed recipe. That's deliberate: safety over breadth.
- **Keyword requirements:** explainable and testable, but phrasing outside the known triggers is missed.
- **No login:** approver names are trusted. A real deployment needs SSO and roles.
- **Single machine, in memory:** runs aren't reloaded after a restart (their files stay in `runs/`).
- **Demo shortener:** the shortener on the page runs in the browser to show what was built. The real generated service is in `runs/<id>/workspace`.

**Next steps:** persist runs, add login and two-person release approval, and an optional
model-backed requirements agent.

## Use of AI assistance

Built with Claude as a coding assistant, as the brief allows. I directed the scope, design
and review. All behaviour is covered by the tests above.

## Rights

Submitted for evaluation of my candidacy; all rights retained by me. See [LICENSE](LICENSE).
