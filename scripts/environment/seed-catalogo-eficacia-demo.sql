-- SUI-394: massa exclusivamente sintética para demonstrar o catálogo de eficácia na C01.
-- Execute somente em banco descartável de demonstração após as migrations e a carga organizacional.
BEGIN;

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01') THEN
    RAISE EXCEPTION 'A fixture SUI-394 só pode ser aplicada ao tenant demonstrativo C01';
  END IF;
END $$;

CREATE TEMP TABLE sui394_parametros ON COMMIT DROP AS
SELECT date_trunc('month', CURRENT_TIMESTAMP) - INTERVAL '1 month' + INTERVAL '14 days' AS event_at,
       to_char(date_trunc('month', CURRENT_TIMESTAMP) - INTERVAL '1 month', 'YYYY-MM') AS period;

CREATE TEMP TABLE sui394_departamento ON COMMIT DROP AS
SELECT department_id FROM employees
WHERE company_id = 'C01' AND active = TRUE
GROUP BY department_id HAVING COUNT(*) >= 5
ORDER BY department_id LIMIT 1;

DO $$ BEGIN
  IF (SELECT COUNT(*) FROM sui394_departamento) <> 1 THEN
    RAISE EXCEPTION 'A fixture SUI-394 requer cinco funcionários ativos no mesmo departamento da C01';
  END IF;
END $$;

-- Os participantes da fixture são sintéticos, inativos e não possuem acesso. Assim, a
-- demonstração não altera vínculos nem métricas dos funcionários reais da C01.
INSERT INTO employees (
  employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active
)
SELECT 'C01-SUI394-DEMO-' || lpad(numero::text, 2, '0'), 'C01', base.department_id,
       base.job_role_id, 'Demonstração', p.event_at::date, 'DEMO-SUI394', FALSE
FROM generate_series(1, 5) numero
CROSS JOIN sui394_parametros p
CROSS JOIN LATERAL (
  SELECT e.department_id, e.job_role_id
  FROM employees e
  WHERE e.company_id = 'C01' AND e.active = TRUE
    AND e.department_id = (SELECT department_id FROM sui394_departamento)
  ORDER BY e.employee_id LIMIT 1
) base
WHERE TRUE
ON CONFLICT (employee_id) DO UPDATE SET
  department_id = EXCLUDED.department_id,
  job_role_id = EXCLUDED.job_role_id,
  seniority = EXCLUDED.seniority,
  hire_date = EXCLUDED.hire_date,
  cost_center = EXCLUDED.cost_center,
  active = FALSE
WHERE employees.company_id = 'C01';

-- Na primeira execução, o gatilho cria o vínculo aberto no instante atual. Quando o evento
-- demonstrativo pertence ao mês anterior, acrescentamos somente um trecho histórico dos
-- colaboradores sintéticos, sem reescrever qualquer vínculo organizacional preexistente.
INSERT INTO employee_membership_history (
  company_id, employee_id, department_id, active, valid_from, valid_to
)
SELECT 'C01', e.employee_id, e.department_id, FALSE, p.event_at, h.valid_from
FROM employees e
JOIN employee_membership_history h
  ON h.company_id = e.company_id AND h.employee_id = e.employee_id AND h.valid_to IS NULL
CROSS JOIN sui394_parametros p
WHERE e.company_id = 'C01' AND e.employee_id LIKE 'C01-SUI394-DEMO-%'
  AND p.event_at < h.valid_from
  AND NOT EXISTS (
    SELECT 1 FROM employee_membership_history anterior
    WHERE anterior.company_id = e.company_id AND anterior.employee_id = e.employee_id
      AND anterior.department_id = e.department_id
      AND anterior.valid_from <= p.event_at AND p.event_at < anterior.valid_to
  );

CREATE TEMP TABLE sui394_demo ON COMMIT DROP AS
WITH variantes AS (
  SELECT l.lesson_id, t.code,
         ROW_NUMBER() OVER (PARTITION BY t.code ORDER BY CASE l.role WHEN 'MANAGER' THEN 0 ELSE 1 END, l.origin, l.lesson_id) variante
  FROM learning_lessons l
  JOIN learning_techniques t ON t.technique_id = l.technique_id
  WHERE t.active = TRUE AND l.corpus_version = t.corpus_version
), licoes AS (
  SELECT lesson_id, ROW_NUMBER() OVER (ORDER BY code) AS grupo
  FROM variantes WHERE variante = 1
  ORDER BY code
  LIMIT 3
), pessoas AS (
  SELECT employee_id, ROW_NUMBER() OVER (ORDER BY employee_id) AS numero
  FROM employees WHERE company_id = 'C01' AND active = FALSE
    AND employee_id LIKE 'C01-SUI394-DEMO-%'
    AND department_id = (SELECT department_id FROM sui394_departamento)
  ORDER BY employee_id LIMIT 5
)
SELECT (md5('sui394:' || l.lesson_id || ':' || p.employee_id)::uuid) offer_id,
       l.lesson_id, l.grupo, p.employee_id, p.numero
FROM licoes l CROSS JOIN pessoas p;

DO $$ BEGIN
  IF (SELECT COUNT(*) FROM sui394_demo) <> 15 OR (SELECT COUNT(DISTINCT grupo) FROM sui394_demo) <> 3 THEN
    RAISE EXCEPTION 'A fixture SUI-394 não conseguiu preparar três lições distintas com cinco conclusões';
  END IF;
END $$;

DO $$ BEGIN
  IF (SELECT COUNT(DISTINCT d.employee_id)
      FROM sui394_demo d CROSS JOIN sui394_parametros p
      JOIN employee_membership_history h
        ON h.company_id = 'C01' AND h.employee_id = d.employee_id
       AND h.department_id = (SELECT department_id FROM sui394_departamento)
       AND h.valid_from <= p.event_at AND (h.valid_to IS NULL OR p.event_at < h.valid_to)) <> 5 THEN
    RAISE EXCEPTION 'A fixture SUI-394 não conseguiu reconciliar o escopo histórico do departamento';
  END IF;
END $$;

INSERT INTO learning_offers (
  offer_id, company_id, employee_id, lesson_id, rule_id, offered_at, state, period, indicator_snapshot
)
SELECT offer_id, 'C01', employee_id, lesson_id, NULL,
       p.event_at, 'CONCLUIDA', p.period,
       CASE grupo
         WHEN 1 THEN '{"demo":true,"successRateBefore":70,"successRateAfter":82,"tokensPerCallBefore":100,"tokensPerCallAfter":88}'::jsonb
         WHEN 3 THEN '{"demo":true,"successRateBefore":80,"successRateAfter":68,"tokensPerCallBefore":90,"tokensPerCallAfter":105}'::jsonb
         ELSE '{"demo":true}'::jsonb
       END
FROM sui394_demo CROSS JOIN sui394_parametros p
WHERE TRUE
ON CONFLICT (offer_id) DO UPDATE SET
  offered_at = EXCLUDED.offered_at,
  state = EXCLUDED.state,
  period = EXCLUDED.period,
  indicator_snapshot = EXCLUDED.indicator_snapshot;

INSERT INTO learning_progress (offer_id, step, seen_at)
SELECT offer_id, step, p.event_at + INTERVAL '5 minutes'
FROM sui394_demo CROSS JOIN sui394_parametros p
CROSS JOIN (VALUES ('TEORIA'), ('CONCEITO'), ('PRATICA'), ('DESAFIO')) passos(step)
WHERE TRUE
ON CONFLICT (offer_id, step) DO UPDATE SET seen_at = EXCLUDED.seen_at;

INSERT INTO learning_challenge_results (
  offer_id, attempt, result, criteria_met, criteria_unmet, evaluated_at, idempotency_key
)
SELECT offer_id, 1,
       CASE WHEN grupo = 1 OR (grupo = 2 AND numero <= 3) OR (grupo = 3 AND numero = 1)
            THEN 'APROVADO' ELSE 'NAO_APROVADO' END,
       '[]'::jsonb, '[]'::jsonb, p.event_at + INTERVAL '10 minutes', 'demo-sui394-' || offer_id
FROM sui394_demo CROSS JOIN sui394_parametros p
WHERE TRUE
ON CONFLICT (offer_id, attempt) DO UPDATE SET
  result = EXCLUDED.result,
  criteria_met = EXCLUDED.criteria_met,
  criteria_unmet = EXCLUDED.criteria_unmet,
  evaluated_at = EXCLUDED.evaluated_at,
  idempotency_key = EXCLUDED.idempotency_key;

INSERT INTO learning_feedback (offer_id, usefulness_score, recorded_at)
SELECT offer_id, CASE grupo WHEN 1 THEN 5 WHEN 2 THEN 3 ELSE 2 END,
       p.event_at + INTERVAL '12 minutes'
FROM sui394_demo CROSS JOIN sui394_parametros p
WHERE TRUE
ON CONFLICT (offer_id) DO UPDATE SET
  usefulness_score = EXCLUDED.usefulness_score,
  recorded_at = EXCLUDED.recorded_at;

DO $$ BEGIN
  IF (SELECT COUNT(*) FROM learning_offers o JOIN sui394_demo d USING (offer_id)
      WHERE o.company_id = 'C01' AND o.state = 'CONCLUIDA'
        AND o.indicator_snapshot ->> 'demo' = 'true') <> 15
     OR (SELECT COUNT(*) FROM learning_feedback f JOIN sui394_demo d USING (offer_id)) <> 15
     OR (SELECT COUNT(*) FROM learning_challenge_results r JOIN sui394_demo d USING (offer_id)) <> 15 THEN
    RAISE EXCEPTION 'A fixture SUI-394 não reconciliou ofertas, conclusões e avaliações sintéticas';
  END IF;
END $$;

COMMENT ON TABLE learning_feedback IS
  'Avaliações de aprendizagem; a fixture versionada SUI-394 insere dados sintéticos somente em bases de demonstração.';

COMMIT;
