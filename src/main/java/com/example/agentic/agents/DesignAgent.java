package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Plan;
import com.example.agentic.engine.Plan.WorkItem;
import com.example.agentic.engine.Run;
import com.example.agentic.policy.Policy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Turns the spec into ordered work items. A change runs after the changes it depends on and
 * after any earlier change that edits the same file (so parallel work never collides).
 * Checks change control before anything is written.
 */
@Component
public class DesignAgent implements Agent {

    private final Catalog catalog;
    private final Policy policy;

    public DesignAgent(Catalog catalog, Policy policy) {
        this.catalog = catalog;
        this.policy = policy;
    }

    @Override
    public String name() { return "design.planner"; }

    @Override
    public Result run(Run run, Node node) {
        List<String> planned = run.spec().recipes();
        List<WorkItem> items = new ArrayList<>();
        List<String> notes = new ArrayList<>(), violations = new ArrayList<>();
        Map<String, Set<String>> touched = new LinkedHashMap<>();
        Set<String> kinds = new HashSet<>();
        for (String id : planned) {
            Recipe r = catalog.recipe(id);
            kinds.add(r.kind());
            List<String> after = new ArrayList<>(r.dependsOn().stream().filter(planned::contains).toList());
            Set<String> paths = new HashSet<>(r.targetPaths());
            // a file this change needs must be created first by whichever planned change creates it
            for (String needed : r.requiresExisting()) {
                touched.forEach((earlier, theirs) -> {
                    if (theirs.contains(needed) && !after.contains(earlier)) {
                        after.add(earlier);
                        notes.add(id + " runs after " + earlier + " (needs " + needed.substring(needed.lastIndexOf('/') + 1) + ")");
                    }
                });
            }
            touched.forEach((earlier, theirs) -> {
                List<String> shared = paths.stream().filter(theirs::contains).sorted().toList();
                if (!shared.isEmpty() && !after.contains(earlier)) {
                    after.add(earlier);
                    notes.add(id + " runs after " + earlier + " (both edit " + String.join(", ", shared.stream().map(s -> s.substring(s.lastIndexOf('/') + 1)).toList()) + ")");
                }
            });
            touched.put(id, paths);
            items.add(new WorkItem(id, after));
            policy.changeViolations(r.kind(), r.targetPaths(), 0).forEach(v -> violations.add(id + ": " + v));
        }
        if (!violations.isEmpty()) throw new GateFailed("Change control: " + String.join("; ", violations), false);

        boolean green = run.greenfield();
        String from = green ? "0.0.0" : "1.0.0";
        String version = green ? "1.0.0" : (kinds.contains("feature") || kinds.contains("enhancement")) ? "1.1.0" : "1.0.1";
        Plan plan = new Plan(items, notes, from, version, Policy.sha256(items.toString() + version).substring(0, 12));
        List<Map<String, Object>> decisions = new ArrayList<>();
        for (String id : planned) for (Map<String, Object> d : catalog.recipe(id).decisions()) decisions.add(Map.of("change", id, "decision", d.get("decision"), "rationale", d.get("rationale")));
        return new Result(items.size() + " work items", "Design: " + items.size() + " work items, " + from + " to " + version + ".",
                Map.of("plan", plan, "decisions", decisions));
    }
}
