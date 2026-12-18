package com.example.agentic.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

/** Writes the run's engineering summary (report.md) and metrics.json next to its audit log. */
final class Reports {

    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private Reports() {}

    static void write(Run run, Map<String, Object> metrics) {
        StringBuilder r = new StringBuilder();
        r.append("# Run ").append(run.id).append("\n\n");
        r.append("Status: **").append(run.status.name().toLowerCase()).append("**")
                .append(run.message.isEmpty() ? "" : " - " + run.message).append("\n\n");
        r.append("## Requirement\n\n> ").append(run.text).append("\n\n");
        if (!run.questions.isEmpty()) {
            r.append("## Clarifying questions\n\n");
            for (Map<String, Object> q : run.questions) {
                Run.Answer a = run.answers.get((String) q.get("id"));
                r.append("- ").append(q.get("q")).append(" **").append(a == null ? "default: " + q.get("default") : a.option() + "** (" + a.by() + ")").append(a == null ? "**" : "").append('\n');
            }
            r.append('\n');
        }
        if (run.spec != null) {
            r.append("## Engineering problem\n\n- Capabilities: ").append(run.spec.capabilities()).append("\n- Changes: ").append(run.spec.recipes()).append('\n');
            run.spec.decisions().forEach(d -> r.append("- Decision: ").append(d).append('\n'));
            run.spec.assumptions().forEach(a -> r.append("- Assumption: ").append(a).append('\n'));
            run.spec.outOfScope().forEach(o -> r.append("- Out of scope: ").append(o.get("item")).append(" - ").append(o.get("reason")).append('\n'));
            r.append('\n');
        }
        if (run.plan != null) {
            r.append("## Plan ").append(run.plan.fromVersion()).append(" to ").append(run.plan.version()).append(" (hash ").append(run.plan.hash()).append(")\n\n");
            run.plan.items().forEach(w -> r.append("- ").append(w.recipe()).append(w.after().isEmpty() ? " (after design)" : " after " + w.after()).append('\n'));
            run.plan.notes().forEach(n -> r.append("- Note: ").append(n).append('\n'));
            r.append('\n');
        }
        appendOutput(r, run, "codebase_analysis", "Codebase analysis");
        appendOutput(r, run, "risk_assessment", "Risks");
        r.append("## Stages\n\n| Stage | State | Result | Attempts | Agent | Seconds |\n|---|---|---|---|---|---|\n");
        for (Node n : run.nodes.values()) {
            r.append("| ").append(n.id).append(" | ").append(n.state.name().toLowerCase()).append(" | ").append(n.label).append(" | ")
                    .append(n.attempts).append(" | ").append(n.agent).append(" | ").append(String.format("%.1f", n.seconds)).append(" |\n");
        }
        r.append("\n## Approvals\n\n");
        if (run.approvalLog.isEmpty()) r.append("- none\n");
        for (Run.Approval a : run.approvalLog) {
            r.append("- ").append(a.node()).append(": ").append(a.approved() ? "approved" : "rejected").append(" by ").append(a.by())
                    .append(" (plan ").append(a.planHash()).append("; ").append(String.join("; ", a.reasons())).append(")\n");
        }
        for (String stage : List.of("tests", "security_scan", "api_contract")) appendOutput(r, run, stage, "Verification: " + stage);
        r.append("## Metrics\n\n```json\n");
        try {
            r.append(JSON.writeValueAsString(metrics));
            r.append("\n```\n\n## Workspace history\n\n```\n").append(run.workspace.log()).append("```\n\n");
            boolean ok = AuditLog.verify(run.dir.resolve("audit.jsonl"));
            r.append("Audit log: ").append(run.audit.entries().size()).append(" entries, hash chain ").append(ok ? "verified" : "BROKEN").append(".\n");
            Files.writeString(run.dir.resolve("report.md"), r.toString());
            Files.writeString(run.dir.resolve("metrics.json"), JSON.writeValueAsString(metrics));
        } catch (IOException e) {
            run.audit.add("orchestrator", "report_failed", "", e.getMessage());
        }
    }

    private static void appendOutput(StringBuilder r, Run run, String stage, String title) {
        Map<String, Object> out = run.outputs.get(stage);
        if (out == null || out.isEmpty()) return;
        try {
            r.append("## ").append(title).append("\n\n```json\n").append(JSON.writeValueAsString(out)).append("\n```\n\n");
        } catch (IOException e) {
            r.append("## ").append(title).append("\n\n(unprintable)\n\n");
        }
    }
}
