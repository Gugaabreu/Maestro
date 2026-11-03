\set ON_ERROR_STOP on

-- Massa mínima, determinística e descartável para a homologação SUI-360.
-- As contas corporativas reutilizam somente o hash do bootstrap local; nenhuma senha é versionada.
BEGIN;

INSERT INTO companies (company_id, company_name, industry, company_size, employee_count) VALUES
    ('E2E-DEMO', 'Empresa E2E Completa', 'Tecnologia', 'Média', 4),
    ('E2E-INCOMPLETE', 'Empresa E2E Incompleta', 'Tecnologia', 'Pequena', 1),
    ('E2E-OTHER', 'Empresa E2E Externa', 'Serviços', 'Pequena', 1);

INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES
    ('E2E-DEMO-MANAGED', 'E2E-DEMO', 'Engenharia E2E', 'engenharia e2e'),
    ('E2E-DEMO-OTHER', 'E2E-DEMO', 'Financeiro E2E', 'financeiro e2e'),
    ('E2E-INC-DEP', 'E2E-INCOMPLETE', 'Laboratório Incompleto', 'laboratório incompleto'),
    ('E2E-OTHER-DEP', 'E2E-OTHER', 'Departamento Externo', 'departamento externo');

INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES
    ('E2E-ROLE-ADMIN', 'E2E-DEMO', 'Administrador', 'administrador'),
    ('E2E-ROLE-MANAGER', 'E2E-DEMO', 'Gerente', 'gerente'),
    ('E2E-ROLE-ANALYST', 'E2E-DEMO', 'Analista', 'analista'),
    ('E2E-INC-ROLE', 'E2E-INCOMPLETE', 'Analista', 'analista'),
    ('E2E-OTHER-ROLE', 'E2E-OTHER', 'Analista', 'analista');

INSERT INTO employees (
    employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active
) VALUES
    ('E2E-TENANT-ADMIN', 'E2E-DEMO', 'E2E-DEMO-OTHER', 'E2E-ROLE-ADMIN', 'Sênior', DATE '2025-01-01', 'CC-E2E-OTHER', TRUE),
    ('E2E-MANAGER', 'E2E-DEMO', 'E2E-DEMO-MANAGED', 'E2E-ROLE-MANAGER', 'Sênior', DATE '2025-01-01', 'CC-E2E-MANAGED', TRUE),
    ('E2E-COLLABORATOR', 'E2E-DEMO', 'E2E-DEMO-MANAGED', 'E2E-ROLE-ANALYST', 'Pleno', DATE '2025-01-01', 'CC-E2E-MANAGED', TRUE),
    ('E2E-OTHER-EMPLOYEE', 'E2E-DEMO', 'E2E-DEMO-OTHER', 'E2E-ROLE-ANALYST', 'Júnior', DATE '2025-01-01', 'CC-E2E-OTHER', TRUE),
    ('E2E-INC-EMPLOYEE', 'E2E-INCOMPLETE', 'E2E-INC-DEP', 'E2E-INC-ROLE', 'Pleno', DATE '2025-01-01', 'CC-E2E-INC', TRUE),
    ('E2E-EXTERNAL-EMPLOYEE', 'E2E-OTHER', 'E2E-OTHER-DEP', 'E2E-OTHER-ROLE', 'Pleno', DATE '2025-01-01', 'CC-E2E-EXTERNAL', TRUE);

INSERT INTO auth_users (
    user_id, company_id, email_normalized, password_hash, active, access_role, full_name
)
SELECT fixture.user_id, fixture.company_id, fixture.email, bootstrap.password_hash,
       TRUE, fixture.access_role, fixture.full_name
FROM (VALUES
    ('E2E-TENANT-ADMIN', 'E2E-DEMO', 'tenant-admin.e2e@qsoft.local', 'TENANT_ADMIN', 'Tenant Admin E2E'),
    ('E2E-MANAGER', 'E2E-DEMO', 'manager.e2e@qsoft.local', 'MANAGER', 'Manager E2E'),
    ('E2E-COLLABORATOR', 'E2E-DEMO', 'collaborator.e2e@qsoft.local', 'COLLABORATOR', 'Collaborator E2E')
) AS fixture(user_id, company_id, email, access_role, full_name)
CROSS JOIN LATERAL (
    SELECT password_hash FROM auth_users WHERE access_role = 'PLATFORM_ADMIN' ORDER BY user_id LIMIT 1
) bootstrap;

INSERT INTO department_managers (manager_id, company_id, department_id)
VALUES ('E2E-MANAGER', 'E2E-DEMO', 'E2E-DEMO-MANAGED');
INSERT INTO department_primary_managers (company_id, department_id, manager_id)
VALUES ('E2E-DEMO', 'E2E-DEMO-MANAGED', 'E2E-MANAGER');

INSERT INTO projects (project_id, company_id, project_name, project_type, start_date, status) VALUES
    ('E2E-DEMO-PROJECT', 'E2E-DEMO', 'Projeto E2E', 'Interno', DATE '2026-01-01', 'Ativo'),
    ('E2E-INC-PROJECT', 'E2E-INCOMPLETE', 'Projeto Incompleto', 'Interno', DATE '2026-01-01', 'Ativo'),
    ('E2E-OTHER-PROJECT', 'E2E-OTHER', 'Projeto Externo', 'Interno', DATE '2026-01-01', 'Ativo');

INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
VALUES ('E2E-TOOL', 'Ferramenta E2E', 'Provedor E2E', 'Assistente', 'TESTE');
INSERT INTO ai_models (
    model_id, ai_tool_id, model_name, model_family,
    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens
) VALUES ('E2E-MODEL', 'E2E-TOOL', 'Modelo E2E', 'E2E', 0.001, 0.002);

INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date) VALUES
    ('E2E-DEMO', 'E2E-TOOL', 'Aprovado', DATE '2026-01-01'),
    ('E2E-INCOMPLETE', 'E2E-TOOL', 'Aprovado', DATE '2026-01-01'),
    ('E2E-OTHER', 'E2E-TOOL', 'Aprovado', DATE '2026-01-01');
INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id)
SELECT approved_ai_tool_id, company_id, department_id
FROM approved_ai_tools
JOIN (VALUES
    ('E2E-DEMO', 'E2E-DEMO-MANAGED'),
    ('E2E-DEMO', 'E2E-DEMO-OTHER'),
    ('E2E-INCOMPLETE', 'E2E-INC-DEP'),
    ('E2E-OTHER', 'E2E-OTHER-DEP')
) allowed(company_id, department_id) USING (company_id)
WHERE ai_tool_id = 'E2E-TOOL';

INSERT INTO ai_usage_logs (
    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
    application, request_count, input_tokens, output_tokens, latency_ms, request_status, project_id, cost_center
) VALUES
    ('E2E-U1', TIMESTAMP '2026-07-10 10:00:00', 'E2E-MANAGER', 'E2E-DEMO', 'E2E-DEMO-MANAGED', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 10, 100, 50, 100, 'success', 'E2E-DEMO-PROJECT', 'CC-E2E-MANAGED'),
    ('E2E-U2', TIMESTAMP '2026-07-11 10:00:00', 'E2E-COLLABORATOR', 'E2E-DEMO', 'E2E-DEMO-MANAGED', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 20, 200, 100, 100, 'success', 'E2E-DEMO-PROJECT', 'CC-E2E-MANAGED'),
    ('E2E-U3', TIMESTAMP '2026-07-12 10:00:00', 'E2E-TENANT-ADMIN', 'E2E-DEMO', 'E2E-DEMO-OTHER', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 5, 50, 25, 100, 'error', 'E2E-DEMO-PROJECT', 'CC-E2E-OTHER'),
    ('E2E-U4', TIMESTAMP '2026-07-13 10:00:00', 'E2E-OTHER-EMPLOYEE', 'E2E-DEMO', 'E2E-DEMO-OTHER', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 5, 50, 25, 100, 'success', 'E2E-DEMO-PROJECT', 'CC-E2E-OTHER'),
    ('E2E-I1', TIMESTAMP '2026-07-14 10:00:00', 'E2E-INC-EMPLOYEE', 'E2E-INCOMPLETE', 'E2E-INC-DEP', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 10, 100, 50, 100, 'success', 'E2E-INC-PROJECT', 'CC-E2E-INC'),
    ('E2E-X1', TIMESTAMP '2026-07-14 11:00:00', 'E2E-EXTERNAL-EMPLOYEE', 'E2E-OTHER', 'E2E-OTHER-DEP', 'E2E-TOOL', 'E2E-MODEL', 'E2E', 1, 10, 5, 100, 'success', 'E2E-OTHER-PROJECT', 'CC-E2E-EXTERNAL');

INSERT INTO ai_billing (
    billing_id, company_id, billing_month, provider, ai_tool_id, model_id,
    cost_center, usage_quantity, total_cost, currency
) VALUES
    ('E2E-B1', 'E2E-DEMO', DATE '2026-07-01', 'Provedor E2E', 'E2E-TOOL', 'E2E-MODEL', 'CC-E2E-MANAGED', 1, 8, 'USD'),
    ('E2E-B2', 'E2E-DEMO', DATE '2026-07-01', 'Provedor E2E', 'E2E-TOOL', NULL, 'CC-E2E-OTHER', 1, 2, 'USD');
INSERT INTO ai_budgets (company_id, cost_center, budget_year, budget_month, budget_amount) VALUES
    ('E2E-DEMO', 'CC-E2E-MANAGED', 2026, 7, 15),
    ('E2E-DEMO', 'CC-E2E-OTHER', 2026, 7, 5);

INSERT INTO security_events (
    event_id, company_id, employee_id, department_id, occurred_at, ai_tool_id,
    event_type, severity, policy_id, action_taken
) VALUES
    ('E2E-SEC-1', 'E2E-DEMO', 'E2E-COLLABORATOR', 'E2E-DEMO-MANAGED', TIMESTAMP '2026-07-15 10:00:00', 'E2E-TOOL', 'POLICY_BLOCK', 'Alta', 'E2E-POLICY', 'Bloqueado'),
    ('E2E-SEC-2', 'E2E-DEMO', 'E2E-MANAGER', 'E2E-DEMO-MANAGED', TIMESTAMP '2026-07-16 10:00:00', 'E2E-TOOL', 'POLICY_BLOCK', 'Média', 'E2E-POLICY', 'Bloqueado');

COMMIT;
