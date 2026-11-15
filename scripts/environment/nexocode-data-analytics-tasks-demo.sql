\set ON_ERROR_STOP on

-- Piloto sintético: tarefas de Dados e Analytics da NexoCode em abril/2026.
-- As chamadas já existem na carga original. Tempo, tarefa e aprovação são
-- hipóteses de demonstração, não observações do trabalho real.
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM departments WHERE company_id = 'C01'
                   AND department_id = 'C01-D05' AND department_name = 'DADOS E ANALYTICS') THEN
        RAISE EXCEPTION 'Departamento de Dados e Analytics da NexoCode não encontrado.';
    END IF;
    IF (SELECT COUNT(*) FROM ai_usage_logs u JOIN employees e
           ON e.company_id = u.company_id AND e.employee_id = u.employee_id
           WHERE u.company_id = 'C01' AND u.department_id = 'C01-D05'
             AND e.department_id = u.department_id AND e.active
             AND u.occurred_at >= TIMESTAMP '2026-04-01' AND u.occurred_at < TIMESTAMP '2026-05-01'
             AND u.request_count = 1 AND LOWER(TRIM(u.request_status)) = 'success') < 12 THEN
        RAISE EXCEPTION 'São necessárias 12 chamadas individuais elegíveis em abril/2026.';
    END IF;
    IF EXISTS (SELECT 1 FROM work_task_outcomes
               WHERE company_id = 'C01' AND source_system = 'MAESTRO_DEMO_DA_V1'
                 AND data_origin <> 'DEMONSTRACAO_SINTETICA') THEN
        RAISE EXCEPTION 'Identificador da fixture já utilizado por dados de outra origem.';
    END IF;
END $$;

DELETE FROM work_task_ai_usage l USING work_task_outcomes t
WHERE l.task_id = t.task_id AND t.company_id = 'C01' AND t.source_system = 'MAESTRO_DEMO_DA_V1';
DELETE FROM work_task_outcomes
WHERE company_id = 'C01' AND source_system = 'MAESTRO_DEMO_DA_V1';

CREATE TEMP TABLE demo_da_selected ON COMMIT DROP AS
SELECT u.usage_id, u.employee_id, u.occurred_at,
       ROW_NUMBER() OVER (ORDER BY u.occurred_at, u.usage_id)::INTEGER AS ordinal
FROM ai_usage_logs u JOIN employees e
  ON e.company_id = u.company_id AND e.employee_id = u.employee_id
WHERE u.company_id = 'C01' AND u.department_id = 'C01-D05'
  AND e.department_id = u.department_id AND e.active
  AND u.occurred_at >= TIMESTAMP '2026-04-01' AND u.occurred_at < TIMESTAMP '2026-05-01'
  AND u.request_count = 1 AND LOWER(TRIM(u.request_status)) = 'success'
ORDER BY u.occurred_at, u.usage_id LIMIT 12;

INSERT INTO work_task_outcomes (
    task_id, company_id, department_id, employee_id, task_type, complexity,
    completed_at, work_minutes, approved, revision_count,
    source_system, source_reference, data_origin
)
SELECT 'DEMO-DA-202604-' || variant.phase || '-' || LPAD(s.ordinal::TEXT, 2, '0'),
       'C01', 'C01-D05', s.employee_id,
       CASE s.ordinal % 3 WHEN 0 THEN 'RELATORIO_ANALITICO'
                          WHEN 1 THEN 'VALIDACAO_DE_DADOS'
                          ELSE 'CONSULTA_DE_INDICADORES' END,
       CASE s.ordinal % 3 WHEN 0 THEN 'COMPLEXA'
                          WHEN 1 THEN 'SIMPLES'
                          ELSE 'INTERMEDIARIA' END,
       CASE variant.phase WHEN 'SEMIA' THEN s.occurred_at - INTERVAL '1 day'
                          ELSE s.occurred_at + INTERVAL '1 hour' END,
       CASE variant.phase WHEN 'SEMIA' THEN 55 + (s.ordinal % 3) * 18 + (s.ordinal % 4) * 4
            WHEN 'COMIA' THEN CASE WHEN s.ordinal % 7 = 0 THEN 84
                                   ELSE 33 + (s.ordinal % 3) * 14 + (s.ordinal % 5) * 3 END END,
       CASE variant.phase WHEN 'SEMIA' THEN s.ordinal % 6 <> 0
                          ELSE s.ordinal % 5 <> 0 END,
       CASE variant.phase WHEN 'SEMIA' THEN (s.ordinal % 3 = 0)::INTEGER
                          ELSE (s.ordinal % 4 = 0)::INTEGER END,
       'MAESTRO_DEMO_DA_V1', variant.phase || '-' || LPAD(s.ordinal::TEXT, 2, '0'),
       'DEMONSTRACAO_SINTETICA'
FROM demo_da_selected s CROSS JOIN (VALUES ('SEMIA'), ('COMIA')) AS variant(phase);

INSERT INTO work_task_ai_usage (task_id, usage_id)
SELECT 'DEMO-DA-202604-COMIA-' || LPAD(ordinal::TEXT, 2, '0'), usage_id
FROM demo_da_selected;

DO $$
BEGIN
    IF (SELECT COUNT(*) FROM work_task_outcomes WHERE company_id = 'C01'
        AND source_system = 'MAESTRO_DEMO_DA_V1') <> 24
       OR (SELECT COUNT(*) FROM work_task_ai_usage l JOIN work_task_outcomes t
           ON t.task_id = l.task_id WHERE t.source_system = 'MAESTRO_DEMO_DA_V1') <> 12 THEN
        RAISE EXCEPTION 'Fixture incompleta; a transação será revertida.';
    END IF;
END $$;

COMMIT;
