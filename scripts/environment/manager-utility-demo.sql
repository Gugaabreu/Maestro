\set ON_ERROR_STOP on

-- Avaliações sintéticas para demonstrar MET-11 em Dados e Analytics (C01-D05).
-- Preserva avaliações existentes e nunca altera os registros de chamadas.
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01') THEN
        RAISE EXCEPTION 'C01 não está marcada como empresa de demonstração.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM ai_usage_logs WHERE company_id = 'C01') THEN
        RAISE EXCEPTION 'A carga de chamadas de C01 precisa ser aplicada antes desta fixture.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM departments WHERE company_id = 'C01' AND department_id = 'C01-D05') THEN
        RAISE EXCEPTION 'Departamento de demonstração C01-D05 ausente.';
    END IF;
END $$;

WITH elegiveis AS (
    SELECT u.usage_id, u.occurred_at, u.department_id,
           DATE_TRUNC('month', u.occurred_at) AS mes,
           f.usage_id AS avaliacao_existente
    FROM ai_usage_logs u
    LEFT JOIN ai_usage_feedback f ON f.usage_id = u.usage_id
    WHERE u.company_id = 'C01'
      AND u.department_id = 'C01-D05'
      AND u.request_count > 0
      AND LOWER(TRIM(u.request_status)) = 'success'
), totais AS (
    SELECT department_id, mes,
           COUNT(*) AS elegiveis,
           COUNT(avaliacao_existente) AS avaliados
    FROM elegiveis
    GROUP BY department_id, mes
), sem_avaliacao AS (
    SELECT e.usage_id, e.occurred_at, e.department_id, e.mes,
           ROW_NUMBER() OVER (
               PARTITION BY e.department_id, e.mes
               ORDER BY e.occurred_at, e.usage_id
           ) AS posicao
    FROM elegiveis e
    WHERE e.avaliacao_existente IS NULL
)
INSERT INTO ai_usage_feedback (usage_id, usefulness_score, rated_at)
SELECT s.usage_id,
       CASE MOD(s.posicao + EXTRACT(MONTH FROM s.mes)::integer, 5)
           WHEN 0 THEN 3
           WHEN 4 THEN 5
           ELSE 4
       END,
       s.occurred_at + INTERVAL '1 minute'
FROM sem_avaliacao s
JOIN totais t ON t.department_id = s.department_id AND t.mes = s.mes
WHERE s.posicao <= LEAST(t.elegiveis, GREATEST(10, CEIL(t.elegiveis * 0.20)::bigint)) - t.avaliados
ON CONFLICT (usage_id) DO NOTHING;

-- Grupos com menos de 10 chamadas elegíveis continuam inconclusivos por definição da métrica.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM ai_usage_logs u
        LEFT JOIN ai_usage_feedback f ON f.usage_id = u.usage_id
        WHERE u.company_id = 'C01'
          AND u.department_id = 'C01-D05'
          AND u.request_count > 0
          AND LOWER(TRIM(u.request_status)) = 'success'
        GROUP BY u.department_id, DATE_TRUNC('month', u.occurred_at)
        HAVING COUNT(*) >= 10
           AND COUNT(f.usage_id) < GREATEST(10, CEIL(COUNT(*) * 0.20)::bigint)
    ) THEN
        RAISE EXCEPTION 'A cobertura mínima da utilidade não foi atingida em Dados e Analytics em algum mês elegível.';
    END IF;
END $$;

COMMIT;

SELECT DATE_TRUNC('month', u.occurred_at)::date AS mes,
       u.department_id,
       COUNT(*) AS chamadas_elegiveis,
       COUNT(f.usage_id) AS avaliacoes,
       ROUND(AVG(f.usefulness_score), 2) AS media_utilidade
FROM ai_usage_logs u
LEFT JOIN ai_usage_feedback f ON f.usage_id = u.usage_id
WHERE u.company_id = 'C01'
  AND u.department_id = 'C01-D05'
  AND u.occurred_at >= DATE '2026-01-01'
  AND u.occurred_at < DATE '2026-03-01'
  AND u.request_count > 0
  AND LOWER(TRIM(u.request_status)) = 'success'
GROUP BY 1, 2
ORDER BY 1;
