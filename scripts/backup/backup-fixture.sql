INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
VALUES
    ('BKP-COMPANY-A', 'Backup Test A', 'Technology', 'small', 1),
    ('BKP-COMPANY-B', 'Backup Test B', 'Services', 'small', 1);

INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
VALUES
    ('BKP-DEPT-A', 'BKP-COMPANY-A', 'Engineering', 'engineering'),
    ('BKP-DEPT-B', 'BKP-COMPANY-B', 'Operations', 'operations');

INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
VALUES
    ('BKP-ROLE-A', 'BKP-COMPANY-A', 'Developer', 'developer'),
    ('BKP-ROLE-B', 'BKP-COMPANY-B', 'Analyst', 'analyst');

INSERT INTO employees (
    employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active
)
VALUES
    ('BKP-USER-A', 'BKP-COMPANY-A', 'BKP-DEPT-A', 'BKP-ROLE-A', 'senior', DATE '2024-01-10', 'CC-A', TRUE),
    ('BKP-USER-B', 'BKP-COMPANY-B', 'BKP-DEPT-B', 'BKP-ROLE-B', 'mid', DATE '2024-02-10', 'CC-B', TRUE);

INSERT INTO projects (project_id, company_id, project_name, project_type, start_date, status)
VALUES
    ('BKP-PROJECT-A', 'BKP-COMPANY-A', 'Platform A', 'software', DATE '2025-01-01', 'active'),
    ('BKP-PROJECT-B', 'BKP-COMPANY-B', 'Platform B', 'software', DATE '2025-01-01', 'active');

INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
VALUES ('BKP-TOOL', 'Backup Test Tool', 'test-provider', 'assistant', 'usage');

INSERT INTO ai_models (
    model_id, ai_tool_id, model_name, model_family,
    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens
)
VALUES ('BKP-MODEL', 'BKP-TOOL', 'backup-test-model', 'test', 0.001, 0.002);

INSERT INTO auth_users (
    user_id, company_id, email_normalized, password_hash, active, access_role
)
VALUES
    ('BKP-USER-A', 'BKP-COMPANY-A', 'backup-a@example.invalid', 'not-a-real-credential', TRUE, 'COLLABORATOR'),
    ('BKP-USER-B', 'BKP-COMPANY-B', 'backup-b@example.invalid', 'not-a-real-credential', TRUE, 'COLLABORATOR');

INSERT INTO ai_usage_logs (
    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
    application, request_count, input_tokens, output_tokens, latency_ms, request_status,
    project_id, cost_center
)
VALUES
    ('BKP-USAGE-A', TIMESTAMP '2026-09-01 10:00:00', 'BKP-USER-A', 'BKP-COMPANY-A',
     'BKP-DEPT-A', 'BKP-TOOL', 'BKP-MODEL', 'backup-test', 2, 100, 40, 120.500,
     'success', 'BKP-PROJECT-A', 'CC-A'),
    ('BKP-USAGE-B', TIMESTAMP '2026-09-01 11:00:00', 'BKP-USER-B', 'BKP-COMPANY-B',
     'BKP-DEPT-B', 'BKP-TOOL', 'BKP-MODEL', 'backup-test', 3, 50, 20, 90.000,
     'success', 'BKP-PROJECT-B', 'CC-B');

INSERT INTO builds (
    build_id, company_id, project_id, occurred_at, status, duration_seconds,
    tests_executed, tests_failed
)
VALUES
    ('BKP-BUILD-A', 'BKP-COMPANY-A', 'BKP-PROJECT-A', TIMESTAMP '2026-09-01 12:00:00',
     'success', 60, 20, 0),
    ('BKP-BUILD-B', 'BKP-COMPANY-B', 'BKP-PROJECT-B', TIMESTAMP '2026-09-01 12:30:00',
     'failed', 80, 20, 2);
