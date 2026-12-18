package com.example.agentic.agents;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Node;
import com.example.agentic.engine.Run;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Writes the README, a CHANGELOG entry and one decision record (ADR) per design decision. */
@Component
public class DocsAgent implements Agent {

    private final Catalog catalog;

    public DocsAgent(Catalog catalog) {
        this.catalog = catalog;
    }

    @Override
    public String name() { return "docs.writer"; }

    @Override
    public Result run(Run run, Node node) {
        var ws = run.workspace();
        String version = run.plan().version();
        List<String> written = new ArrayList<>(List.of("README.md", "CHANGELOG.md"));

        StringBuilder entry = new StringBuilder("## " + version + " - " + LocalDate.now() + "\n\n");
        for (String id : run.spec().recipes()) {
            Recipe r = catalog.recipe(id);
            entry.append("- ").append(r.changelog() == null ? r.title() : r.changelog().strip()).append('\n');
        }
        String log = ws.read("CHANGELOG.md");
        String head = "# Changelog\n\n";
        ws.write("CHANGELOG.md", head + entry + "\n" + (log == null ? "" : log.replace(head, "")));

        int next = (int) ws.files().keySet().stream().filter(p -> p.startsWith("docs/adr/")).count() + 1;
        for (String id : run.spec().recipes()) {
            for (Map<String, Object> d : catalog.recipe(id).decisions()) {
                String title = String.valueOf(d.get("decision"));
                String slug = title.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
                String rel = String.format("docs/adr/%04d-%s.md", next++, slug.length() > 60 ? slug.substring(0, 60) : slug);
                ws.write(rel, "# " + title + "\n\nStatus: accepted (" + version + ", change `" + id + "`)\n\n## Decision\n\n" + title
                        + "\n\n## Rationale\n\n" + d.get("rationale") + "\n\n## Alternatives considered\n\n" + d.get("alternatives") + "\n");
                written.add(rel);
            }
        }

        @SuppressWarnings("unchecked")
        List<String> ops = List.copyOf((java.util.Collection<String>) run.output("api_contract").getOrDefault("operations", List.of()));
        ws.write("README.md", "# URL Shortener\n\nVersion " + version + ". Built by the agentic SDLC engine from the request:\n\n> "
                + run.text() + "\n\nJava 17+, Spring Boot 3, Spring Data JPA, Flyway.\n\n## Run it\n\n```bash\n"
                + "export SHORTENER_APIKEYS=change-me\nexport SHORTENER_VISITORHASHSALT=$(openssl rand -hex 16)\ngradle bootRun\n```\n\n"
                + "```bash\ncurl -s -X POST localhost:8080/api/v1/links -H 'X-API-Key: change-me' \\\n     -H 'Content-Type: application/json' -d '{\"url\": \"https://example.com\"}'\n```\n\n"
                + "## API\n\n" + String.join("\n", ops.stream().map(o -> "- `" + o + "`").toList()) + "\n\nThe full contract is `docs/openapi.json`. Decision records are in `docs/adr/`.\n");

        String sha = ws.commit("agent-docs", "docs: README, CHANGELOG, ADRs and API contract for " + version);
        if (!ws.read("CHANGELOG.md").contains("## " + version)) throw new GateFailed("CHANGELOG has no entry for " + version, false);
        return new Result("written", "Docs: README, CHANGELOG and " + (written.size() - 2) + " decision records (commit " + sha + ").", Map.of("files", written));
    }
}
