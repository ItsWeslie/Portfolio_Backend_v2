package com.weslie.portfolio.model;

import com.weslie.portfolio.config.TestContainerConfig;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainerConfig.class)
@Transactional
class ModelPersistenceTest {

    @Autowired
    private EntityManager em;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void checkDatabase() {
        assertEquals("portfolio_test", jdbc.queryForObject("SELECT current_database()", String.class));
    }

    @Test
    void generatedIdAndTimestamps() {
        Project project = Project.builder().title("Demo").slug("demo").status("DRAFT").build();
        em.persist(project);
        em.flush();
        Long id = project.getId();
        assertNotNull(id);
        em.clear();

        Project saved = em.find(Project.class, id);
        assertNotNull(saved.getCreatedAt());
        assertNotNull(saved.getUpdatedAt());
        Instant created = saved.getCreatedAt();
        Instant updated = saved.getUpdatedAt();

        saved.setTitle("Updated demo");
        em.flush();
        em.clear();

        Project result = em.find(Project.class, id);
        assertEquals("Updated demo", result.getTitle());
        assertEquals(created, result.getCreatedAt());
        assertTrue(result.getUpdatedAt().isAfter(updated));
    }

    @Test
    void projectTechnologies() {
        TechnologyCategory category = TechnologyCategory.builder().name("Backend").build();
        em.persist(category);

        Technology technology = Technology.builder().name("Java").category(category).build();
        em.persist(technology);

        Project project = Project.builder().title("Demo").slug("demo").status("DRAFT").build();
        project.getTechnologies().add(technology);
        em.persist(project);
        em.flush();

        Long projectId = project.getId();
        Long technologyId = technology.getId();
        Long categoryId = category.getId();
        em.clear();

        Project saved = em.find(Project.class, projectId);
        assertEquals(1, saved.getTechnologies().size());
        Technology linked = saved.getTechnologies().iterator().next();
        assertEquals(technologyId, linked.getId());
        assertEquals(categoryId, linked.getCategory().getId());
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM project_technology WHERE project_id = ? AND technology_id = ?",
                Long.class, projectId, technologyId));
    }

    @Test
    void duplicateSlug() {
        jdbc.update("INSERT INTO projects (title, slug, status) VALUES (?, ?, ?)", "First", "same", "DRAFT");

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO projects (title, slug, status) VALUES (?, ?, ?)", "Second", "same", "DRAFT"));
    }

    @Test
    void duplicateEmail() {
        jdbc.update("INSERT INTO admins (email, password_hash) VALUES (?, ?)", "test@example.invalid", "test-only");

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO admins (email, password_hash) VALUES (?, ?)", "test@example.invalid", "test-only"));
    }

    @Test
    void invalidDates() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                INSERT INTO certifications (name, issuer, issued_date, expiry_date)
                VALUES ('Demo', 'Demo issuer', DATE '2026-01-02', DATE '2026-01-01')
                """));
    }

    @Test
    void referencedMediaCannotBeDeleted() {
        Long id = jdbc.queryForObject("""
                INSERT INTO media_assets (file_name, object_key, content_type, file_size, status, visibility)
                VALUES ('test.pdf', 'test/object', 'application/pdf', 10, 'READY', 'PRIVATE')
                RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO resumes (title, document_id) VALUES (?, ?)", "Demo resume", id);

        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("DELETE FROM media_assets WHERE id = ?", id));
    }

    @Test
    void onlyOneResumeCanBeActive() {
        Long document = jdbc.queryForObject("""
                INSERT INTO media_assets (file_name, object_key, content_type, file_size, status, visibility)
                VALUES ('resume.pdf', 'test/active-resume', 'application/pdf', 10, 'READY', 'PRIVATE')
                RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO resumes (title, document_id, active) VALUES (?, ?, true)", "First", document);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO resumes (title, document_id, active) VALUES (?, ?, true)", "Second", document));
    }

    @Test
    void projectStatusConstraint() {
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO projects (title, slug, status) VALUES (?, ?, ?)", "Unknown", "unknown", "OTHER"));
    }

    @Test
    void invalidDisplayOrder() {
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO technology_categories (name, display_order) VALUES (?, ?)", "Bad order", -1));
    }
}
