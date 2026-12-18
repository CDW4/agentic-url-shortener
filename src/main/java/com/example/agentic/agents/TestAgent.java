package com.example.agentic.agents;

import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.engine.Workspace;
import com.example.agentic.policy.Policy;
import com.example.agentic.verify.BuildTool;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Runs the unit and integration tests. Exit gate: no failures and line coverage at the policy minimum. */
@Component
public class TestAgent implements Agent {

    private final BuildTool build;
    private final Policy policy;

    public TestAgent(BuildTool build, Policy policy) {
        this.build = build;
        this.policy = policy;
    }

    @Override
    public String name() { return "verify.tests"; }

    @Override
    public Result run(Run run, Node node) {
        if (run.faults().transientTests.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
            throw new Transient("test runner lost its connection (injected)");
        }
        Path copy = run.workspace().snapshot();
        try {
            BuildTool.TestReport t = build.test(copy);
            Map<String, Object> out = Map.of("tests", t.tests(), "failures", t.failures(), "coverage", t.lineCoverage(), "failed", t.failed());
            if (t.failures() > 0) throw new GateFailed(t.failures() + " test(s) failing: " + String.join(", ", t.failed()), true);
            if (t.lineCoverage() < policy.minCoverage()) {
                throw new GateFailed("Line coverage " + t.lineCoverage() + "% is below the policy minimum of " + policy.minCoverage() + "%", true);
            }
            return new Result(t.tests() + " pass, " + t.lineCoverage() + "%", t.tests() + " tests pass; line coverage " + t.lineCoverage() + "%.", out);
        } finally {
            Workspace.delete(copy);
        }
    }
}
