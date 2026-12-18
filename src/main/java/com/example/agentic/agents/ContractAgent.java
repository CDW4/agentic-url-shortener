package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.engine.Workspace;
import com.example.agentic.verify.BuildTool;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

/**
 * Exports the OpenAPI contract from the running app, checks every API change the design
 * declared is really there, and compares with the previous release: a removed operation is
 * a breaking change and fails the gate. A change made only of refactors or tests/docs must
 * leave the contract exactly as it was.
 */
@Component
public class ContractAgent implements Agent {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final java.util.Set<String> NO_API_CHANGE = java.util.Set.of("refactor", "tests_docs");
    private final BuildTool build;
    private final Catalog catalog;

    public ContractAgent(BuildTool build, Catalog catalog) {
        this.build = build;
        this.catalog = catalog;
    }

    @Override
    public String name() { return "verify.contract"; }

    @Override
    public Result run(Run run, Node node) throws Exception {
        Path copy = run.workspace().snapshot();
        String spec;
        try {
            spec = build.exportOpenApi(copy);
        } catch (IllegalStateException e) {
            throw new GateFailed(e.getMessage(), true);
        } finally {
            Workspace.delete(copy);
        }
        TreeSet<String> ops = operations(JSON.readTree(spec));
        run.workspace().write("docs/openapi.json", JSON.writerWithDefaultPrettyPrinter().writeValueAsString(JSON.readTree(spec)) + "\n");

        List<String> missing = new ArrayList<>();
        for (String id : run.spec().recipes()) {
            for (Map<String, Object> c : catalog.recipe(id).apiChanges()) {
                String op = c.get("method") + " " + c.get("path");
                if (!"*".equals(c.get("method")) && !ops.contains(op)) missing.add(op);
            }
        }
        String before = run.workspace().hasTag("pre_implementation") ? run.workspace().show("pre_implementation", "docs/openapi.json") : null;
        List<String> breaking = new ArrayList<>(), added = new ArrayList<>();
        if (before != null) {
            TreeSet<String> old = operations(JSON.readTree(before));
            for (String o : old) if (!ops.contains(o)) breaking.add("removed " + o);
            for (String o : ops) if (!old.contains(o)) added.add(o);
        }
        Map<String, Object> out = Map.of("operations", ops, "missing", missing, "breaking", breaking, "added", added, "baseline", before != null);
        if (!missing.isEmpty()) throw new GateFailed("Declared API changes missing from the contract: " + missing, true);
        if (!breaking.isEmpty()) throw new GateFailed("Breaking API changes: " + breaking, true);
        boolean noApiChange = !run.spec().recipes().isEmpty()
                && run.spec().recipes().stream().allMatch(id -> NO_API_CHANGE.contains(catalog.recipe(id).kind()));
        if (noApiChange && !added.isEmpty()) throw new GateFailed("This change must not change the API, but it added: " + added, true);
        String label = before == null ? "contract created" : noApiChange ? "contract unchanged" : "no breaking change";
        return new Result(label, "API contract: " + ops.size() + " operations, " + (before == null ? "first version" : added.size() + " added, none removed") + ".", out);
    }

    static TreeSet<String> operations(JsonNode openapi) {
        TreeSet<String> ops = new TreeSet<>();
        openapi.path("paths").fields().forEachRemaining(p -> p.getValue().fieldNames().forEachRemaining(m -> ops.add(m.toUpperCase() + " " + p.getKey())));
        return ops;
    }
}
