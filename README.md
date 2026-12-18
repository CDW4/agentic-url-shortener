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
3. Click **Approve** on each step it asks about (it really builds and tests the app: the first build on a computer downloads libraries and takes a few minutes at most, later runs are faster; a timer on each step shows progress).
   Click **Reject** instead and it rolls back and pauses safely. **Stop** pauses a run at any time. A paused run always offers **Continue from this step** or **Start over**.
4. It opens **Try your app**: shorten a link and click it.

Try **Something breaks** to watch it retry, fall back and roll back.

If it won't start:

| You see | Do this |
|---|---|
| A Java version error | Use Java 17 or newer: set `JAVA_HOME`, or pick the JDK in your IDE |
| `Failed to clean up stale outputs` (Windows) | Close other running copies, run `./gradlew --stop`, delete `build`, try again. Cloning outside OneDrive (e.g. `C:\dev`) avoids sync locks |
| `Port 8080 was already in use` | `./gradlew bootRun --args='--server.port=8081'` |

**In an IDE** (run configurations included; select a Java 17+ JDK):
IntelliJ: **File → Open** the folder, then pick **Run the app** in the run menu.
VS Code: **Open Folder**, accept the recommended Java extensions, then **Run and Debug → Run the app**.

## Architecture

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

An orchestrator runs the stages as a dependency graph. A stage starts when its dependencies
are done, any required approval is given and the error budget allows it (at most 3 run at
once); it finishes only if its check passes (compiles, tests and coverage, no blocking
findings, compatible API). Each change is a git commit; the last good point is a git tag.
Risky changes wait for a named person; a rejection or a failed check rolls back and pauses safely, and **Continue**
carries on from that step. Every step goes to a tamper-evident audit log.

**Components.** The controller receives, the orchestrator decides, the agents do the work,
the policy says what is allowed.

| Package | What |
|---|---|
| `web` | REST API and the web page |
| `engine` | `Orchestrator` (decisions), `Run`/`Node` (state), `Workspace` (git), `AuditLog`, `RunAnalytics` (metrics), `Reports` |
| `agents` | One class per stage. Agents report results or problems and never choose what runs next |
| `policy` | Approval rules, change control, security, secret and compliance checks |
| `catalog` | Loads `catalog/`: `knowledge.yaml` (phrases to capabilities), `policy.yaml`, `recipes/` (reviewed changes and their code) |
| `verify` | Runs Gradle: compile, tests and coverage, OpenAPI export, SpotBugs |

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
| Agents apply reviewed recipes; no language model generates code | In a regulated setting what ships must be predictable and reviewable, so the intelligence is in the orchestration (planning, gating, recovery) | Only builds what the catalogue covers; anything else is refused, not improvised. A model could sit behind the requirements agent's interface later |
| One orchestrator makes every decision | One place to answer "why did this happen?" | It's the largest class |
| git workspace, tags as checkpoints | Rollback is exact; each commit names the agent that made it | Needs git |
| Approvals tied to a hash of the plan | An approval can't carry over to a different plan | People may be asked again after a re-plan |
| Build tool behind an interface | Real Gradle in runs; a fake in unit tests, so they finish in seconds | The fake must match Gradle's output |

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

## Scenarios

Each scenario ran for real: Gradle generated, compiled and tested the service. The report,
metrics, audit log and git history of each are in [`examples/runs/`](examples/runs). Your own
runs are saved in `~/.agentic-sdlc/runs/<id>/`.

| Scenario | Request | Shows | Tests | Coverage | Recovery |
|---|---|---|---|---|---|
| [Greenfield](examples/runs/greenfield) | "Build a URL shortener: paste a long link, get a short one, with an optional custom ending and click counts." | Empty project to v1.0.0, 4 approvals | 73 pass | 96.2% | - |
| [Brownfield](examples/runs/brownfield) | "Links should expire after a while. BUG-142: link preview bots inflate our click counts." | Analyses existing v1.0.0; a feature plus a bug fix; API stays compatible; released as v1.1.0 | 94 pass | 96.5% | 1 retry, 1 fallback |
| [Refactor](examples/runs/refactor) | "Refactor LinkService: pull the daily click counting into its own class. No behaviour change." | Moves code into a new tested class; the API contract must stay identical; released as v1.0.1 | 75 pass | 96.2% | - |
| [Tests + docs](examples/runs/tests-docs) | "Support keeps asking why aliases are refused. Document the alias rules and test each one." | Adds a guide for API users and one test per rule; guardrails allow only test and doc files; API identical; v1.0.1 | 81 pass | 96.2% | - |
| [Ambiguous](examples/runs/ambiguous) | "We need to handle way more traffic, have better analytics, and it should be secure too." | Asks questions, writes down defaults, lists out-of-scope items, re-plans when an answer changes | 86 pass | 96.9% | 1 re-plan |
| [Rollback](examples/runs/rollback) | "Build a URL shortener where links can expire." plus a planted bad change | A test fails, it rolls back, redoes the work with the same approvals, and passes | 81 pass | 96.4% | 1 rollback |

## Testing

| Level | What | Command |
|---|---|---|
| Engine and guardrails | Approvals, reject and resume, questions and re-plan, retry, fallback, rollback, refactor and tests/docs rules, approval and path policy, security and secret scans, audit tampering | `./gradlew test` (seconds) |
| End to end | The 6 scenarios above with real Gradle builds | `./gradlew e2eTest` (~6 min) |
| Generated service | 73–94 tests per run, coverage gate of 85%, SpotBugs + FindSecBugs | run by the engine |

CI on every push (about 3 minutes, in parallel): unit tests on Java 17, 21, 25 and Windows; each scenario as its own real run, plus scenario runs on Java 17, 25 and Windows.

## Limitations and next steps

- **Catalogue-bound:** builds only what has a reviewed recipe; safety over breadth.
- **Keyword requirements:** explainable and testable, but phrasing outside known triggers is missed.
- **No login:** approver names are trusted; a real deployment needs SSO and roles.
- **Single machine, in memory:** runs aren't reloaded after a restart.
- **Demo shortener:** the one on the page runs in the browser; the real generated service is in the run's `workspace/`.

Next: persist runs, add login and two-person release approval, optionally a model-backed requirements agent.

## Use of AI assistance

Built with Claude as a coding assistant, as the brief allows. I directed the scope, design
and review. All behaviour is covered by the tests above.

## Rights

Submitted for evaluation of my candidacy; all rights retained by me. See [LICENSE](LICENSE).
