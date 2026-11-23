-- SUI-401: exporta o painel de uma janela trimestral sintética da C01.
-- Rode com: psql -X -v period=2026-10-01 -f ... > painel-c01-2026-10.csv
-- A publicação só é válida se a carga sintética tiver cobertura completa para
-- os três meses pedidos. O script não deduz cobertura a partir da ausência de logs.

COPY (
    WITH parametros AS (
        SELECT :'period'::date AS period,
               (:'period'::date - INTERVAL '2 months')::date AS window_start,
               (:'period'::date + INTERVAL '1 month')::date AS window_end
    ),
    colaboradores AS (
        SELECT e.company_id, e.employee_id, e.department_id, e.hire_date, e.active
        FROM employees e
        WHERE e.company_id = 'C01'
    ),
    consumo AS (
        SELECT l.company_id, l.employee_id,
               SUM(l.request_count)::bigint AS request_count_3m,
               SUM(l.input_tokens + l.output_tokens)::numeric AS total_tokens_3m,
               COUNT(DISTINCT l.occurred_at::date)
                   FILTER (WHERE l.request_count > 0)::integer AS active_days_3m
        FROM ai_usage_logs l
        CROSS JOIN parametros p
        WHERE l.company_id = 'C01'
          AND l.occurred_at >= p.window_start
          AND l.occurred_at < p.window_end
        GROUP BY l.company_id, l.employee_id
    ),
    observacoes AS (
        SELECT c.company_id, c.employee_id, c.department_id, p.period,
               p.window_start, p.window_end,
               COALESCE(u.request_count_3m, 0)::bigint AS request_count_3m,
               COALESCE(u.total_tokens_3m, 0)::numeric AS total_tokens_3m,
               COALESCE(u.active_days_3m, 0)::integer AS active_days_3m,
               CASE
                   WHEN NOT c.active THEN 'EMPLOYMENT_STATUS_UNDATED'
                   WHEN c.hire_date > p.window_start THEN 'INSUFFICIENT_HISTORY'
                   WHEN COALESCE(u.request_count_3m, 0) = 0 THEN 'NO_OBSERVED_USAGE'
                   ELSE 'ELIGIBLE'
               END AS profile_status
        FROM colaboradores c
        CROSS JOIN parametros p
        LEFT JOIN consumo u USING (company_id, employee_id)
    )
    SELECT company_id, employee_id, period, department_id, profile_status,
           CASE
               WHEN request_count_3m = 0 THEN 'NO_REQUESTS'
               WHEN request_count_3m = 1 THEN 'ONE_REQUEST'
               WHEN request_count_3m BETWEEN 2 AND 4 THEN 'LOW_VOLUME_2_TO_4_REQUESTS'
               ELSE 'FIVE_OR_MORE_REQUESTS'
           END AS usage_evidence_band,
           CASE WHEN profile_status = 'ELIGIBLE'
                THEN total_tokens_3m / request_count_3m END AS tokens_per_request_3m,
           CASE WHEN profile_status = 'ELIGIBLE'
                THEN active_days_3m END AS active_days_3m
    FROM observacoes
    ORDER BY company_id, employee_id, period
) TO STDOUT WITH (FORMAT csv, HEADER true);
