-- Preserve existing data; reject inconsistent state rather than silently
-- changing which content has been published.
ALTER TABLE projects
    ADD CONSTRAINT ck_projects_status CHECK (status IN ('DRAFT', 'PUBLISHED'));

CREATE UNIQUE INDEX uq_resumes_single_active ON resumes (active) WHERE active;
