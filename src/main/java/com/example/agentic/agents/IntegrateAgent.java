package com.example.agentic.agents;

import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.engine.Workspace;
import com.example.agentic.verify.BuildTool;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Synchronization point: all changes are in; the whole project must compile. */
@Component
public class IntegrateAgent implements Agent {

    private final BuildTool build;

    public IntegrateAgent(BuildTool build) {
        this.build = build;
    }

    @Override
    public String name() { return "verify.compile"; }

    @Override
    public Result run(Run run, Node node) {
        Path copy = run.workspace().snapshot();
        try {
            BuildTool.Result r = build.compile(copy);
            if (!r.ok()) throw new GateFailed("Compilation failed:\n" + tail(r.output()), true);
            return new Result("compiles", "All changes integrated; the project compiles.", Map.of("compiled", true));
        } finally {
            Workspace.delete(copy);
        }
    }

    static String tail(String s) {
        return s.length() > 2000 ? s.substring(s.length() - 2000) : s;
    }
}
