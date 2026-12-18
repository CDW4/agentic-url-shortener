package com.example.agentic.catalog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * A reviewed change set (catalog/recipes/&lt;id&gt;/recipe.yaml). Agents apply recipes; they never
 * improvise code. Each recipe carries its design decisions, risks and acceptance criteria.
 */
public record Recipe(String id, String title, String kind, String impact, List<String> dependsOn,
                     List<String> requiresExisting, String summary, List<Map<String, Object>> decisions,
                     List<Map<String, Object>> risks, List<String> acceptance, List<Map<String, Object>> apiChanges,
                     List<String> schemaChanges, List<String> tables, String changelog,
                     List<Map<String, Object>> operations, Path dir) {

    public Recipe withDir(Path d) {
        return new Recipe(id, title, kind, impact, nz(dependsOn), nz(requiresExisting), summary, nz(decisions), nz(risks),
                nz(acceptance), nz(apiChanges), nz(schemaChanges), nz(tables), changelog, nz(operations), d);
    }

    private static <T> List<T> nz(List<T> l) { return l == null ? List.of() : l; }

    /** Every workspace path this recipe creates or edits. */
    public List<String> targetPaths() {
        TreeSet<String> out = new TreeSet<>();
        for (Map<String, Object> op : operations) {
            if ("copy_tree".equals(op.get("op"))) {
                Path root = dir.resolve("files");
                try (Stream<Path> s = Files.walk(root)) {
                    s.filter(Files::isRegularFile).forEach(p -> out.add(root.relativize(p).toString().replace('\\', '/')));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            } else {
                out.add((String) op.get("path"));
            }
        }
        return List.copyOf(out);
    }
}
