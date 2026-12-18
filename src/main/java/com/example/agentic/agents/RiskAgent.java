package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Builds the risk register: each planned change's known risks plus run-wide ones. */
@Component
public class RiskAgent implements Agent {

    private final Catalog catalog;

    public RiskAgent(Catalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() { return "risk.register"; }

    @Override
    public Result run(Run run, Node node) {
        List<Map<String, Object>> risks = new ArrayList<>();
        for (String id : run.spec().recipes()) {
            Recipe r = catalog.recipe(id);
            for (Map<String, Object> x : r.risks()) risks.add(Map.of("change", id, "risk", x.get("risk"), "mitigation", x.get("mitigation")));
        }
        risks.add(Map.of("change", "all", "risk", "A generated change compiles but breaks behaviour",
                "mitigation", "Full test suite and coverage gate; automatic rollback to the pre-implementation checkpoint"));
        risks.add(Map.of("change", "all", "risk", "An insecure pattern or secret slips into the code",
                "mitigation", "Policy scan plus SpotBugs/FindSecBugs before release; blocking severities stop the release"));
        if (!run.spec().outOfScope().isEmpty()) {
            risks.add(Map.of("change", "scope", "risk", "Stakeholders expect deferred items",
                    "mitigation", "Deferred items listed in the report as out of scope"));
        }
        return new Result(risks.size() + " risks", "Risk register written.", Map.of("risks", risks));
    }
}
