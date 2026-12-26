-- Establish the first versioned migration without introducing business tables.
-- Flyway manages flyway_schema_history; domain tables arrive in Phase 2.6.
SELECT 1;
