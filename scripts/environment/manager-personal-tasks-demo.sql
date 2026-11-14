\set ON_ERROR_STOP on

-- Tarefas pessoais sintéticas do Gerente 007; não cria nem altera chamadas de IA.
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01')
       OR NOT EXISTS (SELECT 1 FROM employees WHERE company_id = 'C01'
                      AND employee_id = 'C01-E0007' AND department_id = 'C01-D05') THEN
        RAISE EXCEPTION 'Perfil de demonstração do Gerente 007 indisponível.';
    END IF;
    IF EXISTS (SELECT 1 FROM work_task_outcomes
               WHERE company_id = 'C01' AND source_system = 'MAESTRO_DEMO_MANAGER_V1'
                 AND data_origin <> 'DEMONSTRACAO_SINTETICA') THEN
        RAISE EXCEPTION 'Identificador da fixture pertence a dados de outra origem.';
    END IF;
END $$;

DELETE FROM work_task_ai_usage l USING work_task_outcomes t
WHERE l.task_id = t.task_id AND t.company_id = 'C01'
  AND t.source_system = 'MAESTRO_DEMO_MANAGER_V1';
DELETE FROM work_task_outcomes WHERE company_id = 'C01'
  AND source_system = 'MAESTRO_DEMO_MANAGER_V1';

CREATE TEMP TABLE manager_usage ON COMMIT DROP AS
SELECT u.usage_id, u.occurred_at, u.department_id,
       ROW_NUMBER() OVER (ORDER BY u.occurred_at, u.usage_id)::integer AS numero
FROM ai_usage_logs u
WHERE u.company_id = 'C01' AND u.employee_id = 'C01-E0007'
  AND u.occurred_at >= TIMESTAMP '2026-04-01' AND u.occurred_at < TIMESTAMP '2026-05-01'
  AND u.request_count > 0 AND LOWER(TRIM(u.request_status)) = 'success'
  AND NOT EXISTS (SELECT 1 FROM work_task_ai_usage l WHERE l.usage_id = u.usage_id)
ORDER BY u.occurred_at, u.usage_id LIMIT 3;

DO $$
BEGIN
    IF (SELECT COUNT(*) FROM manager_usage) <> 3 THEN
        RAISE EXCEPTION 'São necessárias três chamadas livres do Gerente 007 em abril de 2026.';
    END IF;
END $$;

INSERT INTO work_task_outcomes (
    task_id, company_id, department_id, employee_id, task_type, complexity,
    completed_at, work_minutes, approved, revision_count,
    source_system, source_reference, data_origin
)
SELECT 'DEMO-MANAGER-202604-' || variant.phase || '-' || s.numero,
       'C01', s.department_id, 'C01-E0007', 'RELATORIO_ANALITICO', 'INTERMEDIARIA',
       s.occurred_at + INTERVAL '1 minute',
       CASE variant.phase WHEN 'SEMIA' THEN 105 + s.numero * 12
                          ELSE 60 + s.numero * 8 END,
       TRUE, 0, 'MAESTRO_DEMO_MANAGER_V1', variant.phase || '-' || s.numero,
       'DEMONSTRACAO_SINTETICA'
FROM manager_usage s CROSS JOIN (VALUES ('SEMIA'), ('COMIA')) AS variant(phase);

INSERT INTO work_task_ai_usage (task_id, usage_id)
SELECT 'DEMO-MANAGER-202604-COMIA-' || numero, usage_id FROM manager_usage;

DO $$
BEGIN
    IF (SELECT COUNT(*) FROM work_task_outcomes WHERE company_id = 'C01'
        AND source_system = 'MAESTRO_DEMO_MANAGER_V1') <> 6 THEN
        RAISE EXCEPTION 'Fixture pessoal do gestor incompleta.';
    END IF;
END $$;

COMMIT;
