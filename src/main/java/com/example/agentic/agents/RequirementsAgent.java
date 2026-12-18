package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Knowledge;
import com.example.agentic.catalog.Knowledge.Ambiguity;
import com.example.agentic.catalog.Knowledge.Option;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import com.example.agentic.engine.Spec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Turns free text into a clear engineering problem. It maps phrases onto reviewed
 * capabilities, asks a human about ambiguous phrases, records assumptions for vague words,
 * and refuses anything it cannot map instead of improvising.
 */
@Component
public class RequirementsAgent implements Agent {

    private final Knowledge kb;

    public RequirementsAgent(Catalog catalog) {
        this.kb = catalog.knowledge();
    }

    @Override
    public String name() { return "requirements.rules"; }

    @Override
    public Result run(Run run, Node node) {
        String t = run.text().toLowerCase().replaceAll("\\s+", " ");
        boolean green = run.greenfield();

        Set<String> caps = new LinkedHashSet<>();
        if (green) caps.add("core_service"); // an empty project always starts with the core service
        kb.capabilities().forEach((id, c) -> {
            if ((!c.greenfieldOnly() || green) && (!c.brownfieldOnly() || !green) && c.triggers().stream().anyMatch(x -> has(t, x))) caps.add(id);
        });

        List<String> assumptions = new ArrayList<>(), decisions = new ArrayList<>();
        List<Map<String, String>> outOfScope = new ArrayList<>();
        List<Map<String, Object>> open = new ArrayList<>(), all = new ArrayList<>();
        List<String> coveredPhrases = new ArrayList<>();

        for (Ambiguity a : kb.ambiguities()) {
            if (a.triggers().stream().noneMatch(x -> has(t, x))) continue;
            coveredPhrases.addAll(a.triggers());
            Map<String, Object> q = question(a);
            all.add(q);
            Run.Answer ans = run.answers().get(a.id());
            Option chosen;
            if (ans == null) {
                if (a.isBlocking()) { open.add(q); continue; }
                chosen = a.option(a.defaultOption());
                assumptions.add("[" + a.id() + "] not answered and not blocking, so the default was assumed: " + chosen.label());
            } else {
                chosen = a.option(ans.option());
                decisions.add(a.id() + ": " + chosen.label() + " (decided by " + ans.by() + ")");
            }
            caps.addAll(chosen.capabilities());
            if (chosen.deferred() != null) outOfScope.add(Map.of("item", chosen.label(), "reason", chosen.deferred()));
        }
        if (!open.isEmpty()) throw new NeedsInput(open);

        List<String> vague = kb.vagueTerms().stream().filter(v -> has(t, v)).distinct().sorted().toList();
        for (String v : vague) {
            if (coveredPhrases.stream().noneMatch(p -> p.contains(v))) {
                assumptions.add("'" + v + "' has no measurable target; interpreted through the agreed scope.");
            }
        }
        if (caps.isEmpty()) {
            throw new GateFailed("Nothing in the request maps to a reviewed capability. Agents do not improvise changes.", false);
        }
        if (!green) assumptions.add("Existing behaviour not mentioned in the request must not change.");

        List<String> recipes = caps.stream().flatMap(c -> kb.capabilities().get(c).recipes().stream()).toList();
        Spec spec = new Spec(run.mode(), run.text(), List.copyOf(caps), recipes, assumptions, outOfScope, decisions, vague);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("spec", spec);
        out.put("questions", all);
        String titles = String.join("; ", caps.stream().map(c -> kb.capabilities().get(c).title()).toList());
        return new Result(recipes.size() + " changes planned", "Requirements: " + titles + ".", out);
    }

    private static Map<String, Object> question(Ambiguity a) {
        Map<String, Object> q = new LinkedHashMap<>();
        q.put("id", a.id());
        q.put("q", a.question().trim().replaceAll("\\s+", " "));
        q.put("options", a.options().stream().map(o -> Map.of("id", o.id(), "label", o.label())).toList());
        q.put("default", a.defaultOption());
        q.put("blocking", a.isBlocking());
        return q;
    }

    /** Phrase match at a word start, so "ttl" does not match inside "little". */
    static boolean has(String text, String phrase) {
        return Pattern.compile("(?<![a-z0-9])" + Pattern.quote(phrase.toLowerCase())).matcher(text).find();
    }
}
