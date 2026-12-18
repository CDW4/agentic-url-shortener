package com.example.agentic;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.agentic.engine.AuditLog;
import com.example.agentic.engine.Orchestrator;
import com.example.agentic.engine.Run;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The deliverable scenarios, for real: Gradle compiles and tests the generated service.
 * Run with `gradle e2eTest` (several minutes). Each run leaves ~/.agentic-sdlc/runs/&lt;id&gt;/ with the
 * workspace (a git repository), audit.jsonl, report.md and metrics.json.
 */
@Tag("e2e")
@SpringBootTest(properties = {"agentic.runs=${user.home}/.agentic-sdlc/runs", "agentic.warmup=false"})
class EndToEndScenariosTest {

    static final long TIMEOUT = 30 * 60_000;

    @Autowired
    Orchestrator o;

    @Test
    void greenfield() throws Exception {
        Run run = o.start("Build a URL shortener: paste a long link, get a short one, with an optional custom ending and click counts.", "greenfield", List.of());
        assertDone(run, Scenarios.approveUntilDone(o, run, TIMEOUT));
    }

    @Test
    void brownfield() throws Exception {
        Run run = o.start("Links should expire after a while. BUG-142: link preview bots inflate our click counts.", "brownfield", List.of("transient", "unavailable"));
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, TIMEOUT);
        assertDone(run, v);
        assertThat(run.output("api_contract").get("baseline")).isEqualTo(true);
    }

    @Test
    void refactor() throws Exception {
        Run run = o.start("Refactor LinkService: pull the daily click counting into its own class. No behaviour change.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, TIMEOUT);
        assertDone(run, v);
        assertThat(run.plan().version()).isEqualTo("1.0.1");
        assertThat((java.util.List<?>) run.output("api_contract").get("added")).isEmpty();
    }

    @Test
    void testsAndDocs() throws Exception {
        Run run = o.start("Support keeps asking why aliases are refused. Document the alias rules and test each one.", "brownfield", List.of());
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, TIMEOUT);
        assertDone(run, v);
        assertThat((java.util.List<?>) run.output("api_contract").get("added")).isEmpty();
    }

    @Test
    void ambiguous() throws Exception {
        Run run = o.start("Build a URL shortener. We need to handle way more traffic, have better analytics, and it should be secure too.", "greenfield", List.of());
        Scenarios.waitFor(o, run, v -> !((List<?>) v.get("needs")).isEmpty(), 60_000);
        o.answer(run.id(), "traffic", "rate_limiting", "product-owner");
        o.answer(run.id(), "analytics", "unique_visitors", "product-owner");
        Scenarios.waitFor(o, run, v -> !((Map<?, ?>) v.get("waiting")).isEmpty(), 60_000);
        o.answer(run.id(), "analytics", "utm_campaigns", "product-owner"); // change of mind: re-plan
        assertDone(run, Scenarios.approveUntilDone(o, run, TIMEOUT));
        assertThat(run.spec().recipes()).contains("rate_limiting", "utm_analytics", "security_headers");
    }

    @Test
    void rollback() throws Exception {
        Run run = o.start("Build a URL shortener where links can expire.", "greenfield", List.of("bad_change"));
        Map<String, Object> v = Scenarios.approveUntilDone(o, run, TIMEOUT);
        assertDone(run, v);
        assertThat(v.get("metrics").toString()).contains("automatic=1");
    }

    private static void assertDone(Run run, Map<String, Object> v) throws Exception {
        assertThat(v.get("status")).as(String.valueOf(v.get("msg"))).isEqualTo("done");
        assertThat(run.workspace().hasTag("v" + run.plan().version())).isTrue();
        assertThat(AuditLog.verify(run.dir().resolve("audit.jsonl"))).isTrue();
    }
}
