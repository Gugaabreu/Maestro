\set ON_ERROR_STOP on
\encoding UTF8

-- Carga complementar da demonstração SUI-405.
-- Exige a base sintética C01 já importada; não é uma migration de produção.
-- Reexecutar preserva exatamente os dois alertas de demonstração.

BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM companies WHERE company_id = 'C01')
       OR NOT EXISTS (SELECT 1
                      FROM auth_users u
                      JOIN employees e ON e.company_id = u.company_id AND e.employee_id = u.user_id
                      WHERE u.company_id = 'C01' AND u.user_id = 'C01-E0205'
                        AND u.access_role = 'COLLABORATOR' AND u.active AND e.active)
       OR NOT EXISTS (SELECT 1
                      FROM auth_users u
                      JOIN department_managers dm ON dm.company_id = u.company_id AND dm.manager_id = u.user_id
                      JOIN employees e ON e.company_id = u.company_id AND e.employee_id = u.user_id
                      WHERE u.company_id = 'C01' AND u.user_id = 'C01-E0007'
                        AND u.access_role = 'MANAGER' AND u.active AND e.active
                        AND dm.department_id = e.department_id) THEN
        RAISE EXCEPTION 'A carga SUI-405 exige o colaborador demonstrativo C01-E0205 ativo e o gestor C01-E0007 responsável pelo seu próprio departamento.';
    END IF;
END
$$;

-- Cena do colaborador: ocorrência de segurança elegível no mês da demonstração.
INSERT INTO ai_governance_alerts (
    alert_id, company_id, user_id, department_id, occurred_at, category, severity, alert_status, rule_description
)
SELECT
    '40500000-0000-4000-8000-000000000001', e.company_id, e.employee_id, e.department_id,
    make_timestamptz(2026, 7, 31, 12, 0, 0, 'UTC'), 'RISCO_BLOQUEADO', 'CRITICA', 'ABERTO',
    'Ocorrência sintética da cena SUI-405; não representa um evento real.'
FROM employees e
WHERE e.company_id = 'C01' AND e.employee_id = 'C01-E0205'
ON CONFLICT (alert_id) DO UPDATE
SET company_id = EXCLUDED.company_id,
    user_id = EXCLUDED.user_id,
    department_id = EXCLUDED.department_id,
    occurred_at = EXCLUDED.occurred_at,
    category = EXCLUDED.category,
    severity = EXCLUDED.severity,
    alert_status = EXCLUDED.alert_status,
    rule_description = EXCLUDED.rule_description,
    acknowledged_at = NULL,
    acknowledged_by = NULL,
    resolved_at = NULL,
    resolved_by = NULL,
    resolution_note = NULL;

-- Cena do administrador: alerta FinOps de orçamento ativo, com evidência sintética de 72%.
INSERT INTO finops_alerts (
    alert_id, company_id, alert_period, category, severity, alert_status, title, cause,
    recommended_action, source_reference, created_at, updated_at, resolved_at
)
VALUES (
    'sui405-orcamento-2026-07', 'C01', '2026-07', 'ORCAMENTO', 'AVISO', 'ATIVO',
    'Orçamento de IA requer atenção', 'Consumo sintético de 72% do orçamento mensal.',
    'Conferir o orçamento com a equipe financeira antes de alterar limites.',
    'demo:sui405:orcamento:2026-07', make_timestamptz(2026, 7, 31, 12, 0, 0, 'UTC'),
    make_timestamptz(2026, 7, 31, 12, 0, 0, 'UTC'), NULL
)
ON CONFLICT (company_id, category, source_reference) DO UPDATE
SET alert_period = EXCLUDED.alert_period,
    severity = EXCLUDED.severity,
    alert_status = EXCLUDED.alert_status,
    title = EXCLUDED.title,
    cause = EXCLUDED.cause,
    recommended_action = EXCLUDED.recommended_action,
    updated_at = EXCLUDED.updated_at,
    resolved_at = NULL;

INSERT INTO finops_alert_evidence (alert_id, display_order, evidence_key, label, evidence_value, unit)
VALUES ('sui405-orcamento-2026-07', 99, 'percentual_orcamento', 'Orçamento consumido', '72', '%')
ON CONFLICT (alert_id, evidence_key) DO UPDATE
SET display_order = EXCLUDED.display_order,
    label = EXCLUDED.label,
    evidence_value = EXCLUDED.evidence_value,
    unit = EXCLUDED.unit;

COMMIT;
