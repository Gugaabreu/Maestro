\set ON_ERROR_STOP on

-- Contas previsíveis para a demonstracao local da NexoCode.
-- A senha vem do bootstrap local, configurado fora do Git.
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01') THEN
        RAISE EXCEPTION 'A empresa C01 deve estar marcada como demonstracao sintetica.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM auth_users
                   WHERE user_id = 'PLATFORM-BOOTSTRAP' AND access_role = 'PLATFORM_ADMIN'
                     AND active AND password_hash IS NOT NULL) THEN
        RAISE EXCEPTION 'Bootstrap local ativo necessario para obter a senha das contas de demonstracao.';
    END IF;
    IF (SELECT count(*) FROM auth_users u JOIN employees e
        ON e.company_id = u.company_id AND e.employee_id = u.user_id
        WHERE u.company_id = 'C01' AND u.active AND e.active
          AND u.user_id IN ('C01-E0002', 'C01-E0007', 'C01-E0205')) <> 3 THEN
        RAISE EXCEPTION 'Faltam colaboradores ativos para as tres contas de demonstracao.';
    END IF;
    IF EXISTS (SELECT 1 FROM auth_users
               WHERE email_normalized IN ('admin.demo@nexocode.local',
                                          'gestor.demo@nexocode.local',
                                          'colaborador205.demo@nexocode.local')
                 AND user_id NOT IN ('C01-E0002', 'C01-E0007', 'C01-E0205')) THEN
        RAISE EXCEPTION 'Um email de demonstracao pertence a outro usuario.';
    END IF;
END $$;

UPDATE auth_users u
SET email_normalized = v.email, access_role = v.role,
    password_hash = bootstrap.password_hash, active = TRUE
FROM (VALUES
    ('C01-E0002', 'admin.demo@nexocode.local', 'TENANT_ADMIN'),
    ('C01-E0007', 'gestor.demo@nexocode.local', 'MANAGER'),
    ('C01-E0205', 'colaborador205.demo@nexocode.local', 'COLLABORATOR')
) AS v(user_id, email, role)
CROSS JOIN (SELECT password_hash FROM auth_users
            WHERE user_id = 'PLATFORM-BOOTSTRAP') bootstrap
WHERE u.company_id = 'C01' AND u.user_id = v.user_id;

-- O papel de gestor e o seu escopo organizacional formam uma única identidade.
-- Mantém a conta demonstrativa coerente mesmo ao reaplicar o script.
INSERT INTO department_managers (manager_id, company_id, department_id)
SELECT u.user_id, u.company_id, e.department_id
FROM auth_users u
JOIN employees e
  ON e.company_id = u.company_id
 AND e.employee_id = u.user_id
WHERE u.company_id = 'C01'
  AND u.user_id = 'C01-E0007'
  AND u.access_role = 'MANAGER'
  AND u.active
  AND e.active
ON CONFLICT (manager_id) DO UPDATE
SET company_id = EXCLUDED.company_id,
    department_id = EXCLUDED.department_id;

COMMIT;
