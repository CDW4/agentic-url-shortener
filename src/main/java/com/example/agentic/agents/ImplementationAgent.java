package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.policy.Policy;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Applies one reviewed change set and commits it. One commit per change, by the agent. */
@Component
public class ImplementationAgent implements Agent {

    static final String CHAOS_TEST = "src/test/java/com/example/shortener/ChaosRegressionTest.java";

    private final Catalog catalog;
    private final Policy policy;

    public ImplementationAgent(Catalog catalog, Policy policy) {
        this.catalog = catalog;
        this.policy = policy;
    }

    @Override
    public String name() { return "implement.recipe"; }

    @Override
    public Result run(Run run, Node node) {
        Recipe r = catalog.recipe(node.recipeId());
        RecipeApplier.ChangeSet cs;
        try {
            cs = RecipeApplier.plan(r, run.workspace());
        } catch (IllegalStateException e) {
            throw new GateFailed(e.getMessage(), false);
        }
        List<String> violations = policy.changeViolations(r.kind(), List.copyOf(cs.files().keySet()), cs.linesAdded());
        if (!violations.isEmpty()) throw new GateFailed("Change control: " + String.join("; ", violations), false);
        RecipeApplier.apply(cs, run.workspace());

        // Fault injection: the last change of the plan "succeeds" but carries a broken test.
        boolean last = run.plan().items().get(run.plan().items().size() - 1).recipe().equals(r.id());
        boolean bad = last && run.faults().badChanges.getAndUpdate(n -> Math.max(0, n - 1)) > 0;
        if (bad) {
            run.workspace().write(CHAOS_TEST, """
                    package com.example.shortener;

                    import org.junit.jupiter.api.Test;
                    import static org.junit.jupiter.api.Assertions.assertEquals;

                    /** Injected by fault injection: a change that looks fine but breaks behaviour. */
                    class ChaosRegressionTest {
                        @Test
                        void injectedRegression() {
                            assertEquals(1, 2, "injected regression");
                        }
                    }
                    """);
        }
        String type = switch (r.kind()) { case "bugfix" -> "fix"; case "refactor" -> "refactor"; case "tests_docs" -> "test"; default -> "feat"; };
        String sha = run.workspace().commit("agent-implement", type + "(" + r.id() + "): " + r.title());
        return new Result(bad ? "applied (bad change)" : "applied", r.title() + ": " + cs.files().size() + " files, commit " + sha + ".",
                Map.of("commit", sha, "files", List.copyOf(cs.files().keySet()), "linesAdded", cs.linesAdded()));
    }
}
