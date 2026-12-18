package com.example.agentic;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.agentic.catalog.Catalog;
import com.example.agentic.engine.AuditLog;
import com.example.agentic.policy.Policy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Guardrails: approvals, change control, security scan and audit tamper detection. */
class PolicyTest {

    final Catalog catalog = load();
    final Policy policy = new Policy(catalog);

    static Catalog load() {
        try {
            return new Catalog("catalog");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void schemaChangesAndBuildChangesNeedApproval() {
        assertThat(policy.approvalReasons(catalog.recipe("core_storage"))).contains("Database schema migration (Flyway)");
        assertThat(policy.approvalReasons(catalog.recipe("core_scaffold"))).contains("Build or dependency change (supply chain)");
        assertThat(policy.approvalReasons(catalog.recipe("bot_filtering"))).isEmpty();
        assertThat(policy.releaseReasons()).containsExactly("Release sign-off (final quality control)");
    }

    @Test
    void agentsCannotTouchProtectedPaths() {
        assertThat(policy.changeViolations(List.of(".github/workflows/ci.yml", "src/main/resources/.env", "src/Main.java"), 10))
                .hasSize(2);
        assertThat(policy.changeViolations(List.of("src/Main.java"), 5000)).anyMatch(v -> v.contains("lines exceed"));
        assertThat(policy.changeViolations("tests_docs", List.of("src/test/java/AliasRulesTest.java", "docs/aliases.md"), 10)).isEmpty();
        assertThat(policy.changeViolations("tests_docs", List.of("src/main/java/Aliases.java"), 10)).anyMatch(v -> v.contains("app code"));
    }

    @Test
    void scanFindsInsecureCodeSecretsAndRawIps() {
        var findings = policy.scan(Map.of(
                "src/main/java/A.java", "class A { java.util.Random r = new Random(); String password = \"abcdefghijklmnopqrstuvwxyz123\"; }",
                "src/main/resources/db/migration/V9__x.sql", "ALTER TABLE clicks ADD COLUMN client_ip VARCHAR(45);"));
        assertThat(findings).extracting(f -> f.rule()).contains("SEC-RANDOM", "SECRET-GENERIC", "PII-RAW-IP");
        assertThat(findings.stream().filter(policy::isBlocking)).isNotEmpty();
    }

    @Test
    void onlyNamedPeopleMayApprove() {
        assertThat(policy.isValidApprover("pat")).isTrue();
        assertThat(policy.isValidApprover("agent")).isFalse();
        assertThat(policy.isValidApprover(" ")).isFalse();
    }

    @Test
    void editingAnAuditEntryBreaksTheHashChain(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("audit.jsonl");
        AuditLog log = new AuditLog(file);
        log.add("orchestrator", "run_created", "", "x");
        log.add("human", "approval_decided", "impl:a", "approved by pat");
        assertThat(AuditLog.verify(file)).isTrue();
        Files.writeString(file, Files.readString(file).replace("approved by pat", "approved by eve"));
        assertThat(AuditLog.verify(file)).isFalse();
    }
}
