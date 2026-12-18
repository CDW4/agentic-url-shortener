# Run greenfield-1217-202509-011

Status: **done**

## Requirement

> Build a URL shortener where links can expire.

## Engineering problem

- Capabilities: [core_service, link_expiration]
- Changes: [core_scaffold, core_domain, core_storage, core_api, link_expiration]

## Plan 0.0.0 to 1.0.0 (hash 28eb33d38e08)

- core_scaffold (after design)
- core_domain after [core_scaffold]
- core_storage after [core_scaffold]
- core_api after [core_domain, core_storage]
- link_expiration after [core_api, core_storage]
- Note: link_expiration runs after core_api (needs LinkService.java)
- Note: link_expiration runs after core_storage (needs LinkEntity.java)

## Risks

```json
{
  "risks" : [ {
    "mitigation" : "Release notes call it out as required configuration; value never logged.",
    "change" : "core_scaffold",
    "risk" : "Default visitor-hash salt used in production"
  }, {
    "mitigation" : "Scheme allow-list now; a reputation/blocklist check is a listed follow-up.",
    "change" : "core_domain",
    "risk" : "Shortener abused to disguise malicious destinations"
  }, {
    "mitigation" : "Indexed by (link_id, clicked_at); repository boundary allows batching or a queue later.",
    "change" : "core_storage",
    "risk" : "Click writes become the bottleneck under heavy traffic"
  }, {
    "mitigation" : "Short TTL (300 s default); shared cache or pub/sub invalidation when scaling out.",
    "change" : "core_api",
    "risk" : "Cache serves a deleted link from another instance for up to the TTL"
  }, {
    "mitigation" : "Additive nullable column only; upgrade-path test with pre-existing rows; human approval gate.",
    "change" : "link_expiration",
    "risk" : "Schema migration on a live database"
  }, {
    "mitigation" : "Expiry evaluated on every resolve; covered by expiryIsEnforcedEvenWhenCached.",
    "change" : "link_expiration",
    "risk" : "Expired link served from cache"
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
| requirements | done | 5 changes planned | 1 | requirements.rules | 0.0 |
| risk_assessment | done | 8 risks | 1 | risk.register | 0.0 |
| design | done | 5 work items | 1 | design.planner | 0.0 |
| impl:core_scaffold | done | applied | 2 | implement.recipe | 0.1 |
| impl:core_domain | done | applied | 2 | implement.recipe | 0.1 |
| impl:core_storage | done | applied | 2 | implement.recipe | 0.2 |
| impl:core_api | done | applied | 2 | implement.recipe | 0.1 |
| impl:link_expiration | done | applied | 2 | implement.recipe | 0.1 |
| integrate | done | compiles | 2 | verify.compile | 2.8 |
| tests | done | 81 pass, 96.4% | 2 | verify.tests | 50.5 |
| security_scan | done | 0 findings | 2 | security.spotbugs | 19.4 |
| api_contract | done | contract created | 2 | verify.contract | 43.5 |
| docs | done | written | 1 | docs.writer | 0.1 |
| release_readiness | done | v1.0.0 | 1 | release.readiness | 0.0 |

## Approvals

- impl:core_scaffold: approved by reviewer (plan 28eb33d38e08; Build or dependency change (supply chain); Authentication or credential configuration change)
- impl:core_storage: approved by reviewer (plan 28eb33d38e08; High-impact change (schema, public API or core behaviour); Database schema migration (Flyway))
- impl:core_api: approved by reviewer (plan 28eb33d38e08; High-impact change (schema, public API or core behaviour); Authentication or credential configuration change)
- impl:link_expiration: approved by reviewer (plan 28eb33d38e08; High-impact change (schema, public API or core behaviour); Database schema migration (Flyway))
- release_readiness: approved by reviewer (plan 28eb33d38e08; Release sign-off (final quality control))
## Verification: tests

```json
{
  "failures" : 0,
  "tests" : 81,
  "coverage" : 96.4,
  "failed" : [ ]
}
```

## Verification: security_scan

```json
{
  "blocking" : 0,
  "findings" : [ ],
  "tool" : "security.spotbugs"
}
```

## Verification: api_contract

```json
{
  "baseline" : false,
  "added" : [ ],
  "missing" : [ ],
  "operations" : [ "DELETE /api/v1/links/{code}", "GET /api/v1/links/{code}", "GET /api/v1/links/{code}/stats", "GET /{code}", "POST /api/v1/links" ],
  "breaking" : [ ]
}
```

## Metrics

```json
{
  "run_id" : "greenfield-1217-202509-011",
  "status" : "done",
  "nodes" : {
    "total" : 14,
    "succeeded" : 14
  },
  "success_rate" : {
    "failed_attempts" : 1,
    "node_executions" : 0.957,
    "attempts" : 23,
    "executions" : 23
  },
  "retries" : 0,
  "fallbacks" : 0,
  "rollbacks" : {
    "terminal" : 0,
    "automatic" : 1
  },
  "replans" : 0,
  "approvals" : {
    "decided" : 5,
    "requested" : 5,
    "reused" : 4
  },
  "mttr_seconds" : 26.8,
  "incidents" : [ {
    "what" : "rollback",
    "fix" : "rollback and redo",
    "resolved" : true
  } ],
  "latency_seconds" : 54.2,
  "node_seconds" : {
    "requirements" : 0.0,
    "risk_assessment" : 0.0,
    "design" : 0.0,
    "impl:core_scaffold" : 0.1,
    "impl:core_domain" : 0.1,
    "impl:core_storage" : 0.2,
    "impl:core_api" : 0.1,
    "impl:link_expiration" : 0.1,
    "integrate" : 2.8,
    "tests" : 50.5,
    "security_scan" : 19.4,
    "api_contract" : 43.5,
    "docs" : 0.1,
    "release_readiness" : 0.0
  }
}
```

## Workspace history

```
ad8a942 (HEAD -> main, tag: v1.0.0) docs: README, CHANGELOG, ADRs and API contract for 1.0.0
4e264df feat(link_expiration): Link expiration (TTL) - expired links return 410 Gone
db1ef41 feat(core_api): Link service, REST API, redirects, analytics and operational filters
5328f97 feat(core_storage): Persistence - JPA entities, repositories, Flyway migrations
547724d feat(core_domain): Domain rules - short codes, aliases, URL validation, errors
82124ba feat(core_scaffold): Spring Boot project scaffold, configuration and time source
c4ba41b (tag: pre_implementation) workspace created
```

Audit log: 65 entries, hash chain verified.
