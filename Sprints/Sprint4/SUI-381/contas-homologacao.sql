\set ON_ERROR_STOP on

BEGIN;

DO $$
BEGIN
    IF NOT starts_with(current_database(), 'maestro_sui381_')
       OR NOT EXISTS (SELECT 1 FROM auth_users WHERE user_id = 'PLATFORM-BOOTSTRAP'
                      AND access_role = 'PLATFORM_ADMIN' AND active)
       OR NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01') THEN
        RAISE EXCEPTION 'Use um banco descartável maestro_sui381_ com carga sintética e bootstrap local.';
    END IF;
END $$;

-- A base de eventos da SUI-378 já está no JAR. Estes registros só habilitam
-- dois logins sintéticos no banco descartável para percorrer os outros cenários.
INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
SELECT id, 'Empresa sintética ' || id, 'Tecnologia', 'Pequena', 1
FROM (VALUES ('C05'), ('C09')) AS empresa(id) ON CONFLICT DO NOTHING;
INSERT INTO demo_tenants (company_id, marked_at)
VALUES ('C05', CURRENT_TIMESTAMP), ('C09', CURRENT_TIMESTAMP) ON CONFLICT DO NOTHING;
INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
SELECT id || '-SUI381-DEP', id, 'Homologação SUI-381', 'homologação sui-381'
FROM (VALUES ('C05'), ('C09')) AS empresa(id) ON CONFLICT DO NOTHING;
INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
SELECT id || '-SUI381-CARGO', id, 'Homologação SUI-381', 'homologação sui-381'
FROM (VALUES ('C05'), ('C09')) AS empresa(id) ON CONFLICT DO NOTHING;
INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active)
SELECT id || '-SUI381-ADMIN', id, id || '-SUI381-DEP', id || '-SUI381-CARGO', 'Pleno', DATE '2024-01-01', TRUE
FROM (VALUES ('C05'), ('C09')) AS empresa(id) ON CONFLICT DO NOTHING;
INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
SELECT id || '-SUI381-ADMIN', id, lower(id) || '.fixture.sui381@example.invalid', bootstrap.password_hash,
       TRUE, 'TENANT_ADMIN', 'Admin de homologação'
FROM (VALUES ('C05'), ('C09')) AS empresa(id)
CROSS JOIN (SELECT password_hash FROM auth_users WHERE user_id = 'PLATFORM-BOOTSTRAP') bootstrap
ON CONFLICT DO NOTHING;

CREATE TEMP TABLE contas_sui381 ON COMMIT DROP AS
WITH candidatos AS (
    SELECT u.company_id, u.user_id,
           row_number() OVER (PARTITION BY u.company_id ORDER BY u.user_id) AS ordem
    FROM auth_users u
    JOIN employees e ON e.company_id = u.company_id AND e.employee_id = u.user_id
    WHERE u.company_id IN ('C01', 'C05', 'C09') AND u.active AND e.active
      AND u.user_id NOT IN ('C01-E0003', 'C01-E0012')
)
SELECT company_id, user_id, lower(company_id) || '.admin.sui381@example.invalid' AS email, 'TENANT_ADMIN' AS papel
FROM candidatos WHERE ordem = 1
UNION ALL
SELECT 'C01', 'C01-E0003', 'c01.colaborador.sui381@example.invalid', 'COLLABORATOR'
UNION ALL
SELECT 'C01', 'C01-E0012', 'c01.segundo.sui381@example.invalid', 'COLLABORATOR';

DO $$
BEGIN
    IF (SELECT count(*) FROM contas_sui381 c
        JOIN auth_users u ON u.company_id = c.company_id AND u.user_id = c.user_id AND u.active
        JOIN employees e ON e.company_id = c.company_id AND e.employee_id = c.user_id AND e.active) <> 5 THEN
        RAISE EXCEPTION 'Contas sintéticas necessárias não encontradas na carga.';
    END IF;
END $$;

UPDATE auth_users u
SET email_normalized = c.email, access_role = c.papel, password_hash = bootstrap.password_hash
FROM contas_sui381 c
CROSS JOIN (SELECT password_hash FROM auth_users WHERE user_id = 'PLATFORM-BOOTSTRAP') bootstrap
WHERE u.company_id = c.company_id AND u.user_id = c.user_id;

COMMIT;
