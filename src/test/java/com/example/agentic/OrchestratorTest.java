package com.example.agentic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.agentic.engine.AuditLog;
import com.example.agentic.engine.Orchestrator;
import com.example.agentic.engine.Run;
import com.example.agentic.verify.BuildTool;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** The engine's control flow, end to end, with Gradle faked out. */
@SpringBootTest(properties = "agentic.runs=build/test-runs")
@SuppressWarnings("unchecked") // the run view is untyped JSON (maps of maps)
class OrchestratorTest {

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        BuildTool fakeBuild() {
            return new FakeBuildTool();
        }
    }

    static final String BASIC = "Build a URL shortener: paste a long link, get a short one, with click counts.";

    @Autowired
    Orchestrator o;

    @SuppressWarnings("unchecked")
    static Map<String, Object> metric(Map<String, Object> v) {
        return (Map<String, Object>) v.get("metrics");
    }

    @Test
    void greenfieldRunNeedsApprovalsAndReleasesAVerifiedBuild() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);

        assertThat(v.get("status")).isEqualTo("done");
        assertThat((List<String>) v.get("order")).contains("impl:core_scaffold", "impl:core_api", "tests", "security_scan", "api_contract", "release_readiness");
        assertThat(run.workspace().hasTag("v1.0.0")).isTrue();
        assertThat(run.workspace().exists("src/main/java/com/example/shortener/web/LinkController.java")).isTrue();
        assertThat(run.workspace().read("CHANGELOG.md")).contains("## 1.0.0");
        assertThat(AuditLog.verify(run.dir().resolve("audit.jsonl"))).isTrue();
        assertThat(Files.readString(run.dir().resolve("report.md"))).contains("Status: **done**");
        assertThat(((Map<String, Object>) metric(v).get("approvals")).get("decided")).isEqualTo(4); // 3 risky changes + release
    }

    @Test
    void ambiguousRequestAsksFirstAndReplansWhenAnAnswerChanges() throws Exception {
        Run run = o.start("Build a URL shortener that can handle lots of traffic and has better analytics.", "greenfield", List.of());
        Map<String, Object> v = Scenarios.waitFor(o, run, x -> !((List<?>) x.get("needs")).isEmpty(), 5_000);
        assertThat(((List<Map<String, Object>>) v.get("needs")).stream().map(q -> q.get("id"))).containsExactly("traffic", "analytics");

        assertThatThrownBy(() -> o.answer(run.id(), "traffic", "rate_limiting", "agent")).hasMessageContaining("named person");
        o.answer(run.id(), "traffic", "rate_limiting", "pat");
        o.answer(run.id(), "analytics", "unique_visitors", "pat");
        Scenarios.waitFor(o, run, x -> !((Map<?, ?>) x.get("waiting")).isEmpty(), 5_000);
        assertThat(run.spec().recipes()).contains("rate_limiting", "unique_visitors");

        o.answer(run.id(), "analytics", "utm_campaigns", "pat"); // change of mind mid-run
        v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.spec().recipes()).contains("utm_analytics").doesNotContain("unique_visitors");
        assertThat(metric(v).get("replans")).isEqualTo(1);
    }

    @Test
    void changesRunAfterTheChangesThatCreateTheFilesTheyNeed() throws Exception {
        Run run = o.start("Build a URL shortener with security headers.", "greenfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.plan().items().stream().filter(w -> w.recipe().equals("security_headers")).findFirst().orElseThrow().after()).contains("core_api");
    }

    @Test
    void rejectingAnApprovalStopsSafely() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of());
        Map<String, Object> v = Scenarios.waitFor(o, run, x -> !((Map<?, ?>) x.get("waiting")).isEmpty(), 5_000);
        String node = ((Map<String, Object>) v.get("waiting")).keySet().iterator().next();
        v = o.view(o.decide(run.id(), node, false, "pat"));
        assertThat(v.get("status")).isEqualTo("failed");
        assertThat((String) v.get("msg")).contains("pat rejected");
        assertThat(run.workspace().hasTag("v1.0.0")).isFalse();
    }

    @Test
    void aRejectedRunCanResumeFromTheRejectedStepWithoutStartingOver() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of());
        Map<String, Object> v = Scenarios.waitFor(o, run, x -> !((Map<?, ?>) x.get("waiting")).isEmpty(), 5_000);
        String first = ((Map<String, Object>) v.get("waiting")).keySet().iterator().next();
        o.decide(run.id(), first, true, "pat");
        v = Scenarios.waitFor(o, run, x -> ((Map<?, ?>) x.get("waiting")).keySet().stream().anyMatch(k -> !k.equals(first)), 5_000);
        String second = ((Map<String, Object>) v.get("waiting")).keySet().stream().filter(k -> !k.equals(first)).findFirst().orElseThrow();
        assertThat(o.view(o.decide(run.id(), second, false, "pat")).get("status")).isEqualTo("failed");
        assertThatThrownBy(() -> o.resume(run.id(), "agent")).hasMessageContaining("named person");

        v = o.view(o.resume(run.id(), "pat"));
        assertThat(v.get("status")).isEqualTo("running");
        v = Scenarios.waitFor(o, run, x -> ((Map<?, ?>) x.get("waiting")).containsKey(second), 5_000);
        assertThat(((Map<?, ?>) v.get("waiting")).containsKey(first)).as("earlier approval still holds").isFalse();

        v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.workspace().hasTag("v1.0.0")).isTrue();
        assertThatThrownBy(() -> o.resume(run.id(), "pat")).hasMessageContaining("stopped");
    }

    @Test
    void transientErrorIsRetriedAndUnavailableToolFallsBack() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of("transient", "unavailable"));
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(metric(v).get("retries")).isEqualTo(1);
        assertThat(metric(v).get("fallbacks")).isEqualTo(1);
        assertThat(metric(v).get("mttr_seconds")).isNotNull();
        assertThat(((Map<String, Map<String, Object>>) v.get("nodes")).get("security_scan").get("agent")).isEqualTo("security.rules");
    }

    @Test
    void badChangeIsRolledBackAndRedoneWithTheSameApprovals() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of("bad_change"));
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(((Map<String, Object>) metric(v).get("rollbacks")).get("automatic")).isEqualTo(1);
        assertThat(((Map<String, Object>) metric(v).get("approvals")).get("reused")).isEqualTo(3);
        assertThat(run.workspace().exists("src/test/java/com/example/shortener/ChaosRegressionTest.java")).isFalse();
    }

    @Test
    void secondBadChangeEndsInTerminalRollbackAndSafeStop() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of("bad_change_twice"));
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("failed");
        assertThat(((Map<String, Object>) metric(v).get("rollbacks")).get("terminal")).isEqualTo(1);
        assertThat(run.workspace().exists("src/main/java/com/example/shortener/web/LinkController.java")).isFalse();
    }

    @Test
    void afterAFailedCheckStopsTheRunAPersonCanContinueInsteadOfStartingOver() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of("bad_change_twice"));
        assertThat(Scenarios.approveUntilDone(o, run, 30_000).get("status")).isEqualTo("failed");
        assertThat(o.view(o.resume(run.id(), "pat")).get("status")).isEqualTo("running");
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.workspace().hasTag("v1.0.0")).isTrue();
    }

    @Test
    void aPersonCanStopARunningProcessAndContinueIt() throws Exception {
        Run run = o.start(BASIC, "greenfield", List.of());
        Scenarios.waitFor(o, run, x -> !((Map<?, ?>) x.get("waiting")).isEmpty(), 5_000);
        assertThatThrownBy(() -> o.stop(run.id(), "agent")).hasMessageContaining("named person");
        Map<String, Object> v = o.view(o.stop(run.id(), "pat"));
        assertThat(v.get("status")).isEqualTo("failed");
        assertThat((Map<?, ?>) v.get("waiting")).isEmpty();
        assertThatThrownBy(() -> o.stop(run.id(), "pat")).hasMessageContaining("running");
        o.resume(run.id(), "pat");
        v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
    }

    @Test
    void brownfieldAnalysesTheExistingCodeAndKeepsTheContractCompatible() throws Exception {
        Run run = o.start("Links should expire. BUG-142: link preview bots inflate click counts.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.spec().recipes()).containsExactly("link_expiration", "bot_filtering");
        assertThat(run.plan().version()).isEqualTo("1.1.0");
        assertThat(run.output("codebase_analysis").get("impact").toString()).contains("POST /api/v1/links", "tables=[links]", "preflight=ok");
        assertThat(run.output("api_contract").get("baseline")).isEqualTo(true);
        assertThat(run.workspace().hasTag("v1.1.0")).isTrue();
    }

    @Test
    void refactorKeepsTheContractUnchangedAndReleasesAPatch() throws Exception {
        Run run = o.start("Refactor LinkService: pull the daily click counting into its own class. No behaviour change.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.spec().recipes()).containsExactly("refactor_link_service");
        assertThat(run.plan().version()).isEqualTo("1.0.1");
        assertThat((java.util.List<?>) run.output("api_contract").get("added")).isEmpty();
        assertThat(run.workspace().read("src/main/java/com/example/shortener/service/LinkService.java"))
                .contains("DailyCounts.perUtcDay(").doesNotContain("TreeMap", "new LinkNotFoundException(");
        assertThat(run.workspace().hasTag("v1.0.1")).isTrue();
    }

    @Test
    void testsAndDocsOnlyChangeTouchesNoAppCode() throws Exception {
        Run run = o.start("Support keeps asking why aliases are refused. Document the alias rules and test each one.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, 30_000);
        assertThat(v.get("status")).isEqualTo("done");
        assertThat(run.spec().recipes()).containsExactly("alias_rules_docs");
        assertThat(run.plan().version()).isEqualTo("1.0.1");
        assertThat((java.util.List<?>) run.output("api_contract").get("added")).isEmpty();
        assertThat(run.workspace().log()).contains("test(alias_rules_docs)");
        assertThat(run.workspace().read("docs/aliases.md")).contains("Reserved words");
    }

    @Test
    void requestThatMapsToNothingIsRefusedInsteadOfImprovised() throws Exception {
        Run run = o.start("Make the dashboard dark mode.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.waitFor(o, run, x -> !"running".equals(x.get("status")), 10_000);
        assertThat(v.get("status")).isEqualTo("failed");
        assertThat((String) v.get("msg")).contains("do not improvise", "reviewed capability");
    }
}
