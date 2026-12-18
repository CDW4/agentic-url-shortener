package com.example.agentic.engine;

import com.example.agentic.agents.Agent;
import com.example.agentic.agents.CodebaseAgent;
import com.example.agentic.agents.ContractAgent;
import com.example.agentic.agents.DesignAgent;
import com.example.agentic.agents.DocsAgent;
import com.example.agentic.agents.ImplementationAgent;
import com.example.agentic.agents.IntegrateAgent;
import com.example.agentic.agents.RecipeApplier;
import com.example.agentic.agents.ReleaseAgent;
import com.example.agentic.agents.RequirementsAgent;
import com.example.agentic.agents.RiskAgent;
import com.example.agentic.agents.SecurityAgent;
import com.example.agentic.agents.TestAgent;
import com.example.agentic.catalog.Catalog;
import com.example.agentic.engine.Node.State;
import com.example.agentic.policy.Policy;
import com.example.agentic.verify.BuildTool;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The orchestration layer. It owns the workflow graph of every run and decides what happens
 * next: which stages may start (dependencies done, approval given, error budget left), what
 * to do when one fails (retry, fallback, rollback or safe stop), and when to re-plan.
 * Agents only do work; every decision is made here and written to the audit log.
 */
@Service
public class Orchestrator {

    static final List<String> VERIFY = List.of("tests", "security_scan", "api_contract");
    private static final List<String> CORE = List.of("core_scaffold", "core_domain", "core_storage", "core_api");

    private final Catalog catalog;
    private final Policy policy;
    private final BuildTool build;
    private final Path runsDir;
    private final Map<String, List<Agent>> agents = new LinkedHashMap<>();
    private final Map<String, Run> runs = new ConcurrentHashMap<>();
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();

    public Orchestrator(Catalog catalog, Policy policy, BuildTool build, @Value("${agentic.runs:${user.home}/.agentic-sdlc/runs}") String runsDir,
                        RequirementsAgent requirements, RiskAgent risk, CodebaseAgent codebase, DesignAgent design,
                        ImplementationAgent impl, IntegrateAgent integrate, TestAgent tests, ContractAgent contract,
                        DocsAgent docs, ReleaseAgent release) {
        this.catalog = catalog;
        this.policy = policy;
        this.build = build;
        this.runsDir = Path.of(runsDir).toAbsolutePath();
        agents.put("requirements", List.of(requirements));
        agents.put("risk_assessment", List.of(risk));
        agents.put("codebase_analysis", List.of(codebase));
        agents.put("design", List.of(design));
        agents.put("impl", List.of(impl));
        agents.put("integrate", List.of(integrate));
        agents.put("tests", List.of(tests));
        // primary agent first, then its fallback
        agents.put("security_scan", List.of(new SecurityAgent(build, policy, true), new SecurityAgent(build, policy, false)));
        agents.put("api_contract", List.of(contract));
        agents.put("docs", List.of(docs));
        agents.put("release_readiness", List.of(release));
    }

    // ------------------------------------------------------------------ starting a run

    public Run start(String text, String mode, List<String> faults) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Describe what you want built.");
        if (text.length() > 2000) throw new IllegalArgumentException("Keep the request under 2000 characters.");
        String m = mode == null || mode.isBlank() ? "greenfield" : mode;
        if (!m.equals("greenfield") && !m.equals("brownfield")) throw new IllegalArgumentException("mode is greenfield or brownfield");
        String id = m + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMdd-HHmmss-SSS"));
        Path dir = runsDir.resolve(id);
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Run run = new Run(id, text.strip(), m, dir, new Faults(faults));
        run.workspace.init();
        run.audit.add("orchestrator", "run_created", "", "mode=" + m + " policy=" + policy.hash().substring(0, 12) + " faults: " + run.faults.describe());
        if (!run.greenfield()) seedBaseline(run);

        add(run, "requirements");
        add(run, "risk_assessment", "requirements");
        if (!run.greenfield()) add(run, "codebase_analysis", "requirements");
        add(run, "design", run.greenfield() ? new String[] {"requirements", "risk_assessment"}
                : new String[] {"requirements", "risk_assessment", "codebase_analysis"});
        add(run, "integrate", "design");
        for (String v : VERIFY) add(run, v, "integrate");
        add(run, "docs", VERIFY.toArray(String[]::new));
        add(run, "release_readiness", "docs");
        runs.put(id, run);
        run.say = "Run started.";
        tick(run);
        return run;
    }

    /** Brownfield runs start from an existing v1.0.0 service (the core recipes, already released). */
    private void seedBaseline(Run run) {
        for (String id : CORE) RecipeApplier.apply(RecipeApplier.plan(catalog.recipe(id), run.workspace), run.workspace);
        Path copy = run.workspace.snapshot();
        try {
            run.workspace.write("docs/openapi.json", build.exportOpenApi(copy));
        } finally {
            Workspace.delete(copy);
        }
        run.workspace.write("CHANGELOG.md", "# Changelog\n\n## 1.0.0\n\n- Core URL shortener.\n");
        run.workspace.commit("baseline", "existing service v1.0.0");
        run.workspace.tag("v1.0.0");
        run.audit.add("orchestrator", "baseline_loaded", "", "existing service v1.0.0 (core URL shortener)");
    }

    private void add(Run run, String id, String... deps) {
        run.nodes.put(id, new Node(id, List.of(deps)));
    }

    // ------------------------------------------------------------------ scheduling

    /** Starts every stage whose entry gate is open, up to the parallelism limit. */
    void tick(Run run) {
        synchronized (run) {
            if (run.status != Run.Status.RUNNING) return;
            if (run.failedAttempts - run.budgetBase > policy.errorBudget()) {
                safeStop(run, "Error budget exhausted (" + (run.failedAttempts - run.budgetBase) + " failed attempts).");
                return;
            }
            long running = run.nodes.values().stream().filter(n -> n.state == State.RUNNING).count();
            for (Node n : List.copyOf(run.nodes.values())) {
                if (running >= policy.maxParallel()) break;
                if (n.state != State.IDLE || !n.deps.stream().allMatch(d -> run.nodes.get(d).state == State.DONE)) continue;
                List<String> reasons = approvalReasons(run, n);
                if (!reasons.isEmpty()) {
                    String key = approvalKey(run, n);
                    if (!run.approvals.containsKey(key)) {
                        n.state = State.WAITING;
                        n.label = n.id.equals("release_readiness") ? "sign-off" : "needs approval";
                        run.approvalsRequested++;
                        run.audit.add("orchestrator", "approval_requested", n.id, String.join("; ", reasons));
                        run.say = name(n.id) + " needs a human approval.";
                        continue;
                    }
                    if (!run.consumedApprovals.add(key)) {
                        run.approvalsReused++;
                        run.audit.add("orchestrator", "approval_reused", n.id, "approved earlier by " + run.approvals.get(key).by() + "; plan unchanged");
                    }
                }
                if (n.isImpl() && !run.workspace.hasTag("pre_implementation")) {
                    run.workspace.tag("pre_implementation");
                    run.audit.add("orchestrator", "checkpoint", "", "pre_implementation");
                }
                launch(run, n);
                running++;
            }
        }
    }

    private void launch(Run run, Node n) {
        List<Agent> list = agents.get(n.isImpl() ? "impl" : n.id);
        Agent agent = list.get(run.agentIndex.getOrDefault(n.id, 0));
        n.state = State.RUNNING;
        n.label = "";
        n.attempts++;
        n.agent = agent.name();
        n.startedNanos = System.nanoTime();
        n.detail = "";
        run.attempts++;
        int gen = run.generation;
        run.audit.add("orchestrator", "node_started", n.id, "agent=" + agent.name() + " attempt=" + n.attempts);
        if (n.id.equals("integrate")) {
            run.say = "Integrate: building the whole project with Gradle. The first build on a computer also downloads its libraries, so it can take a few minutes; the timer shows it is still working.";
        }
        run.inFlight.incrementAndGet();
        @SuppressWarnings("unchecked")
        java.util.concurrent.FutureTask<Void>[] self = new java.util.concurrent.FutureTask[1];
        self[0] = new java.util.concurrent.FutureTask<>(() -> {
            try {
                execute(run, n, agent, gen);
            } finally {
                run.inFlight.decrementAndGet();
                run.workers.remove(self[0]);
            }
        }, null);
        run.workers.add(self[0]);
        pool.execute(self[0]);
    }

    private void execute(Run run, Node n, Agent agent, int gen) {
        BuildTool.PROGRESS.set(s -> n.detail = s);
        try {
            Agent.Result r = agent.run(run, n);
            finish(run, n, gen, () -> succeeded(run, n, r));
        } catch (Agent.NeedsInput e) {
            finish(run, n, gen, () -> needsInput(run, n, e));
        } catch (Agent.GateFailed e) {
            finish(run, n, gen, () -> gateFailed(run, n, e));
        } catch (BuildTool.Unavailable e) {
            finish(run, n, gen, () -> unavailable(run, n, e));
        } catch (Exception e) {
            finish(run, n, gen, () -> failedAttempt(run, n, e));
        } finally {
            BuildTool.PROGRESS.remove();
            n.detail = "";
        }
    }

    /** Applies a result unless the run moved on meanwhile (rollback, re-plan, stop). */
    private void finish(Run run, Node n, int gen, Runnable handler) {
        synchronized (run) {
            n.seconds += (System.nanoTime() - n.startedNanos) / 1e9;
            run.executions++;
            if (gen != run.generation || run.status != Run.Status.RUNNING || run.nodes.get(n.id) != n) {
                run.audit.add("orchestrator", "result_discarded", n.id, "the run was rolled back, re-planned or stopped meanwhile");
                return;
            }
            handler.run();
        }
        tick(run);
    }

    // ------------------------------------------------------------------ outcomes

    private void succeeded(Run run, Node n, Agent.Result r) {
        n.state = State.DONE;
        n.label = r.label();
        run.okExecutions++;
        run.outputs.put(n.id, r.output());
        run.say = r.say();
        run.audit.add("agent", "node_succeeded", n.id, r.label());
        switch (n.id) {
            case "requirements" -> {
                run.spec = (Spec) r.output().get("spec");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> qs = (List<Map<String, Object>>) r.output().get("questions");
                run.questions = qs;
                run.needs = List.of();
            }
            case "design" -> expand(run, (Plan) r.output().get("plan"));
            case "tests" -> close(run, "transient", "rollback");
            case "security_scan" -> close(run, "fallback");
            case "release_readiness" -> {
                run.status = Run.Status.DONE;
                run.endedNanos = System.nanoTime();
                run.audit.add("orchestrator", "run_finished", "", "completed v" + run.plan.version());
                Reports.write(run, metrics(run));
            }
            default -> { }
        }
    }

    /** Dynamic graph: design decides which implementation stages exist and how they are ordered. */
    private void expand(Run run, Plan plan) {
        run.plan = plan;
        run.nodes.keySet().removeIf(k -> k.startsWith("impl:"));
        Map<String, Node> rebuilt = new LinkedHashMap<>();
        for (var e : run.nodes.entrySet()) {
            if (e.getKey().equals("integrate")) {
                for (Plan.WorkItem w : plan.items()) {
                    List<String> deps = w.after().isEmpty() ? List.of("design") : w.after().stream().map(a -> "impl:" + a).toList();
                    rebuilt.put("impl:" + w.recipe(), new Node("impl:" + w.recipe(), deps));
                }
            }
            rebuilt.put(e.getKey(), e.getValue());
        }
        run.nodes.clear();
        run.nodes.putAll(rebuilt);
        Node integrate = run.nodes.get("integrate");
        integrate.deps.clear();
        integrate.deps.add("design");
        plan.items().forEach(w -> integrate.deps.add("impl:" + w.recipe()));
        run.audit.add("agent", "graph_expanded", "design", "plan " + plan.hash() + ": " + plan.items().stream().map(w -> "impl:" + w.recipe()).toList());
    }

    private void needsInput(Run run, Node n, Agent.NeedsInput e) {
        n.state = State.WAITING;
        n.label = e.questions.size() + (e.questions.size() == 1 ? " question" : " questions");
        run.needs = e.questions;
        run.audit.add("agent", "clarification_needed", n.id, e.questions.stream().map(q -> (String) q.get("id")).toList().toString());
        run.say = "The request is ambiguous. Answer the questions to continue.";
    }

    private void failedAttempt(Run run, Node n, Exception e) {
        run.failedAttempts++;
        if (n.attempts < policy.maxAttempts()) {
            run.retries++;
            n.state = State.FAILED;
            n.label = "retrying";
            run.incidents.add(new Run.Incident("transient", "retry", System.nanoTime(), null));
            long delay = (long) (Math.min(5.0, policy.backoffSeconds() * Math.pow(2, n.attempts - 1)) * 1000);
            run.audit.add("agent", "attempt_failed", n.id, e.getMessage() + "; retry in " + delay + " ms");
            run.say = name(n.id) + ": " + e.getMessage() + ". Retrying.";
            int gen = run.generation;
            timer.schedule(() -> {
                synchronized (run) {
                    if (gen != run.generation || run.status != Run.Status.RUNNING) return;
                    launch(run, n);
                }
            }, delay, TimeUnit.MILLISECONDS);
        } else {
            n.state = State.FAILED;
            n.label = "failed";
            run.audit.add("agent", "node_failed", n.id, e.getMessage());
            safeStop(run, name(n.id) + " failed " + n.attempts + " times: " + e.getMessage());
        }
    }

    private void unavailable(Run run, Node n, BuildTool.Unavailable e) {
        run.failedAttempts++;
        List<Agent> list = agents.get(n.isImpl() ? "impl" : n.id);
        int next = run.agentIndex.getOrDefault(n.id, 0) + 1;
        run.audit.add("agent", "agent_unavailable", n.id, e.getMessage());
        if (next < list.size()) {
            run.fallbacks++;
            run.agentIndex.put(n.id, next);
            run.incidents.add(new Run.Incident("fallback", "fallback agent", System.nanoTime(), null));
            run.audit.add("orchestrator", "fallback", n.id, n.agent + " -> " + list.get(next).name());
            run.say = name(n.id) + ": " + e.getMessage() + ". Using the fallback.";
            launch(run, n);
        } else {
            n.state = State.FAILED;
            safeStop(run, name(n.id) + ": no agent available. " + e.getMessage());
        }
    }

    private void gateFailed(Run run, Node n, Agent.GateFailed e) {
        run.failedAttempts++;
        n.state = State.FAILED;
        n.label = "gate failed";
        run.audit.add("orchestrator", "gate_failed", n.id, e.getMessage());
        run.say = name(n.id) + ": " + e.getMessage();
        if (e.rollback && run.workspace.hasTag("pre_implementation")) rollback(run, n.id + ": " + e.getMessage());
        else safeStop(run, name(n.id) + ": " + e.getMessage());
    }

    /** Undo every change since the checkpoint and redo it, at most max_rollback_cycles times. */
    private void rollback(Run run, String reason) {
        run.generation++;
        run.workspace.resetTo("pre_implementation");
        List<Node> downstream = run.nodes.values().stream()
                .filter(x -> x.isImpl() || x.id.equals("integrate") || VERIFY.contains(x.id) || x.id.equals("docs") || x.id.equals("release_readiness")).toList();
        if (run.rollbacks - run.rollbackBase < policy.maxRollbacks()) {
            run.rollbacks++;
            run.incidents.add(new Run.Incident("rollback", "rollback and redo", System.nanoTime(), null));
            run.audit.add("orchestrator", "rollback", "", "to=pre_implementation cycle=" + (run.rollbacks - run.rollbackBase) + " of " + policy.maxRollbacks() + "; " + reason);
            for (Node x : downstream) {
                x.state = State.IDLE;
                x.label = "";
                run.outputs.remove(x.id);
            }
            run.say = "A check failed. Rolled back to the checkpoint and redoing the changes (approvals stay valid: same plan).";
        } else {
            run.terminalRollbacks++;
            run.audit.add("orchestrator", "rollback", "", "terminal: to=pre_implementation; " + reason);
            for (Node x : downstream) if (x.state != State.IDLE) { x.state = State.STALE; x.label = "rolled back"; }
            safeStop(run, "A check failed again after " + policy.maxRollbacks() + " rollback. The code is back at the checkpoint; run stopped.");
        }
    }

    private void safeStop(Run run, String reason) {
        run.generation++;
        run.status = Run.Status.FAILED;
        run.message = reason;
        run.say = reason;
        run.endedNanos = System.nanoTime();
        for (Node x : run.nodes.values()) if (x.state == State.RUNNING) { x.state = State.STALE; x.label = "stopped"; }
        run.audit.add("orchestrator", "safe_stop", "", reason);
        Reports.write(run, metrics(run));
    }

    private void close(Run run, String... kinds) {
        for (int i = 0; i < run.incidents.size(); i++) {
            Run.Incident x = run.incidents.get(i);
            if (x.closedNanos() == null && List.of(kinds).contains(x.what())) run.incidents.set(i, x.close());
        }
    }

    // ------------------------------------------------------------------ human actions

    public Run answer(String runId, String questionId, String option, String by) {
        Run run = get(runId);
        requireHuman(by);
        synchronized (run) {
            Map<String, Object> q = run.questions.stream().filter(x -> questionId.equals(x.get("id"))).findFirst()
                    .orElse(run.needs.stream().filter(x -> questionId.equals(x.get("id"))).findFirst().orElse(null));
            if (q == null) throw new IllegalArgumentException("No question " + questionId);
            @SuppressWarnings("unchecked")
            boolean valid = ((List<Map<String, Object>>) q.get("options")).stream().anyMatch(o -> option.equals(o.get("id")));
            if (!valid) throw new IllegalArgumentException("No option " + option + " for " + questionId);
            Run.Answer prev = run.answers.put(questionId, new Run.Answer(option, by));
            run.audit.add("human", "answer_recorded", "requirements", questionId + "=" + option + " by " + by + (prev == null ? "" : ", was " + prev.option()));
            Node req = run.nodes.get("requirements");
            if (req.state == State.WAITING) {
                if (run.needs.stream().allMatch(x -> run.answers.containsKey((String) x.get("id")))) {
                    req.state = State.IDLE;
                    req.label = "";
                    run.audit.add("orchestrator", "run_resumed", "", "all blocking questions answered");
                }
            } else if (run.status == Run.Status.RUNNING && (prev == null || !prev.option().equals(option))) {
                replan(run, questionId);
            }
        }
        tick(run);
        return run;
    }

    /** An upstream answer changed: invalidate everything downstream and plan again. */
    private void replan(Run run, String questionId) {
        run.generation++;
        run.replans++;
        run.audit.add("orchestrator", "replan_requested", "", "answer to '" + questionId + "' changed");
        if (run.workspace.hasTag("pre_implementation")) {
            run.workspace.resetTo("pre_implementation");
            run.audit.add("orchestrator", "workspace_reset", "", "to=pre_implementation");
        }
        run.approvals.keySet().removeIf(k -> k.startsWith("release@"));
        int invalidated = 0;
        for (Node x : run.nodes.values()) {
            if (x.state != State.IDLE) invalidated++;
            x.state = State.IDLE;
            x.label = "";
        }
        run.outputs.clear();
        run.audit.add("orchestrator", "nodes_invalidated", "", invalidated + " stages will run again; approvals stay valid only if the plan is unchanged");
        run.say = "Answer changed. Re-planning.";
    }

    public Run decide(String runId, String nodeId, boolean approve, String by) {
        Run run = get(runId);
        requireHuman(by);
        synchronized (run) {
            Node n = run.nodes.get(nodeId);
            if (n == null || n.state != State.WAITING || approvalReasons(run, n).isEmpty()) {
                throw new IllegalArgumentException(nodeId + " is not waiting for an approval");
            }
            List<String> reasons = approvalReasons(run, n);
            String key = approvalKey(run, n);
            run.approvalsDecided++;
            Run.Approval a = new Run.Approval(nodeId, by, approve, reasons, run.plan.hash());
            run.approvalLog.add(a);
            run.audit.add("human", "approval_decided", nodeId, (approve ? "approved" : "rejected") + " by " + by + " for plan " + run.plan.hash());
            if (approve) {
                run.approvals.put(key, a);
                n.state = State.IDLE;
                n.label = "";
            } else {
                n.state = State.FAILED;
                n.label = "rejected";
                if (run.workspace.hasTag("pre_implementation")) run.workspace.resetTo("pre_implementation");
                safeStop(run, by + " rejected " + name(nodeId) + ". Nothing was released; the code is back at the checkpoint.");
            }
        }
        tick(run);
        return run;
    }

    /** A person stops a running process. Running builds are cancelled; nothing is released. */
    public Run stop(String runId, String by) {
        Run run = get(runId);
        requireHuman(by);
        synchronized (run) {
            if (run.status != Run.Status.RUNNING) throw new IllegalArgumentException("Only a running process can be stopped");
            run.audit.add("human", "run_stopped", "", "stopped by " + by);
            for (Node x : run.nodes.values()) if (x.state == State.WAITING) { x.state = State.IDLE; x.label = ""; }
            safeStop(run, "Stopped by " + by + ".");
        }
        run.workers.forEach(f -> f.cancel(true));
        return run;
    }

    /**
     * Carry on after any stop (a rejection, a person's stop or a failed check) instead of starting
     * over: the code goes back to the checkpoint, the changes are redone and anything that needs a
     * person asks again. Approvals given earlier still hold because the plan has not changed, and
     * the run gets a fresh error budget and rollback allowance.
     */
    public Run resume(String runId, String by) {
        Run run = get(runId);
        requireHuman(by);
        synchronized (run) {
            if (run.status != Run.Status.FAILED) throw new IllegalArgumentException("Only a stopped run can be continued");
        }
        // Stages still running when the run stopped may be writing to the workspace. Cancel them, let
        // them finish (their results are discarded), then undo anything they wrote.
        run.workers.forEach(f -> f.cancel(true));
        long deadline = System.nanoTime() + 60_000_000_000L;
        while (run.inFlight.get() > 0 && System.nanoTime() < deadline) {
            try { Thread.sleep(20); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
        }
        if (run.inFlight.get() > 0) throw new IllegalArgumentException("Stages are still finishing; try again in a moment");
        synchronized (run) {
            if (run.status != Run.Status.FAILED) throw new IllegalArgumentException("Only a stopped run can be continued");
            Node from = run.nodes.values().stream().filter(x -> x.state == State.FAILED || x.state == State.STALE).findFirst().orElse(null);
            boolean checkpoint = run.workspace.hasTag("pre_implementation");
            if (checkpoint) run.workspace.resetTo("pre_implementation");
            for (Node x : run.nodes.values()) {
                boolean downstream = x.isImpl() || x.id.equals("integrate") || VERIFY.contains(x.id) || x.id.equals("docs") || x.id.equals("release_readiness");
                if (x.state != State.DONE || (checkpoint && downstream)) {
                    x.state = State.IDLE;
                    x.label = "";
                    run.outputs.remove(x.id);
                }
            }
            run.generation++;
            run.status = Run.Status.RUNNING;
            run.message = "";
            run.endedNanos = null;
            run.budgetBase = run.failedAttempts;
            run.rollbackBase = run.rollbacks;
            run.consumedApprovals.clear();
            String step = from == null ? "the checkpoint" : name(from.id);
            run.say = "Continued by " + by + " from " + step + ".";
            run.audit.add("human", "run_resumed", from == null ? "" : from.id, "continued by " + by
                    + (run.plan == null ? "" : "; plan " + run.plan.hash() + " unchanged"));
        }
        tick(run);
        return run;
    }

    private void requireHuman(String by) {
        if (!policy.isValidApprover(by)) throw new IllegalArgumentException("Answers and approvals need a named person.");
    }

    // ------------------------------------------------------------------ queries

    public Run get(String id) {
        Run r = runs.get(id);
        if (r == null) throw new java.util.NoSuchElementException("No run " + id);
        return r;
    }

    List<String> approvalReasons(Run run, Node n) {
        if (n.isImpl()) return policy.approvalReasons(catalog.recipe(n.recipeId()));
        if (n.id.equals("release_readiness")) return policy.releaseReasons();
        return List.of();
    }

    private String approvalKey(Run run, Node n) {
        return (n.id.equals("release_readiness") ? "release" : n.id) + "@" + run.plan.hash();
    }

    public Map<String, Object> metrics(Run run) {
        return RunAnalytics.metrics(run);
    }

    /** Everything the web page shows, as plain JSON. */
    public Map<String, Object> view(Run run) {
        return RunView.of(run, n -> approvalReasons(run, n));
    }

    static String name(String id) {
        return id.replace("impl:", "").replace('_', ' ');
    }

}
