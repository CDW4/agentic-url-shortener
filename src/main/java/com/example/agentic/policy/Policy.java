package com.example.agentic.policy;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.catalog.Recipe;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Governance rules from catalog/policy.yaml: autonomy limits, when a human must approve,
 * which paths agents may change, and the security / secret / compliance checks.
 * Agents cannot change this file; its hash is recorded in every run's audit log.
 */
@Component
public class Policy {

    private final JsonNode p;
    private final String hash;

    public Policy(Catalog catalog) {
        this.p = catalog.policy();
        this.hash = sha256(catalog.policyText());
    }

    public String hash() { return hash; }
    public int maxParallel() { return p.at("/autonomy/max_parallel").asInt(3); }
    public int maxAttempts() { return p.at("/autonomy/default_max_attempts").asInt(3); }
    public double backoffSeconds() { return p.at("/autonomy/retry_backoff_seconds").asDouble(0.5); }
    public int errorBudget() { return p.at("/autonomy/error_budget").asInt(8); }
    public int maxRollbacks() { return p.at("/autonomy/max_rollback_cycles").asInt(1); }
    public double minCoverage() { return p.at("/release/min_coverage").asDouble(85); }

    /** Why applying this recipe needs a human approval (empty list: no approval needed). */
    public List<String> approvalReasons(Recipe r) {
        Set<String> out = new LinkedHashSet<>();
        List<String> paths = r.targetPaths();
        for (JsonNode rule : p.at("/approvals/rules")) {
            JsonNode when = rule.get("when");
            if (when.has("impact") && when.get("impact").asText().equals(r.impact())) out.add(rule.get("reason").asText());
            if (when.has("touches")) {
                for (JsonNode g : when.get("touches")) {
                    if (paths.stream().anyMatch(x -> glob(g.asText(), x))) out.add(rule.get("reason").asText());
                }
            }
        }
        return List.copyOf(out);
    }

    public List<String> releaseReasons() {
        List<String> out = new ArrayList<>();
        for (JsonNode rule : p.at("/approvals/rules")) {
            if ("release".equals(rule.at("/when/stage").asText())) out.add(rule.get("reason").asText());
        }
        return out;
    }

    /** Approvals must come from a named person, never from the system itself. */
    public boolean isValidApprover(String name) {
        if (name == null || name.isBlank()) return false;
        for (JsonNode f : p.at("/approvals/forbidden_approvers")) {
            if (name.trim().equalsIgnoreCase(f.asText())) return false;
        }
        return true;
    }

    /** Change control: every path must be writable and not protected; size limits apply. */
    public List<String> changeViolations(List<String> paths, int linesAdded) {
        return changeViolations("feature", paths, linesAdded);
    }

    /** As above, and a tests/docs-only change may touch only tests and docs, never app code. */
    public List<String> changeViolations(String kind, List<String> paths, int linesAdded) {
        List<String> out = new ArrayList<>();
        for (String path : paths) {
            boolean writable = any("/change_control/writable_paths", path);
            if (!writable || any("/change_control/protected_paths", path)) out.add(path + " is not writable by agents");
            else if ("tests_docs".equals(kind) && !any("/change_control/tests_docs_paths", path)) out.add(path + " is app code; a tests/docs-only change may not touch it");
        }
        int maxFiles = p.at("/change_control/max_files_per_change").asInt(30);
        int maxLines = p.at("/change_control/max_lines_per_change").asInt(1500);
        if (paths.size() > maxFiles) out.add(paths.size() + " files exceed the limit of " + maxFiles);
        if (linesAdded > maxLines) out.add(linesAdded + " lines exceed the limit of " + maxLines);
        return out;
    }

    /** Pattern scan for insecure code, hard-coded secrets and compliance rules. */
    public List<Finding> scan(Map<String, String> files) {
        List<Finding> out = new ArrayList<>();
        for (var f : files.entrySet()) {
            String path = f.getKey(), text = f.getValue();
            if (any("/security/code_paths", path)) {
                for (JsonNode r : p.at("/security/forbidden_patterns")) {
                    match(out, r, r.get("severity").asText(), path, text);
                }
            }
            for (JsonNode r : p.at("/security/secret_patterns")) match(out, r, "critical", path, text);
            for (JsonNode r : p.at("/compliance/rules")) {
                boolean applies = false;
                for (JsonNode g : r.get("paths")) applies |= glob(g.asText(), path);
                if (applies) match(out, r, r.get("severity").asText(), path, text);
            }
        }
        return out;
    }

    public boolean isBlocking(Finding f) {
        if (f.accepted()) return false;
        for (JsonNode s : p.at("/release/blocking_severities")) if (s.asText().equals(f.severity())) return true;
        return false;
    }

    /** A static-analysis finding a human reviewed and accepted in the policy. */
    public boolean isAccepted(String rule, String className) {
        for (JsonNode a : p.at("/security/accepted_findings")) {
            if (a.get("rule").asText().equals(rule) && classMatch(a.get("where").asText(), className)) return true;
        }
        return false;
    }

    private void match(List<Finding> out, JsonNode rule, String severity, String path, String text) {
        String msg = rule.has("message") ? rule.get("message").asText() : rule.get("description").asText();
        Matcher m = Pattern.compile(rule.get("pattern").asText()).matcher(text);
        while (m.find()) {
            int line = (int) text.substring(0, m.start()).chars().filter(c -> c == '\n').count() + 1;
            out.add(new Finding(rule.get("id").asText(), severity, path, line, msg, false));
        }
    }

    private boolean any(String pointer, String path) {
        for (JsonNode g : p.at(pointer)) if (glob(g.asText(), path)) return true;
        return false;
    }

    static boolean glob(String pattern, String path) {
        if (FileSystems.getDefault().getPathMatcher("glob:" + pattern).matches(Path.of(path))) return true;
        // "**/x" should also match "x" at the root
        return pattern.startsWith("**/") && glob(pattern.substring(3), path);
    }

    /** Class-name pattern such as com.example.web.* (a trailing * matches the rest of the name). */
    static boolean classMatch(String pattern, String className) {
        return pattern.endsWith("*") ? className.startsWith(pattern.substring(0, pattern.length() - 1)) : className.equals(pattern);
    }

    public static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
