# Run brownfield-1217-202435-198

Status: **done**

## Requirement

> Links should expire after a while. BUG-142: link preview bots inflate our click counts.

## Engineering problem

- Capabilities: [link_expiration, bot_filtering]
- Changes: [link_expiration, bot_filtering]
- Assumption: Existing behaviour not mentioned in the request must not change.

## Plan 1.0.0 to 1.1.0 (hash 32367cdd9c77)

- link_expiration (after design)
- bot_filtering after [link_expiration]
- Note: bot_filtering runs after link_expiration (needs LinkService.java)

## Codebase analysis

```json
{
  "routes" : [ "DELETE /api/v1/links/{code}", "GET /api/v1/links/{code}", "GET /api/v1/links/{code}/stats", "GET /{code}", "POST /api/v1/links" ],
  "impact" : [ {
    "change" : "link_expiration",
    "files" : 12,
    "modules" : [ "com.example.shortener.domain", "com.example.shortener.persistence", "com.example.shortener.service", "com.example.shortener.web" ],
    "endpoints" : [ "DELETE /api/v1/links/{code}", "GET /api/v1/links/{code}", "GET /api/v1/links/{code}/stats", "POST /api/v1/links" ],
    "tables" : [ "links" ],
    "testsToRerun" : [ "ApiTestSupport.java", "LinkApiIntegrationTest.java", "LinkRepositoryTest.java", "LinkServiceTest.java" ],
    "preflight" : "ok"
  }, {
    "change" : "bot_filtering",
    "files" : 4,
    "modules" : [ "com.example.shortener.service" ],
    "endpoints" : [ ],
    "tables" : [ ],
    "testsToRerun" : [ "LinkServiceTest.java" ],
    "preflight" : "ok"
  } ]
}
```

## Risks

```json
{
  "risks" : [ {
    "mitigation" : "Additive nullable column only; upgrade-path test with pre-existing rows; human approval gate.",
    "change" : "link_expiration",
    "risk" : "Schema migration on a live database"
  }, {
    "mitigation" : "Expiry evaluated on every resolve; covered by expiryIsEnforcedEvenWhenCached.",
    "change" : "link_expiration",
    "risk" : "Expired link served from cache"
  }, {
    "mitigation" : "Called out in the CHANGELOG and release notes for analytics consumers.",
    "change" : "bot_filtering",
    "risk" : "Historical counts are not corrected, so trends show a step down after release"
  }, {
    "mitigation" : "Conservative pattern list with browser negative tests; tuning is confined to one class.",
    "change" : "bot_filtering",
    "risk" : "A real browser with an unusual user agent is misclassified"
  }, {
    "mitigation" : "Full test suite and coverage gate; automatic rollback to the pre-implementation checkpoint",
    "change" : "all",
    "risk" : "A generated change compiles but breaks behaviour"
  }, {
    "mitigation" : "Policy scan plus SpotBugs/FindSecBugs before release; blocking severities stop the release",
    "change" : "all",
    "risk" : "An insecure pattern or secret slips into the code"
  } ]
}
```

## Stages

| Stage | State | Result | Attempts | Agent | Seconds |
|---|---|---|---|---|---|
| requirements | done | 2 changes planned | 1 | requirements.rules | 0.0 |
| risk_assessment | done | 6 risks | 1 | risk.register | 0.0 |
| codebase_analysis | done | pre-flight ok | 1 | analysis.codebase | 0.0 |
| design | done | 2 work items | 1 | design.planner | 0.0 |
| impl:link_expiration | done | applied | 1 | implement.recipe | 0.1 |
| impl:bot_filtering | done | applied | 1 | implement.recipe | 0.1 |
| integrate | done | compiles | 1 | verify.compile | 1.5 |
| tests | done | 94 pass, 96.5% | 2 | verify.tests | 20.6 |
| security_scan | done | 0 findings | 2 | security.rules | 0.0 |
| api_contract | done | no breaking change | 1 | verify.contract | 17.4 |
| docs | done | written | 1 | docs.writer | 0.1 |
| release_readiness | done | v1.1.0 | 1 | release.readiness | 0.0 |

## Approvals

- impl:link_expiration: approved by reviewer (plan 32367cdd9c77; High-impact change (schema, public API or core behaviour); Database schema migration (Flyway))
- release_readiness: approved by reviewer (plan 32367cdd9c77; Release sign-off (final quality control))
## Verification: tests

```json
{
  "failures" : 0,
  "tests" : 94,
  "coverage" : 96.5,
  "failed" : [ ]
}
```

## Verification: security_scan

```json
{
  "blocking" : 0,
  "findings" : [ ],
  "tool" : "security.rules"
}
```

## Verification: api_contract

```json
{
  "baseline" : true,
  "added" : [ ],
  "missing" : [ ],
  "operations" : [ "DELETE /api/v1/links/{code}", "GET /api/v1/links/{code}", "GET /api/v1/links/{code}/stats", "GET /{code}", "POST /api/v1/links" ],
  "breaking" : [ ]
}
```

## Metrics

```json
{
  "run_id" : "brownfield-1217-202435-198",
  "status" : "done",
  "nodes" : {
    "total" : 12,
    "succeeded" : 12
  },
  "success_rate" : {
    "failed_attempts" : 2,
    "node_executions" : 0.857,
    "attempts" : 14,
    "executions" : 14
  },
  "retries" : 1,
  "fallbacks" : 1,
  "rollbacks" : {
    "terminal" : 0,
    "automatic" : 0
  },
  "replans" : 0,
  "approvals" : {
    "decided" : 2,
    "requested" : 2,
    "reused" : 0
  },
  "mttr_seconds" : 10.6,
  "incidents" : [ {
    "what" : "transient",
    "fix" : "retry",
    "resolved" : true
  }, {
    "what" : "fallback",
    "fix" : "fallback agent",
    "resolved" : true
  } ],
  "latency_seconds" : 33.8,
  "node_seconds" : {
    "requirements" : 0.0,
    "risk_assessment" : 0.0,
    "codebase_analysis" : 0.0,
    "design" : 0.0,
    "impl:link_expiration" : 0.1,
    "impl:bot_filtering" : 0.1,
    "integrate" : 1.5,
    "tests" : 20.6,
    "security_scan" : 0.0,
    "api_contract" : 17.4,
    "docs" : 0.1,
    "release_readiness" : 0.0
  }
}
```

## Workspace history

```
18454b5 (HEAD -> main, tag: v1.1.0) docs: README, CHANGELOG, ADRs and API contract for 1.1.0
a107e93 feat(bot_filtering): BUG-142: link-preview bots counted as clicks
2dd2cf9 feat(link_expiration): Link expiration (TTL) - expired links return 410 Gone
e01a645 (tag: v1.0.0, tag: pre_implementation) existing service v1.0.0
93aa080 workspace created
```

Audit log: 38 entries, hash chain verified.
