"""Registra hash e cobertura confirmada de um painel trimestral sintético C01."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import pandas as pd


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--panel-csv", type=Path, required=True)
    parser.add_argument("--period", required=True, help="Mês final no formato YYYY-MM-01.")
    parser.add_argument("--source-description", required=True,
                        help="Identificação da carga sintética que cobre os três meses.")
    parser.add_argument("--confirm-complete-synthetic-window", action="store_true",
                        help="Confirma explicitamente cobertura completa da janela na base sintética.")
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if not args.confirm_complete_synthetic_window:
        parser.error("Confirme a cobertura completa com --confirm-complete-synthetic-window.")
    period = pd.Timestamp(args.period)
    if period.day != 1 or period.strftime("%Y-%m-%d") != args.period:
        parser.error("--period deve ser o primeiro dia do mês, como 2026-10-01.")
    if not args.source_description.strip():
        parser.error("--source-description não pode ficar vazia.")

    content = args.panel_csv.read_bytes()
    panel = pd.read_csv(args.panel_csv, dtype={"company_id": "string", "period": "string"})
    required = {"company_id", "period", "employee_id", "department_id", "profile_status",
                "usage_evidence_band", "tokens_per_request_3m", "active_days_3m"}
    if not required.issubset(panel.columns) or panel.empty:
        parser.error("O CSV está vazio ou não contém as colunas do contrato SUI-401.")
    if set(panel.company_id) != {"C01"} or set(panel.period) != {args.period}:
        parser.error("O painel precisa conter somente C01 e o período informado.")
    if panel.duplicated(["company_id", "employee_id", "period"]).any():
        parser.error("O painel contém chave colaborador/período duplicada.")
    window_start = (period - pd.DateOffset(months=2)).date().isoformat()
    window_end = (period + pd.offsets.MonthEnd(0)).date().isoformat()
    manifesto = {
        "source_type": "SYNTHETIC",
        "company_id": "C01",
        "period": args.period,
        "window_start": window_start,
        "window_end": window_end,
        "complete_window": True,
        "source_description": args.source_description.strip(),
        "panel_sha256": hashlib.sha256(content).hexdigest(),
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("x", encoding="utf-8", newline="\n") as stream:
        json.dump(manifesto, stream, ensure_ascii=False, indent=2)
        stream.write("\n")
    print(f"Procedência registrada para {len(panel)} linhas: {args.output}")


if __name__ == "__main__":
    main()
