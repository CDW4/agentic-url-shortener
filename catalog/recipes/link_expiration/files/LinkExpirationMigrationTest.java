package com.example.shortener.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

/** Upgrade path: a v1 database with existing links migrates and the old links never expire. */
class LinkExpirationMigrationTest {

    private static final String URL = "jdbc:h2:mem:upgrade;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";

    @Test
    void existingRowsSurviveTheMigration() throws Exception {
        Flyway.configure().dataSource(URL, "sa", "").target(MigrationVersion.fromVersion("1")).load().migrate();
        try (Connection conn = DriverManager.getConnection(URL, "sa", "")) {
            conn.createStatement().execute(
                    "INSERT INTO links (code, target_url, is_custom, created_at) "
                            + "VALUES ('legacy1', 'https://old.example', FALSE, TIMESTAMP WITH TIME ZONE '2025-01-01 00:00:00+00')");
        }

        var result = Flyway.configure().dataSource(URL, "sa", "").target(MigrationVersion.fromVersion("2")).load().migrate();
        assertThat(result.migrationsExecuted).isEqualTo(1);

        try (Connection conn = DriverManager.getConnection(URL, "sa", "");
                ResultSet rs = conn.createStatement().executeQuery("SELECT expires_at FROM links WHERE code = 'legacy1'")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getObject(1)).isNull();
        }
    }
}
