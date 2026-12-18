package com.example.agentic;

import com.example.agentic.engine.Orchestrator;
import com.example.agentic.engine.Run;
import java.util.Map;

/** Test helper: drives a run like a person would, approving or answering when asked. */
final class Scenarios {

    private Scenarios() {}

    @SuppressWarnings("unchecked")
    static Map<String, Object> approveUntilDone(Orchestrator o, Run run, long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            Map<String, Object> v = o.view(run);
            if (!"running".equals(v.get("status"))) return v;
            for (String node : ((Map<String, Object>) v.get("waiting")).keySet()) {
                try {
                    o.decide(run.id(), node, true, "reviewer");
                } catch (IllegalArgumentException ignored) {
                    // already decided by a previous loop
                }
            }
            Thread.sleep(40);
        }
        throw new AssertionError("run did not finish: " + o.view(run).get("say"));
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> waitFor(Orchestrator o, Run run, java.util.function.Predicate<Map<String, Object>> until, long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            Map<String, Object> v = o.view(run);
            if (until.test(v)) return v;
            Thread.sleep(30);
        }
        throw new AssertionError("condition not reached: " + o.view(run).get("say"));
    }
}
