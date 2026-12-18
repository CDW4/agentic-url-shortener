package com.example.agentic.engine;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Everything one run knows: the graph, the humans' answers and approvals, each stage's output
 * (cross-stage context), counters for the reliability metrics, and the audit log.
 */
public class Run {

    public enum Status { RUNNING, DONE, FAILED }

    public record Answer(String option, String by) {}
    public record Approval(String node, String by, boolean approved, List<String> reasons, String planHash) {}
    public record Incident(String what, String fix, long openedNanos, Long closedNanos) {
        Incident close() { return new Incident(what, fix, openedNanos, System.nanoTime()); }
    }

    final String id;
    final String text;
    final String mode;
    final Path dir;
    final Workspace workspace;
    final AuditLog audit;
    final Faults faults;
    final long startedNanos = System.nanoTime();
    Long endedNanos;

    final Map<String, Node> nodes = new LinkedHashMap<>();
    final Map<String, Answer> answers = new LinkedHashMap<>();
    final Map<String, Approval> approvals = new LinkedHashMap<>();
    final List<Approval> approvalLog = new ArrayList<>();
    final Map<String, Map<String, Object>> outputs = new ConcurrentHashMap<>();
    final List<Incident> incidents = new ArrayList<>();
    final Set<String> consumedApprovals = new LinkedHashSet<>();
    final Map<String, Integer> agentIndex = new ConcurrentHashMap<>();

    Status status = Status.RUNNING;
    String message = "";
    String say = "";
    Spec spec;
    Plan plan;
    List<Map<String, Object>> needs = List.of();
    List<Map<String, Object>> questions = List.of();
    int generation;
    final java.util.concurrent.atomic.AtomicInteger inFlight = new java.util.concurrent.atomic.AtomicInteger();
    /** Stage workers still running, so a person's stop can interrupt them (and their Gradle builds). */
    final java.util.Set<java.util.concurrent.Future<?>> workers = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Failed attempts and rollbacks counted before the last continue; each continue gets a fresh budget. */
    int budgetBase, rollbackBase;
    int executions, okExecutions, attempts, failedAttempts, retries, fallbacks, rollbacks, terminalRollbacks, replans;
    int approvalsRequested, approvalsDecided, approvalsReused;

    Run(String id, String text, String mode, Path dir, Faults faults) {
        this.id = id;
        this.text = text;
        this.mode = mode;
        this.dir = dir;
        this.faults = faults;
        this.workspace = new Workspace(dir.resolve("workspace"));
        this.audit = new AuditLog(dir.resolve("audit.jsonl"));
    }

    public String id() { return id; }
    public String text() { return text; }
    public String mode() { return mode; }
    public boolean greenfield() { return "greenfield".equals(mode); }
    public Workspace workspace() { return workspace; }
    public Spec spec() { return spec; }
    public Plan plan() { return plan; }
    public Faults faults() { return faults; }
    public Map<String, Answer> answers() { return answers; }
    public Status status() { return status; }
    public Map<String, Object> output(String node) { return outputs.getOrDefault(node, Map.of()); }
    public Path dir() { return dir; }
    public AuditLog audit() { return audit; }
}
