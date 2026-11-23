#!/usr/bin/env python3
"""Generate the reproducible, synthetic C01 recurrence fixture for SUI-399."""

from __future__ import annotations

import argparse
import random
from dataclasses import dataclass
from datetime import datetime, timedelta
from pathlib import Path


SEED = 399
PERIOD_START = datetime(2026, 11, 1)
PERIOD_END_DAY = 23
PERIOD_END = datetime(2026, 12, 1)


@dataclass(frozen=True)
class Scenario:
    key: str
    label: str
    department_id: str
    tool_id: str
    model_id: str
    application: str
    calls: int
    input_tokens: tuple[int, int]
    output_tokens: tuple[int, int]


SCENARIOS = (
    Scenario("MEETING", "Resumo de reuniões e decisões", "C01-D03", "T08", "M11",
             "Microsoft 365 Copilot", 8, (650, 1550), (180, 520)),
    Scenario("PR-REVIEW", "Revisão de pull requests", "C01-D01", "T05", "M08",
             "GitHub Copilot", 10, (700, 1750), (240, 720)),
    Scenario("MONTHLY-REPORT", "Relatório mensal de indicadores", "C01-D05", "T13", "M20",
             "OpenAI API", 14, (850, 2100), (250, 680)),
    Scenario("QA-CASES", "Rascunho de casos de teste", "C01-D04", "T07", "M10",
             "Tabnine", 15, (550, 1450), (180, 560)),
    Scenario("SUPPORT-TRIAGE", "Classificação inicial de solicitações", "C01-D08", "T02", "M04",
             "Claude for Work", 19, (800, 2050), (220, 690)),
)


def quote(value: str) -> str:
    return "'" + value.replace("'", "''") + "'"


def build_sql() -> str:
    rng = random.Random(SEED)
    project_rows: list[str] = []
    usage_rows: list[str] = []
    expected_rows: list[str] = []

    for scenario_index, scenario in enumerate(SCENARIOS, start=1):
        project_id = f"C01-P-SUI399-{scenario_index:02d}"
        project_name = f"DEMO-SUI399: {scenario.label}"
        project_rows.append(
            "        ("
            + ", ".join(map(quote, (project_id, "C01", project_name, "DEMONSTRACAO_SINTETICA")))
            + f", DATE '{PERIOD_START:%Y-%m-%d}', 'Ativo')"
        )
        expected_rows.append(
            "        ("
            + ", ".join(map(quote, (project_id, scenario.application)))
            + f", {scenario.calls})"
        )

        for ordinal in range(1, scenario.calls + 1):
            day = rng.randint(1, PERIOD_END_DAY)
            hour = rng.randint(8, 18)
            minute = rng.randint(0, 59)
            second = rng.randint(0, 59)
            occurred_at = datetime(PERIOD_START.year, PERIOD_START.month, day, hour, minute, second)
            input_tokens = rng.randint(*scenario.input_tokens)
            output_tokens = rng.randint(*scenario.output_tokens)
            latency = rng.randint(450, 6200)
            usage_id = f"DEMO-SUI399-{scenario.key}-{ordinal:03d}"
            usage_rows.append(
                "        ("
                + ", ".join(
                    [
                        quote(usage_id),
                        f"TIMESTAMP '{occurred_at:%Y-%m-%d %H:%M:%S}'",
                        quote("C01"),
                        quote(scenario.department_id),
                        quote(scenario.tool_id),
                        quote(scenario.model_id),
                        quote(scenario.application),
                        "1",
                        str(input_tokens),
                        str(output_tokens),
                        str(latency),
                        quote("success"),
                        quote(project_id),
                        str(ordinal),
                    ]
                )
                + ")"
            )

    project_rows_sql = ",\n".join(project_rows)
    usage_rows_sql = ",\n".join(usage_rows)
    expected_rows_sql = ",\n".join(expected_rows)
    approval_rows_sql = ",\n".join(
        "        (" + ", ".join(map(quote, (s.department_id, s.tool_id, s.model_id))) + ")"
        for s in SCENARIOS
    )

    return f"""\\set ON_ERROR_STOP on
\\encoding UTF8

-- Gerado por generate_sui399_recurrence_demo.py; seed fixa: {SEED}.
-- Somente dados sintéticos da empresa de demonstração C01.
BEGIN;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM demo_tenants WHERE company_id = 'C01') THEN
        RAISE EXCEPTION 'C01 não está marcada como empresa de demonstração sintética.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '50' AND success) OR
       to_regclass('public.recurrence_threshold_settings') IS NULL THEN
        RAISE EXCEPTION 'A SUI-397 precisa estar aplicada antes da fixture SUI-399.';
    END IF;
    IF EXISTS (SELECT 1 FROM ai_usage_logs WHERE usage_id LIKE 'DEMO-SUI399-%' AND company_id <> 'C01') THEN
        RAISE EXCEPTION 'O namespace DEMO-SUI399 já foi usado por outra empresa.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM (VALUES
{project_rows_sql}
        ) AS esperado(project_id, company_id, project_name, project_type, start_date, status)
        JOIN projects p ON p.project_id = esperado.project_id
        WHERE p.company_id <> 'C01'
           OR p.project_name <> esperado.project_name
           OR p.project_type <> esperado.project_type
    ) THEN
        RAISE EXCEPTION 'Um identificador de projeto SUI-399 já pertence a outro dado.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM (VALUES
{approval_rows_sql}
        ) AS esperado(department_id, ai_tool_id, model_id)
        WHERE NOT EXISTS (SELECT 1 FROM departments d WHERE d.company_id = 'C01'
                          AND d.department_id = esperado.department_id)
           OR NOT EXISTS (SELECT 1 FROM employees e WHERE e.company_id = 'C01'
                          AND e.department_id = esperado.department_id AND e.active)
           OR NOT EXISTS (
                SELECT 1 FROM approved_ai_tools a
                JOIN approved_ai_tool_departments ad
                  ON ad.approved_ai_tool_id = a.approved_ai_tool_id AND ad.company_id = a.company_id
                JOIN ai_models m ON m.ai_tool_id = a.ai_tool_id AND m.model_id = esperado.model_id
                WHERE a.company_id = 'C01' AND a.ai_tool_id = esperado.ai_tool_id
                  AND ad.department_id = esperado.department_id
                  AND lower(trim(a.approval_status)) = 'aprovado'
                  AND a.approval_date < DATE '{PERIOD_END:%Y-%m-%d}'
           )
    ) THEN
        RAISE EXCEPTION 'Departamento, colaborador, ferramenta, modelo ou aprovação SUI-399 indisponível.';
    END IF;
END
$$;

INSERT INTO projects (project_id, company_id, project_name, project_type, start_date, status)
VALUES
{project_rows_sql}
ON CONFLICT (project_id) DO UPDATE
SET company_id = EXCLUDED.company_id,
    project_name = EXCLUDED.project_name,
    project_type = EXCLUDED.project_type,
    start_date = EXCLUDED.start_date,
    status = EXCLUDED.status;

DELETE FROM ai_usage_logs
WHERE company_id = 'C01' AND usage_id LIKE 'DEMO-SUI399-%';

WITH calls (usage_id, occurred_at, company_id, department_id, ai_tool_id, model_id,
            application, request_count, input_tokens, output_tokens, latency_ms,
            request_status, project_id, ordinal) AS (
    VALUES
{usage_rows_sql}
), employees AS (
    SELECT employee_id, company_id, department_id, cost_center,
           ROW_NUMBER() OVER (PARTITION BY company_id, department_id ORDER BY employee_id) - 1 AS slot,
           COUNT(*) OVER (PARTITION BY company_id, department_id) AS department_size
    FROM employees
    WHERE company_id = 'C01' AND active
)
INSERT INTO ai_usage_logs (
    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
    application, request_count, input_tokens, output_tokens, latency_ms, request_status,
    project_id, cost_center
)
SELECT c.usage_id, c.occurred_at, e.employee_id, c.company_id, c.department_id,
       c.ai_tool_id, c.model_id, c.application, c.request_count, c.input_tokens,
       c.output_tokens, c.latency_ms, c.request_status, c.project_id, e.cost_center
FROM calls c
JOIN employees e ON e.company_id = c.company_id AND e.department_id = c.department_id
 AND e.slot = (c.ordinal - 1) % e.department_size;

DO $$
DECLARE
    fixture_calls BIGINT;
    permitted_calls BIGINT;
    grouped_scenarios BIGINT;
BEGIN
    SELECT COUNT(*), COALESCE(SUM(request_count), 0)
      INTO grouped_scenarios, fixture_calls
      FROM ai_usage_logs WHERE company_id = 'C01' AND usage_id LIKE 'DEMO-SUI399-%';

    SELECT COALESCE(SUM(u.request_count), 0) INTO permitted_calls
    FROM ai_usage_logs u
    JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
    WHERE u.company_id = 'C01' AND u.usage_id LIKE 'DEMO-SUI399-%'
      AND lower(trim(u.request_status)) = 'success' AND u.request_count > 0
      AND a.approval_status = 'Aprovado' AND a.approval_date <= CAST(u.occurred_at AS DATE)
      AND EXISTS (SELECT 1 FROM approved_ai_tool_departments ad
                  WHERE ad.approved_ai_tool_id = a.approved_ai_tool_id
                    AND ad.company_id = u.company_id AND ad.department_id = u.department_id);

    IF grouped_scenarios <> {sum(s.calls for s in SCENARIOS)}
       OR fixture_calls <> {sum(s.calls for s in SCENARIOS)}
       OR permitted_calls <> fixture_calls
       OR (SELECT COUNT(DISTINCT project_id) FROM ai_usage_logs
           WHERE company_id = 'C01' AND usage_id LIKE 'DEMO-SUI399-%') <> {len(SCENARIOS)} THEN
        RAISE EXCEPTION 'Reconciliação SUI-399 falhou; a transação será revertida.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM (VALUES
{expected_rows_sql}
        ) AS esperado(project_id, application, calls)
        LEFT JOIN (
            SELECT project_id, application, SUM(request_count) AS calls
            FROM ai_usage_logs
            WHERE company_id = 'C01' AND usage_id LIKE 'DEMO-SUI399-%'
            GROUP BY project_id, application
        ) real ON real.project_id = esperado.project_id AND real.application = esperado.application
        WHERE COALESCE(real.calls, 0) <> esperado.calls
    ) THEN
        RAISE EXCEPTION 'Os volumes por cenário SUI-399 não correspondem à matriz esperada.';
    END IF;
END
$$;

COMMIT;
"""


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, help="Arquivo SQL de saída; omita para stdout.")
    args = parser.parse_args()
    content = build_sql()
    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(content, encoding="utf-8", newline="\n")
    else:
        print(content, end="")


if __name__ == "__main__":
    main()
