package com.weslie.portfolio.migration;

import com.weslie.portfolio.config.TestContainerConfig;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainerConfig.class)
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migrationsApplied() {
        assertEquals("portfolio_test", jdbc.queryForObject("SELECT current_database()", String.class));
        assertEquals(List.of("1", "2", "3", "4", "5"), jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success AND version IS NOT NULL ORDER BY installed_rank",
                String.class));
        assertEquals(0, flyway.info().pending().length);
        assertDoesNotThrow(() -> flyway.validate());
    }

    @Test
    void tablesCreated() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """, String.class);

        assertTrue(tables.containsAll(List.of(
                "admins", "profiles", "projects", "technologies",
                "technology_categories", "certifications", "education",
                "experiences", "media_assets", "media_deletions", "social_links", "resumes",
                "project_technology", "spring_session", "spring_session_attributes",
                "flyway_schema_history")));
    }
}
