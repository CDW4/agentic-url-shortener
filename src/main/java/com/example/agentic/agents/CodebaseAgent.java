package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Brownfield only. Reads the existing code to find what each change touches: modules
 * (packages), API endpoints, database tables and the existing tests to re-run. Then a
 * pre-flight: every edit anchor must match the current code exactly once.
 */
@Component
public class CodebaseAgent implements Agent {

    private static final Pattern CLASS_ROUTE = Pattern.compile("@RequestMapping\\(\"([^\"]*)\"\\)");
    private static final Pattern ROUTE = Pattern.compile("@(Get|Post|Put|Patch|Delete)Mapping(?:\\((?:value\\s*=\\s*|path\\s*=\\s*)?\"([^\"]*)\")?");

    private final Catalog catalog;

    public CodebaseAgent(Catalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() { return "analysis.codebase"; }

    @Override
    public Result run(Run run, Node node) {
        Map<String, String> files = run.workspace().files();
        List<Map<String, Object>> impact = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (String id : run.spec().recipes()) {
            Recipe r = catalog.recipe(id);
            List<String> paths = r.targetPaths();
            TreeSet<String> modules = new TreeSet<>(), endpoints = new TreeSet<>(), tests = new TreeSet<>();
            for (String p : paths) {
                if (p.startsWith("src/main/java/")) modules.add(p.substring(14, p.lastIndexOf('/')).replace('/', '.'));
                String code = files.get(p);
                if (code != null && p.contains("/web/")) endpoints.addAll(routes(code));
                String cls = p.substring(p.lastIndexOf('/') + 1).replace(".java", "");
                if (p.startsWith("src/main/java/")) {
                    files.forEach((f, text) -> {
                        if (f.startsWith("src/test/java/") && text.contains(cls)) tests.add(f.substring(f.lastIndexOf('/') + 1));
                    });
                }
            }
            String preflight = "ok";
            try {
                RecipeApplier.plan(r, run.workspace());
            } catch (IllegalStateException e) {
                preflight = e.getMessage();
                problems.add(id + ": " + e.getMessage());
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("change", id);
            m.put("files", paths.size());
            m.put("modules", modules);
            m.put("endpoints", endpoints);
            m.put("tables", r.tables());
            m.put("testsToRerun", tests);
            m.put("preflight", preflight);
            impact.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("routes", files.entrySet().stream().filter(e -> e.getKey().contains("/web/")).flatMap(e -> routes(e.getValue()).stream()).sorted().toList());
        out.put("impact", impact);
        if (!problems.isEmpty()) throw new GateFailed("Pre-flight failed: " + String.join("; ", problems), false);
        return new Result("pre-flight ok", "Code analysis: " + impact.size() + " changes mapped onto the existing code; pre-flight passed.", out);
    }

    static List<String> routes(String code) {
        Matcher c = CLASS_ROUTE.matcher(code);
        String base = c.find() ? c.group(1) : "";
        List<String> out = new ArrayList<>();
        Matcher m = ROUTE.matcher(code);
        while (m.find()) out.add(m.group(1).toUpperCase() + " " + (base + (m.group(2) == null ? "" : m.group(2))).replaceAll("\\{(\\w+):[^}]*}", "{$1}"));
        return out;
    }
}
