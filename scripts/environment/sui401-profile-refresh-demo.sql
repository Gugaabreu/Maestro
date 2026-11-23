-- Fixture sintética e determinística da SUI-401.
-- Gera telemetria C01 completa para agosto, setembro e outubro de 2026.
-- Somente insere; nunca apaga nem atualiza logs existentes.

BEGIN;

CREATE TEMP TABLE sui401_usage_fixture ON COMMIT DROP AS
WITH meses AS (
    SELECT DATE '2026-08-01' AS month_start
    UNION ALL SELECT DATE '2026-09-01'
    UNION ALL SELECT DATE '2026-10-01'
), colaboradores AS (
    SELECT e.company_id, e.employee_id, e.department_id, e.cost_center,
           regexp_replace(e.employee_id, '[^0-9]', '', 'g')::integer AS employee_number,
           mod(regexp_replace(e.employee_id, '[^0-9]', '', 'g')::integer, 4) AS pattern
    FROM employees e
    WHERE e.company_id = 'C01' AND e.active = TRUE
), eventos AS (
    SELECT c.*, m.month_start,
           CASE WHEN c.pattern IN (0, 2)
                THEN 17 + mod(c.employee_number, 6)
                ELSE 4 + mod(c.employee_number, 5) END AS active_days,
           CASE WHEN c.pattern IN (0, 1)
                THEN 1600 + mod(c.employee_number, 600)
                ELSE 350 + mod(c.employee_number, 350) END AS tokens_per_request,
           day_index
    FROM colaboradores c
    CROSS JOIN meses m
    CROSS JOIN LATERAL generate_series(
        0,
        CASE WHEN c.pattern IN (0, 2)
             THEN 17 + mod(c.employee_number, 6)
             ELSE 4 + mod(c.employee_number, 5) END - 1
    ) AS day_slots(day_index)
), dados AS (
    SELECT 'S401-C01-' || to_char(month_start, 'YYYYMM') || '-' || employee_id || '-'
               || lpad(day_index::text, 2, '0') AS usage_id,
           month_start + floor(
               (day_index + 0.5) * extract(day FROM (month_start + INTERVAL '1 month - 1 day'))
               / active_days
           )::integer AS occurred_at,
           employee_id, company_id, department_id,
           'T01'::varchar(64) AS ai_tool_id, 'M01'::varchar(64) AS model_id,
           'SUI-401 Demonstração Sintética'::varchar(150) AS application,
           (5 + mod(employee_number + day_index, 6))::integer AS request_count,
           round((5 + mod(employee_number + day_index, 6))
                 * (tokens_per_request + mod(day_index * 17, 61) - 30) * 0.4)::bigint AS input_tokens,
           ((5 + mod(employee_number + day_index, 6))
                 * (tokens_per_request + mod(day_index * 17, 61) - 30)
             - round((5 + mod(employee_number + day_index, 6))
                 * (tokens_per_request + mod(day_index * 17, 61) - 30) * 0.4))::bigint AS output_tokens,
           (350 + mod(employee_number * 13 + day_index * 29, 900))::numeric(12,3) AS latency_ms,
           'success'::varchar(50) AS request_status,
           NULL::varchar(64) AS project_id, cost_center
    FROM eventos
)
SELECT usage_id, occurred_at::timestamp, employee_id, company_id, department_id,
       ai_tool_id, model_id, application, request_count, input_tokens, output_tokens,
       latency_ms, request_status, project_id, cost_center
FROM dados;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM sui401_usage_fixture novo
        JOIN ai_usage_logs existente USING (usage_id)
        WHERE ROW(novo.occurred_at, novo.employee_id, novo.company_id, novo.department_id,
                  novo.ai_tool_id, novo.model_id, novo.application, novo.request_count,
                  novo.input_tokens, novo.output_tokens, novo.latency_ms, novo.request_status,
                  novo.project_id, novo.cost_center)
              IS DISTINCT FROM
              ROW(existente.occurred_at, existente.employee_id, existente.company_id,
                  existente.department_id, existente.ai_tool_id, existente.model_id,
                  existente.application, existente.request_count, existente.input_tokens,
                  existente.output_tokens, existente.latency_ms, existente.request_status,
                  existente.project_id, existente.cost_center)
    ) THEN
        RAISE EXCEPTION 'A fixture SUI-401 encontrou IDs existentes com conteúdo diferente.';
    END IF;
END $$;

INSERT INTO ai_usage_logs (
    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
    application, request_count, input_tokens, output_tokens, latency_ms, request_status,
    project_id, cost_center
)
SELECT usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
       application, request_count, input_tokens, output_tokens, latency_ms, request_status,
       project_id, cost_center
FROM sui401_usage_fixture
ON CONFLICT (usage_id) DO NOTHING;

DO $$
BEGIN
    IF (SELECT COUNT(*) FROM sui401_usage_fixture)
       <> (SELECT COUNT(*) FROM ai_usage_logs WHERE usage_id LIKE 'S401-C01-%') THEN
        RAISE EXCEPTION 'A fixture SUI-401 não reconciliou a quantidade de registros.';
    END IF;
END $$;

COMMIT;
