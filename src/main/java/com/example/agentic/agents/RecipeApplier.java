package com.example.agentic.agents;

import com.example.agentic.catalog.Recipe;
import com.example.agentic.engine.Workspace;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Applies a recipe in two steps: plan every operation in memory first (each edit anchor must
 * match exactly once), and only then write. A recipe that does not fit the code fails before
 * any file changes.
 */
public final class RecipeApplier {

    public record ChangeSet(String recipe, Map<String, String> files, int linesAdded) {}

    private RecipeApplier() {}

    public static ChangeSet plan(Recipe r, Workspace ws) {
        for (String rel : r.requiresExisting()) {
            if (!ws.exists(rel)) throw new IllegalStateException("precondition failed: " + rel + " does not exist");
        }
        Map<String, String> next = new LinkedHashMap<>();
        int i = 0;
        for (Map<String, Object> op : r.operations()) {
            String kind = (String) op.get("op");
            switch (kind) {
                case "copy_tree" -> {
                    Path root = r.dir().resolve("files");
                    try (Stream<Path> s = Files.walk(root)) {
                        for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                            create(ws, next, root.relativize(p).toString().replace('\\', '/'), lf(Files.readString(p)));
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
                case "create" -> {
                    try {
                        create(ws, next, (String) op.get("path"), lf(Files.readString(r.dir().resolve("files").resolve((String) op.get("source")))));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
                case "edit", "append" -> {
                    String rel = (String) op.get("path");
                    String text = lf(next.containsKey(rel) ? next.get(rel) : ws.read(rel));
                    if (text == null) throw new IllegalStateException("op " + i + ": " + rel + " does not exist");
                    if (kind.equals("append")) {
                        next.put(rel, (text.endsWith("\n") ? text : text + "\n") + op.get("text"));
                    } else {
                        String find = lf((String) op.get("find"));
                        int count = count(text, find);
                        if (count != 1) {
                            throw new IllegalStateException("op " + i + " (edit " + rel + "): anchor "
                                    + (count == 0 ? "not found" : "found " + count + " times") + ": " + find.strip().lines().findFirst().orElse(""));
                        }
                        next.put(rel, text.replace(find, lf((String) op.get("replace"))));
                    }
                }
                default -> throw new IllegalStateException("op " + i + ": unknown operation " + kind);
            }
            i++;
        }
        int added = 0;
        for (var e : next.entrySet()) {
            String before = ws.read(e.getKey());
            List<String> old = before == null ? List.of() : before.lines().toList();
            added += (int) e.getValue().lines().filter(l -> !old.contains(l)).count();
        }
        return new ChangeSet(r.id(), next, added);
    }

    public static void apply(ChangeSet cs, Workspace ws) {
        cs.files().forEach(ws::write);
    }

    private static void create(Workspace ws, Map<String, String> next, String rel, String content) {
        if (next.containsKey(rel) || ws.exists(rel)) throw new IllegalStateException(rel + " already exists; refusing to overwrite");
        next.put(rel, content);
    }

    /** Windows checkouts can turn line endings into CRLF; anchors are matched on LF text. */
    static String lf(String s) {
        return s == null ? null : s.replace("\r\n", "\n");
    }

    private static int count(String text, String find) {
        int n = 0;
        for (int at = text.indexOf(find); at >= 0; at = text.indexOf(find, at + 1)) n++;
        return n;
    }
}
