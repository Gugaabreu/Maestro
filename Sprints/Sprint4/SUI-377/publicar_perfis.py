"""Gera uma publicação PostgreSQL transacional para o tenant sintético C01."""
from __future__ import annotations

import argparse
import csv
import hashlib
from datetime import date
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
from typing import TextIO

SPRINT = Path(__file__).resolve().parents[1]
PIPELINE = SPRINT / "SUI-376"
sys.path.insert(0, str(PIPELINE))
from profile_pipeline import KEY, SourceBundle, score_bundle

TENANT = "C01"
VERSION = "sui376-kmeans-1.0.0"
MODEL_SHA256 = "75a847fca81247866823f473f56255f5ebf0b1123bbf968e266f439eb8c26eb6"
SOURCE = SPRINT / "SUI-374" / "SUI374_PIPELINE_DADOS_FINAL.zip"
TABLE = "collaborator_period_features.csv"
FEATURES = ("tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m")
COLUMNS = ("company_id", "employee_id", "department_id", "period", "model_version",
           "profile_status", "usage_evidence_band", "profile_id", *FEATURES)


def inferir() -> list[dict[str, str]]:
    model = PIPELINE / "output" / "model.joblib"
    if hashlib.sha256(model.read_bytes()).hexdigest() != MODEL_SHA256:
        raise ValueError("Artefato diferente do modelo homologado da SUI-376.")
    with SourceBundle(SOURCE) as source:
        panel = source.table(TABLE)
        c01 = panel.loc[panel.company_id.eq(TENANT)]
        departamentos = {
            (row.company_id, row.employee_id, row.period): row.department_id
            for row in c01.itertuples(index=False)
        }
    with TemporaryDirectory() as tmp:
        scores = Path(tmp) / "scores.csv"
        score_bundle(PIPELINE / "output", SOURCE, TABLE, scores)
        with scores.open(encoding="utf-8", newline="") as stream:
            rows = [row for row in csv.DictReader(stream) if row["company_id"] == TENANT]
    if not rows or len(rows) != len(departamentos) or any(row["model_version"] != VERSION for row in rows):
        raise ValueError("A inferência de C01 não corresponde ao painel e à versão publicados.")
    for row in rows:
        row["department_id"] = departamentos[tuple(row[field] for field in KEY)]
        if row["profile_status"] != "ELIGIBLE":
            for feature in FEATURES:
                row[feature] = ""
    return rows


def escrever_publicacao(stream: TextIO, rows: list[dict[str, str]]) -> None:
    stream.write(r"""\set ON_ERROR_STOP on
BEGIN;
CREATE TEMP TABLE ai_profiles_lote (LIKE ai_usage_profile_snapshots) ON COMMIT DROP;
""")
    stream.write(f"COPY ai_profiles_lote ({', '.join(COLUMNS)}) FROM STDIN WITH (FORMAT csv);\n")
    csv.DictWriter(stream, COLUMNS, extrasaction="ignore", lineterminator="\n").writerows(rows)
    stream.write(r"""\.
LOCK TABLE ai_usage_profile_snapshots IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ai_profiles_lote novo
        JOIN ai_usage_profile_snapshots existente USING (company_id, employee_id, period, model_version)
        WHERE ROW(novo.*) IS DISTINCT FROM ROW(existente.*)
    ) THEN
        RAISE EXCEPTION 'Uma versão publicada não pode substituir atribuições anteriores.';
    END IF;
END $$;
INSERT INTO ai_usage_profile_snapshots SELECT * FROM ai_profiles_lote
    ON CONFLICT (company_id, employee_id, period, model_version) DO NOTHING;
COMMIT;
""")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path, help="Novo arquivo SQL UTF-8.")
    parser.add_argument("--through-period", metavar="YYYY-MM-01",
                        help="Inclui somente os meses auditados até este mês final.")
    args = parser.parse_args()
    rows = inferir()
    if args.through_period:
        if args.through_period not in {row["period"] for row in rows}:
            parser.error("--through-period deve ser um mês final presente no painel auditado, no formato YYYY-MM-01.")
        limite = date.fromisoformat(args.through_period)
        rows = [row for row in rows if date.fromisoformat(row["period"]) <= limite]
    with args.output.open("x", encoding="utf-8", newline="") as stream:
        escrever_publicacao(stream, rows)
    print(f"{len(rows)} atribuições e estados de {TENANT} escritos em {args.output}.")


if __name__ == "__main__":
    main()
