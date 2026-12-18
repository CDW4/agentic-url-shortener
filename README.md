# Agentic Software Engineering System: URL Shortener

A Spring Boot application that takes a requirement in plain English and drives it through
the software lifecycle to a released, tested Java/Spring URL shortener:

```
request ─► requirements ─┬─► risk ──────────────┐
                         └─► code analysis* ────┴─► design ─► impl:<change> … (parallel where safe)
                                                                     │
                     release ◄─ docs ◄─┬─ tests ◄────────── integrate ◄┘
                    (sign-off)         ├─ security scan ◄──┤
                                       └─ API contract ◄───┘
* brownfield only
```

Agents do the work. The orchestrator decides what runs when, asks a person before risky
changes and before release, retries, falls back, rolls back or stops safely, re-plans when an
answer changes, and records every step in a hash-chained audit log.

Everything is Java 21 + Spring Boot 3: the engine, its agents and the service it generates.

## Run it

Needs Java 21, Gradle 8 and git.

```bash
gradle bootRun
```

Open http://localhost:8080. Type a request (or pick an example), answer any questions,
approve or reject each risky step, and when it is released, try the shortener on the same
page. "Something breaks" injects faults so you can watch the retry, fallback and rollback.

A real run compiles and tests the generated service with Gradle, so it takes about 30-60
seconds. Each run leaves `runs/<id>/` with:

| File | What |
|---|---|
| `workspace/` | The generated service: a git repository, one commit per agent action, a tag per release |
| `report.md` | Engineering summary of the run |
| `audit.jsonl` | Hash-chained audit log |
| `metrics.json` | Success rate, retries, fallbacks, rollbacks, re-plans, MTTR, latency |

To run the generated service: `cd runs/<id>/workspace && SHORTENER_APIKEYS=change-me gradle bootRun`
(port 8080, so stop this app first, or add `--args='--server.port=8081'`).

### Without the web page

```bash
curl -s -X POST localhost:8080/api/runs -H 'Content-Type: application/json' \
     -d '{"text": "Build a URL shortener where links can expire", "mode": "greenfield"}'
curl -s localhost:8080/api/runs/<id>                                   # state, graph, metrics
curl -s -X POST localhost:8080/api/runs/<id>/approvals/impl:core_storage \
     -H 'Content-Type: application/json' -d '{"approve": true, "by": "pat"}'
curl -s -X POST localhost:8080/api/runs/<id>/answers \
     -H 'Content-Type: application/json' -d '{"question": "traffic", "option": "rate_limiting", "by": "pat"}'
curl -s localhost:8080/api/runs/<id>/report                            # when finished
curl -s localhost:8080/api/runs/<id>/audit                             # entries + verified
```

`mode` is `greenfield` (empty project) or `brownfield` (start from an existing v1.0.0
service). `faults` (optional): `transient`, `unavailable`, `bad_change`, `bad_change_twice`.

## Tests

```bash
gradle test       # 14 engine tests, seconds (Gradle faked out)
gradle e2eTest    # the 4 scenarios for real, ~3 minutes; then scripts/export-examples.sh
```

## See the results without running anything

`examples/runs/{greenfield,brownfield,ambiguous,rollback}/`: the report, metrics, audit log
and git history of each scenario from a real run.

## Layout

| Path | What |
|---|---|
| `src/main/java/.../engine` | Orchestrator, run state, workspace (git), audit log, reports |
| `src/main/java/.../agents` | Requirements, risk, code analysis, design, implementation, integrate, tests, security, contract, docs, release |
| `src/main/java/.../policy` | Governance: approvals, change control, security/secret/compliance scans |
| `src/main/java/.../catalog` | Loads knowledge, recipes and policy |
| `src/main/java/.../verify` | Gradle runner and report parsing |
| `src/main/java/.../web` | REST API |
| `src/main/resources/static` | The web page |
| `catalog/` | `knowledge.yaml`, `policy.yaml`, `recipes/` (reviewed change sets with their code) |
| `docs/` | Architecture, scenarios, engineering summary, code tour |

## Documentation

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): components, orchestration model, control flow, key decisions
- [docs/SCENARIOS.md](docs/SCENARIOS.md): greenfield, brownfield, ambiguous, and the rollback drill
- [docs/ENGINEERING_SUMMARY.md](docs/ENGINEERING_SUMMARY.md): plan, testing, risks, trade-offs, assumptions, limitations
- [docs/INTERVIEW_GUIDE.md](docs/INTERVIEW_GUIDE.md): the 5-minute explanation: layers, flow, decisions
- [docs/CODE_TOUR.md](docs/CODE_TOUR.md): where to start reading the code
