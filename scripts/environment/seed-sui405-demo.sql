\set ON_ERROR_STOP on
\encoding UTF8

-- Carga complementar da demonstração SUI-405.
-- Exige a base sintética C01 já importada; não é uma migration de produção.
-- Reexecutar preserva exatamente os dois alertas de demonstração.

BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM companies WHERE company_id = 'C01')
       OR NOT EXISTS (SELECT 1 FROM departments WHERE company_id = 'C01' AND department_id = 'C01-D01')
       OR NOT EXISTS (SELECT 1 FROM auth_users
                      WHERE company_id = 'C01' AND user_id = 'C01-E0358' AND access_role = 'COLLABORATOR') THEN
        RAISE EXCEPTION 'A carga SUI-405 exige C01, C01-D01 e o colaborador sintético C01-E0358.';
    END IF;
END
$$;

-- Cena do colaborador: ocorrência de segurança elegível no mês da demonstração.
INSERT INTO ai_governance_alerts (
    alert_id, company_id, user_id, department_id, occurred_at, category, severity, alert_status, rule_description
)
VALUES (
    '40500000-0000-4000-8000-000000000001', 'C01', 'C01-E0358', 'C01-D01',
    make_timestamptz(2026, 7, 31, 12, 0, 0, 'UTC'), 'RISCO_BLOQUEADO', 'CRITICA', 'ABERTO',
    'Ocorrência sintética da cena SUI-405; não representa um evento real.'
)
ON CONFLICT (alert_id) DO UPDATE
SET occurred_at = EXCLUDED.occurred_at,
    severity = EXCLUDED.severity,
    alert_status = EXCLUDED.alert_status,
    rule_description = EXCLUDED.rule_description;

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
VALUES ('sui405-orcamento-2026-07', 1, 'percentual_orcamento', 'Orçamento consumido', '72', '%')
ON CONFLICT (alert_id, evidence_key) DO UPDATE
SET display_order = EXCLUDED.display_order,
    label = EXCLUDED.label,
    evidence_value = EXCLUDED.evidence_value,
    unit = EXCLUDED.unit;

COMMIT;
