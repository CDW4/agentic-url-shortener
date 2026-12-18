package com.example.agentic.agents;

import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Final quality control after the human sign-off: every verification stage must have passed
 * in this cycle. Then the release is tagged.
 */
@Component
public class ReleaseAgent implements Agent {

    @Override
    public String name() { return "release.readiness"; }

    @Override
    public Result run(Run run, Node node) {
        List<String> missing = new ArrayList<>();
        for (String stage : List.of("integrate", "tests", "security_scan", "api_contract", "docs")) {
            if (run.output(stage).isEmpty()) missing.add(stage);
        }
        if (!missing.isEmpty()) throw new GateFailed("Release blocked; stages without a passing result: " + missing, false);
        String version = run.plan().version();
        run.workspace().tag("v" + version);
        return new Result("v" + version, "Released v" + version + ".", Map.of("version", version, "tag", "v" + version));
    }
}
