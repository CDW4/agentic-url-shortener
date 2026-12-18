package com.example.agentic.engine;

import com.example.agentic.engine.Node.State;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** The run's state as plain JSON for the web page and the API: graph, questions, approvals, metrics, log. */
final class RunView {

    private RunView() {}

    static Map<String, Object> of(Run run, Function<Node, List<String>> approvalReasons) {
        synchronized (run) {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", run.id);
            v.put("mode", run.mode);
            v.put("status", run.status == Run.Status.RUNNING ? "running" : run.status == Run.Status.DONE ? "done" : "failed");
            v.put("msg", run.message);
            v.put("say", run.say);
            v.put("order", List.copyOf(run.nodes.keySet()));
            Map<String, Object> nodes = new LinkedHashMap<>();
            Map<String, Object> waiting = new LinkedHashMap<>();
            for (Node x : run.nodes.values()) {
                nodes.put(x.id, Map.of("id", x.id, "deps", List.copyOf(x.deps), "st", STATES.get(x.state), "lab", x.label, "attempts", x.attempts, "agent", x.agent,
                        "detail", x.detail, "secs", x.state == State.RUNNING ? (int) ((System.nanoTime() - x.startedNanos) / 1_000_000_000L) : 0));
                if (x.state == State.WAITING && !x.id.equals("requirements")) waiting.put(x.id, approvalReasons.apply(x));
            }
            v.put("nodes", nodes);
            v.put("waiting", waiting);
            v.put("needs", run.needs);
            v.put("questions", run.questions);
            v.put("answers", run.answers);
            v.put("spec", run.spec);
            v.put("plan", run.plan);
            v.put("approvals", run.approvalLog);
            v.put("metrics", RunAnalytics.metrics(run));
            List<Map<String, Object>> events = run.audit.entries();
            v.put("events", events.subList(Math.max(0, events.size() - 200), events.size()));
            v.put("workspace", run.workspace.root().toString());
            return v;
        }
    }

    private static final Map<State, String> STATES = Map.of(State.IDLE, "idle", State.RUNNING, "run", State.WAITING, "wait",
            State.DONE, "ok", State.FAILED, "fail", State.STALE, "stale");
}
