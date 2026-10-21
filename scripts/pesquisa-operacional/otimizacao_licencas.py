"""Otimização de realocação de licenças de IA do MAESTRO.

Executa um problema binário de programação inteira por empresa. A decisão é
atribuir um assento de ferramenta de assinatura a um colaborador elegível,
maximizando a demanda histórica bem-sucedida no último mês completo da base.

O script é uma simulação gerencial reproduzível; não altera dados nem aplica
recomendações automaticamente no produto.
"""

from __future__ import annotations

import argparse
import json
import math
from dataclasses import dataclass
from pathlib import Path

import numpy as np
import pandas as pd
from scipy.optimize import Bounds, LinearConstraint, milp
from scipy.sparse import lil_matrix


ROOT = Path(__file__).resolve().parents[2]
DEFAULT_DATA = ROOT / "backend" / "R_Exportado"
DEFAULT_OUTPUT = (
    ROOT
    / "Sprints"
    / "Deliverables"
    / "Grupo 2 - Deliverable 2 (PI-IV)"
    / "07_Pesquisa_Operacional_e_Calculo_Aplicado"
    / "resultados"
)


@dataclass(frozen=True)
class Scenario:
    name: str
    multiplier: float
    description: str


SCENARIOS = (
    Scenario("otimizacao_base", 1.0, "Mantém a quantidade observada de assentos ativos e válidos."),
    Scenario("reducao_20_assentos", 0.8, "Reduz em 20% a capacidade de cada ferramenta, arredondando para baixo."),
    Scenario("expansao_20_assentos", 1.2, "Amplia em 20% a capacidade de cada ferramenta, arredondando para cima."),
)


def normalize(value: object) -> str:
    return " ".join(str(value).strip().upper().split())


def last_complete_month(max_timestamp: pd.Timestamp) -> tuple[pd.Timestamp, pd.Timestamp]:
    month_start = max_timestamp.normalize().replace(day=1)
    end = month_start - pd.Timedelta(days=1)
    start = end.replace(day=1)
    return start, end


def approved_for_department(approval: pd.Series, department_name: str) -> bool:
    if approval["approval_status"] != "APROVADO":
        return False
    allowed = approval["allowed_departments"]
    if pd.isna(allowed):
        return False
    allowed_normalized = normalize(allowed)
    return allowed_normalized == "TODOS OS DEPARTAMENTOS" or normalize(department_name) in {
        normalize(item) for item in str(allowed).replace(",", ";").split(";") if item.strip()
    }


def seats_for(capacity: int, multiplier: float) -> int:
    if multiplier < 1:
        return math.floor(capacity * multiplier)
    return math.ceil(capacity * multiplier)


def load_data(data_dir: Path) -> dict[str, pd.DataFrame]:
    employees = pd.read_csv(data_dir / "employees.csv")
    departments = pd.read_csv(data_dir / "departments.csv")
    tools = pd.read_csv(data_dir / "ai_tools.csv")
    licenses = pd.read_csv(data_dir / "ai_licenses.csv", parse_dates=["expiration_date"])
    approvals = pd.read_csv(data_dir / "approved_ai_tools.csv", parse_dates=["approval_date"])
    usage = pd.read_csv(
        data_dir / "ai_usage_logs.csv",
        usecols=["timestamp", "employee_id", "company_id", "ai_tool_id", "request_count", "request_status"],
        parse_dates=["timestamp"],
    )
    return {
        "employees": employees,
        "departments": departments,
        "tools": tools,
        "licenses": licenses,
        "approvals": approvals,
        "usage": usage,
    }


def active_capacity(licenses: pd.DataFrame, cutoff: pd.Timestamp) -> pd.DataFrame:
    active = licenses.loc[
        (licenses["license_status"] == "Ativa")
        & (licenses["expiration_date"].isna() | (licenses["expiration_date"] >= cutoff))
    ].copy()
    return active.groupby(["company_id", "ai_tool_id"], as_index=False).size().rename(columns={"size": "assentos_base"})


def build_candidates(data: dict[str, pd.DataFrame], cutoff: pd.Timestamp) -> tuple[pd.DataFrame, pd.Timestamp, pd.Timestamp]:
    usage = data["usage"]
    start, end = last_complete_month(usage["timestamp"].max())
    subscriptions = data["tools"].loc[
        data["tools"]["licensing_type"].str.contains("USUARIO", case=False, na=False), ["ai_tool_id", "tool_name"]
    ]
    demand = usage.loc[
        (usage["timestamp"] >= start)
        & (usage["timestamp"] < end + pd.Timedelta(days=1))
        & (usage["request_status"] == "success")
    ].groupby(["company_id", "employee_id", "ai_tool_id"], as_index=False)["request_count"].sum()

    employees = data["employees"].loc[data["employees"]["active"] == True].merge(
        data["departments"][["department_id", "department_name"]], on="department_id", how="left", validate="many_to_one"
    )
    candidates = demand.merge(subscriptions, on="ai_tool_id", how="inner").merge(
        employees[["company_id", "employee_id", "department_name"]],
        on=["company_id", "employee_id"],
        how="inner",
        validate="many_to_one",
    )
    approvals = data["approvals"].copy()
    approvals["approval_status"] = approvals["approval_status"].map(normalize)
    approvals = approvals.loc[approvals["approval_date"] <= cutoff]
    candidates = candidates.merge(
        approvals[["company_id", "ai_tool_id", "approval_status", "allowed_departments"]],
        on=["company_id", "ai_tool_id"],
        how="left",
        validate="many_to_one",
    )
    candidates = candidates.loc[
        candidates.apply(
            lambda row: pd.notna(row["approval_status"]) and approved_for_department(row, row["department_name"]), axis=1
        )
    ].copy()
    return candidates, start, end


def optimize_company(candidates: pd.DataFrame, capacities: pd.DataFrame, scenario: Scenario) -> tuple[pd.DataFrame, dict[str, float]]:
    if candidates.empty:
        return candidates.assign(atribuido=pd.Series(dtype=bool)), {"assentos_disponiveis": 0, "assentos_atribuidos": 0, "beneficio": 0.0}

    company = candidates["company_id"].iat[0]
    cap = capacities.loc[capacities["company_id"] == company, ["ai_tool_id", "assentos_base"]].copy()
    cap["capacidade"] = cap["assentos_base"].map(lambda value: seats_for(int(value), scenario.multiplier))
    cap_by_tool = cap.set_index("ai_tool_id")["capacidade"].to_dict()
    candidates = candidates.loc[candidates["ai_tool_id"].isin(cap_by_tool)].reset_index(drop=True)
    if candidates.empty:
        return candidates.assign(atribuido=pd.Series(dtype=bool)), {"assentos_disponiveis": int(cap["capacidade"].sum()), "assentos_atribuidos": 0, "beneficio": 0.0}

    employee_groups = list(candidates.groupby("employee_id").indices.values())
    tool_groups = list(candidates.groupby("ai_tool_id").indices.items())
    rows = len(employee_groups) + len(tool_groups)
    matrix = lil_matrix((rows, len(candidates)), dtype=float)
    upper = []
    row = 0
    for indices in employee_groups:
        matrix[row, list(indices)] = 1
        upper.append(1)
        row += 1
    for tool, indices in tool_groups:
        matrix[row, list(indices)] = 1
        upper.append(cap_by_tool[tool])
        row += 1

    result = milp(
        c=-candidates["request_count"].to_numpy(dtype=float),
        integrality=np.ones(len(candidates)),
        bounds=Bounds(0, 1),
        constraints=LinearConstraint(matrix.tocsr(), lb=np.zeros(rows), ub=np.array(upper, dtype=float)),
        options={"time_limit": 120},
    )
    if not result.success or result.x is None:
        raise RuntimeError(f"Solver não encontrou solução para {company}/{scenario.name}: {result.message}")
    candidates["atribuido"] = result.x >= 0.5
    chosen = candidates.loc[candidates["atribuido"]]
    return candidates, {
        "assentos_disponiveis": int(cap["capacidade"].sum()),
        "assentos_atribuidos": int(len(chosen)),
        "beneficio": float(chosen["request_count"].sum()),
    }


def current_assignment_value(data: dict[str, pd.DataFrame], candidates: pd.DataFrame, cutoff: pd.Timestamp) -> tuple[int, int, float]:
    valid = data["licenses"].loc[
        (data["licenses"]["license_status"] == "Ativa")
        & (data["licenses"]["expiration_date"].isna() | (data["licenses"]["expiration_date"] >= cutoff))
    ][["company_id", "employee_id", "ai_tool_id"]].drop_duplicates()
    selected = candidates.merge(valid, on=["company_id", "employee_id", "ai_tool_id"], how="inner")
    return len(valid), len(selected), float(selected["request_count"].sum())


def assert_solution_respects_constraints(
    chosen: pd.DataFrame, capacities: pd.DataFrame, company_id: str, scenario: Scenario
) -> None:
    """Falha explicitamente caso uma saída viole capacidade ou exclusividade."""
    if chosen.duplicated(["employee_id"]).any():
        raise AssertionError(f"Colaborador com mais de uma licença em {company_id}/{scenario.name}.")
    allowed = capacities.loc[capacities["company_id"] == company_id, ["ai_tool_id", "assentos_base"]].copy()
    allowed["capacidade"] = allowed["assentos_base"].map(lambda value: seats_for(int(value), scenario.multiplier))
    used = chosen.groupby("ai_tool_id").size().rename("usados")
    check = allowed.set_index("ai_tool_id").join(used, how="left").fillna({"usados": 0})
    if (check["usados"] > check["capacidade"]).any():
        raise AssertionError(f"Capacidade excedida em {company_id}/{scenario.name}.")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--data-dir", type=Path, default=DEFAULT_DATA)
    parser.add_argument("--output-dir", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()
    args.output_dir.mkdir(parents=True, exist_ok=True)

    data = load_data(args.data_dir)
    cutoff = data["usage"]["timestamp"].max().normalize()
    capacities = active_capacity(data["licenses"], cutoff)
    candidates, start, end = build_candidates(data, cutoff)
    current_seats, current_eligible_seats, current_benefit = current_assignment_value(data, candidates, cutoff)

    summary = [{
        "cenario": "alocacao_atual_observada",
        "descricao": "Situação ativa observada; não é solução do solver.",
        "assentos_disponiveis": current_seats,
        "assentos_atribuidos_eligiveis": current_eligible_seats,
        "beneficio_potencial_requisicoes_sucesso": current_benefit,
    }]
    allocations = []
    for scenario in SCENARIOS:
        for company_id, company_candidates in candidates.groupby("company_id"):
            optimized, metrics = optimize_company(company_candidates, capacities, scenario)
            chosen = optimized.loc[optimized["atribuido"]].copy()
            assert_solution_respects_constraints(chosen, capacities, company_id, scenario)
            chosen["cenario"] = scenario.name
            allocations.append(chosen)
            summary.append({
                "cenario": scenario.name,
                "empresa": company_id,
                "descricao": scenario.description,
                "assentos_disponiveis": metrics["assentos_disponiveis"],
                "assentos_atribuidos_eligiveis": metrics["assentos_atribuidos"],
                "beneficio_potencial_requisicoes_sucesso": metrics["beneficio"],
            })

    details = pd.concat(allocations, ignore_index=True) if allocations else pd.DataFrame()
    summary_frame = pd.DataFrame(summary)
    totals = summary_frame.groupby(["cenario", "descricao"], dropna=False, as_index=False).agg(
        assentos_disponiveis=("assentos_disponiveis", "sum"),
        assentos_atribuidos_eligiveis=("assentos_atribuidos_eligiveis", "sum"),
        beneficio_potencial_requisicoes_sucesso=("beneficio_potencial_requisicoes_sucesso", "sum"),
    )
    totals.to_csv(args.output_dir / "resumo_cenarios.csv", index=False)
    details.to_csv(args.output_dir / "alocacoes_recomendadas.csv", index=False)
    candidates.groupby(["company_id", "ai_tool_id", "tool_name"], as_index=False).agg(
        candidatos_eligiveis=("employee_id", "nunique"),
        demanda_historica_sucesso=("request_count", "sum"),
    ).to_csv(args.output_dir / "diagnostico_eligibilidade.csv", index=False)
    (args.output_dir / "metadados_execucao.json").write_text(json.dumps({
        "fonte": str(args.data_dir),
        "cutoff": cutoff.isoformat(),
        "periodo_demanda_inicio": start.date().isoformat(),
        "periodo_demanda_fim": end.date().isoformat(),
        "criterio_beneficio": "Soma de request_count com request_status=success no último mês completo.",
        "regra_licenciamento": "Somente ferramentas derivadas de licensing_type=POR USUARIO (ASSINATURA).",
        "restricoes": [
            "Uma licença simulada por colaborador.",
            "Capacidade por empresa e ferramenta limitada aos assentos ativos e válidos, com variação por cenário.",
            "Somente colaborador ativo, ferramenta aprovada e departamento autorizado.",
        ],
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print(totals.to_string(index=False))


if __name__ == "__main__":
    main()
