package com.example.agentic.agents;

import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.engine.Workspace;
import com.example.agentic.policy.Finding;
import com.example.agentic.policy.Policy;
import com.example.agentic.verify.BuildTool;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Security and compliance scan. The primary agent runs SpotBugs + FindSecBugs and the policy
 * rules; the fallback runs the policy rules only, so a broken tool never blocks a release
 * silently or skips the scan.
 */
public class SecurityAgent implements Agent {

    private final BuildTool build;
    private final Policy policy;
    private final boolean useSpotbugs;

    public SecurityAgent(BuildTool build, Policy policy, boolean useSpotbugs) {
        this.build = build;
        this.policy = policy;
        this.useSpotbugs = useSpotbugs;
    }

    @Override
    public String name() { return useSpotbugs ? "security.spotbugs" : "security.rules"; }

    @Override
    public Result run(Run run, Node node) {
        List<Finding> findings = new ArrayList<>(policy.scan(run.workspace().files()));
        if (useSpotbugs) {
            if (run.faults().securityToolDown) throw new BuildTool.Unavailable("SpotBugs is unavailable (injected)");
            Path copy = run.workspace().snapshot();
            try {
                for (BuildTool.Bug b : build.spotbugs(copy)) {
                    String sev = b.priority() == 1 ? "high" : "medium";
                    findings.add(new Finding(b.type(), sev, b.className(), 0, "SpotBugs " + b.type(), policy.isAccepted(b.type(), b.className())));
                }
            } finally {
                Workspace.delete(copy);
            }
        }
        List<Finding> blocking = findings.stream().filter(policy::isBlocking).toList();
        Map<String, Object> out = Map.of("tool", name(), "findings", findings, "blocking", blocking.size());
        if (!blocking.isEmpty()) {
            throw new GateFailed(blocking.size() + " blocking finding(s): " + blocking.stream().map(f -> f.rule() + " in " + f.path()).toList(), true);
        }
        long accepted = findings.stream().filter(Finding::accepted).count();
        return new Result(findings.isEmpty() ? "0 findings" : "no blockers", "Security: " + findings.size() + " findings, "
                + accepted + " accepted in policy, none blocking (" + name() + ").", out);
    }
}
