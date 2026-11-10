\set ON_ERROR_STOP on

-- Massa de desenvolvimento para a página inicial do gestor (empresa C01).
-- Execute somente depois da carga sintética original e das migrations.
-- O intervalo de rated_at abaixo é reservado para esta fixture.
BEGIN;

DO $$
DECLARE
    eligible_usage_count BIGINT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM employees
        WHERE company_id = 'C01' AND employee_id = 'C01-E0007' AND department_id = 'C01-D01'
    ) THEN
        RAISE EXCEPTION 'Pré-requisito ausente: C01-E0007 precisa pertencer ao departamento C01-D01.';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM ai_tools WHERE ai_tool_id = 'T07'
    ) THEN
        RAISE EXCEPTION 'Pré-requisito ausente: ferramenta T07 não encontrada.';
    END IF;

    SELECT COUNT(*) INTO eligible_usage_count
    FROM ai_usage_logs u
    WHERE u.company_id = 'C01'
      AND u.department_id = 'C01-D01'
      AND u.occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
      AND u.occurred_at < TIMESTAMP '2026-02-01 00:00:00'
      AND u.request_count > 0
      AND LOWER(TRIM(u.request_status)) = 'success';

    IF eligible_usage_count <> 2245 THEN
        RAISE EXCEPTION 'Fixture espera 2.245 chamadas elegíveis em janeiro de 2026 para representar 20%% de cobertura; encontradas: %.', eligible_usage_count;
    END IF;

    IF EXISTS (
        SELECT 1 FROM security_events
        WHERE company_id = 'C01'
          AND occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
          AND occurred_at < TIMESTAMP '2026-02-01 00:00:00'
          AND department_id IS NULL
    ) THEN
        RAISE EXCEPTION 'Há evento de segurança sem departamento em janeiro de 2026; não é seguro afirmar cobertura completa.';
    END IF;
END $$;

-- Remove apenas as avaliações marcadas por esta fixture, sem tocar nas demais.
DELETE FROM ai_usage_feedback f
USING ai_usage_logs u
WHERE f.usage_id = u.usage_id
  AND u.company_id = 'C01'
  AND u.department_id = 'C01-D01'
  AND u.occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
  AND u.occurred_at < TIMESTAMP '2026-02-01 00:00:00'
  AND f.rated_at >= TIMESTAMP '2026-02-01 00:00:00'
  AND f.rated_at < TIMESTAMP '2026-02-01 00:07:29';

-- Avalia 449 chamadas bem-sucedidas com média exata 4,0/5.
-- A seleção é determinística e ignora chamadas que já tenham avaliação real.
WITH elegiveis AS (
    SELECT u.usage_id,
           ROW_NUMBER() OVER (ORDER BY u.occurred_at, u.usage_id) AS numero
    FROM ai_usage_logs u
    WHERE u.company_id = 'C01'
      AND u.department_id = 'C01-D01'
      AND u.occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
      AND u.occurred_at < TIMESTAMP '2026-02-01 00:00:00'
      AND u.request_count > 0
      AND LOWER(TRIM(u.request_status)) = 'success'
      AND NOT EXISTS (
          SELECT 1 FROM ai_usage_feedback existing WHERE existing.usage_id = u.usage_id
      )
), selecionadas AS (
    SELECT usage_id, numero
    FROM elegiveis
    WHERE numero <= 449
)
INSERT INTO ai_usage_feedback (usage_id, usefulness_score, rated_at)
SELECT usage_id,
       CASE MOD(numero - 1, 5)
           WHEN 0 THEN 3
           WHEN 1 THEN 4
           WHEN 2 THEN 5
           ELSE 4
       END,
       TIMESTAMP '2026-02-01 00:00:00' + ((numero - 1)::double precision * INTERVAL '1 second')
FROM selecionadas;

-- Evento sintético com departamento registrado no momento do evento.
-- ON CONFLICT não altera um registro existente; a validação abaixo detecta conflito divergente.
INSERT INTO security_events (
    event_id, company_id, employee_id, department_id, occurred_at, ai_tool_id,
    event_type, severity, policy_id, action_taken
) VALUES (
    'DEMO-MET10-C01-D01-202601', 'C01', 'C01-E0007', 'C01-D01',
    TIMESTAMP '2026-01-15 14:30:00', 'T07',
    'Tentativa de Acesso Fora da Politica de Uso', 'Baixa', 'POL-ACCESS-002', 'Bloqueado'
)
ON CONFLICT (event_id) DO NOTHING;

DO $$
DECLARE
    fixture_feedback_count BIGINT;
    fixture_feedback_average NUMERIC;
BEGIN
    SELECT COUNT(*), AVG(f.usefulness_score)
      INTO fixture_feedback_count, fixture_feedback_average
    FROM ai_usage_feedback f
    JOIN ai_usage_logs u ON u.usage_id = f.usage_id
    WHERE u.company_id = 'C01'
      AND u.department_id = 'C01-D01'
      AND u.occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
      AND u.occurred_at < TIMESTAMP '2026-02-01 00:00:00'
      AND f.rated_at >= TIMESTAMP '2026-02-01 00:00:00'
      AND f.rated_at < TIMESTAMP '2026-02-01 00:07:29';

    IF fixture_feedback_count <> 449 OR fixture_feedback_average <> 4 THEN
        RAISE EXCEPTION 'Fixture de utilidade incompleta: % avaliações, média %; esperado 449 e 4.',
            fixture_feedback_count, fixture_feedback_average;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM security_events
        WHERE event_id = 'DEMO-MET10-C01-D01-202601'
          AND company_id = 'C01' AND employee_id = 'C01-E0007'
          AND department_id = 'C01-D01'
          AND occurred_at = TIMESTAMP '2026-01-15 14:30:00'
          AND ai_tool_id = 'T07'
          AND event_type = 'Tentativa de Acesso Fora da Politica de Uso'
          AND severity = 'Baixa' AND policy_id = 'POL-ACCESS-002'
          AND action_taken = 'Bloqueado'
    ) THEN
        RAISE EXCEPTION 'O evento da fixture não foi inserido ou o identificador já existe com outros dados.';
    END IF;
END $$;

COMMIT;

SELECT 'Fixture do dashboard do gestor aplicada' AS resultado,
       COUNT(*) AS avaliacoes_mockadas,
       ROUND(AVG(f.usefulness_score), 2) AS media_utilidade
FROM ai_usage_feedback f
JOIN ai_usage_logs u ON u.usage_id = f.usage_id
WHERE u.company_id = 'C01'
  AND u.department_id = 'C01-D01'
  AND u.occurred_at >= TIMESTAMP '2026-01-01 00:00:00'
  AND u.occurred_at < TIMESTAMP '2026-02-01 00:00:00'
  AND f.rated_at >= TIMESTAMP '2026-02-01 00:00:00'
  AND f.rated_at < TIMESTAMP '2026-02-01 00:07:29';
