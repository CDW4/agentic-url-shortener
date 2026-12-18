package com.example.agentic.engine;

import com.example.agentic.engine.Node.State;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reliability metrics for one run: success rate, attempts, retries, fallbacks, rollbacks,
 * re-plans, approvals, mean time to recover (MTTR), end-to-end latency and time per stage.
 * Written to metrics.json and shown on the page.
 */
final class RunAnalytics {

    private RunAnalytics() {}

    static Map<String, Object> metrics(Run run) {
        synchronized (run) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("run_id", run.id);
            m.put("status", run.status.name().toLowerCase());
            m.put("nodes", Map.of("total", run.nodes.size(), "succeeded", run.nodes.values().stream().filter(x -> x.state == State.DONE).count()));
            m.put("success_rate", Map.of(
                    "node_executions", run.executions == 0 ? 1.0 : Math.round(1000.0 * run.okExecutions / run.executions) / 1000.0,
                    "executions", run.executions, "attempts", run.attempts, "failed_attempts", run.failedAttempts));
            m.put("retries", run.retries);
            m.put("fallbacks", run.fallbacks);
            m.put("rollbacks", Map.of("automatic", run.rollbacks, "terminal", run.terminalRollbacks));
            m.put("replans", run.replans);
            m.put("approvals", Map.of("requested", run.approvalsRequested, "decided", run.approvalsDecided, "reused", run.approvalsReused));
            List<Double> ttr = run.incidents.stream().filter(i -> i.closedNanos() != null).map(i -> (i.closedNanos() - i.openedNanos()) / 1e9).toList();
            m.put("mttr_seconds", ttr.isEmpty() ? null : Math.round(10 * ttr.stream().mapToDouble(d -> d).average().orElse(0)) / 10.0);
            m.put("incidents", run.incidents.stream().map(i -> Map.of("what", i.what(), "fix", i.fix(), "resolved", i.closedNanos() != null)).toList());
            long end = run.endedNanos == null ? System.nanoTime() : run.endedNanos;
            m.put("latency_seconds", Math.round((end - run.startedNanos) / 1e8) / 10.0);
            Map<String, Double> per = new LinkedHashMap<>();
            run.nodes.values().forEach(x -> per.put(x.id, Math.round(x.seconds * 10) / 10.0));
            m.put("node_seconds", per);
            return m;
        }
    }
}
