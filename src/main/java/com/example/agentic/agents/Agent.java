package com.example.agentic.agents;

import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import java.util.List;
import java.util.Map;

/**
 * One unit of work in the SDLC. The orchestrator decides when an agent runs; the agent
 * does the work and either returns a result or signals what went wrong.
 */
public interface Agent {

    String name();

    Result run(Run run, Node node) throws Exception;

    /** label: short text on the graph; say: one line for people; output: context for later stages. */
    record Result(String label, String say, Map<String, Object> output) {}

    /** Temporary problem (network, flaky tool): the orchestrator retries with backoff. */
    class Transient extends RuntimeException {
        public Transient(String m) { super(m); }
    }

    /** The stage's exit gate failed. rollback=true means a code change is the likely cause. */
    class GateFailed extends RuntimeException {
        public final boolean rollback;
        public GateFailed(String m, boolean rollback) { super(m); this.rollback = rollback; }
    }

    /** The requirement is ambiguous: these questions need a human answer before going on. */
    class NeedsInput extends RuntimeException {
        public final List<Map<String, Object>> questions;
        public NeedsInput(List<Map<String, Object>> questions) { super("needs answers"); this.questions = questions; }
    }
}
