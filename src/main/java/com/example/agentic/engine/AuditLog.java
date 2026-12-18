package com.example.agentic.engine;

import com.example.agentic.policy.Policy;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Append-only, hash-chained audit log (JSON lines). Each entry's hash covers the previous
 * hash, so editing or deleting any line breaks verification from that point on.
 */
public class AuditLog {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final Path file;
    private final List<Map<String, Object>> entries = new ArrayList<>();
    private String last = "";

    public AuditLog(Path file) {
        this.file = file;
    }

    public synchronized void add(String actor, String event, String node, String detail) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("seq", entries.size() + 1);
        e.put("ts", Instant.now().toString());
        e.put("actor", actor);
        e.put("event", event);
        e.put("node", node == null ? "" : node);
        e.put("detail", detail == null ? "" : detail);
        e.put("prev", last);
        e.put("hash", hashOf(e));
        last = (String) e.get("hash");
        entries.add(e);
        try {
            Files.writeString(file, JSON.writeValueAsString(e) + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public synchronized List<Map<String, Object>> entries() { return List.copyOf(entries); }

    /** Re-reads the file and recomputes every hash. */
    public static boolean verify(Path file) throws IOException {
        String prev = "";
        for (String line : Files.readAllLines(file)) {
            @SuppressWarnings("unchecked")
            Map<String, Object> e = JSON.readValue(line, LinkedHashMap.class);
            String hash = (String) e.get("hash");
            if (!prev.equals(e.get("prev")) || !hash.equals(hashOf(e))) return false;
            prev = hash;
        }
        return true;
    }

    private static String hashOf(Map<String, Object> e) {
        Map<String, Object> copy = new LinkedHashMap<>(e);
        copy.remove("hash");
        try {
            return Policy.sha256(JSON.writeValueAsString(copy));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
