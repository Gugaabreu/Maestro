"""Gera uma publicação PostgreSQL transacional dos perfis por eixos para o tenant C01.

Espelha o publicar_perfis.py do k-means: mesma transação, mesma recusa a
substituir atribuições já publicadas, mesma verificação de artefato. A versão
publicada aqui convive com a anterior, porque a chave inclui model_version.
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import math
from datetime import date
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
from typing import TextIO

SPRINT = Path(__file__).resolve().parents[1]
PIPELINE = SPRINT / "SUI-376"
sys.path.insert(0, str(PIPELINE))
from profile_pipeline import (  # noqa: E402
    AXES_FEATURES, AXES_MODEL_VERSION, AXES_PROFILES, KEY, SourceBundle, score_axes_bundle,
)

TENANT = "C01"
VERSION = AXES_MODEL_VERSION
SOURCE = SPRINT / "SUI-374" / "SUI374_PIPELINE_DADOS_FINAL.zip"
TABLE = "collaborator_period_features.csv"
# A tabela guarda as features das duas gerações; a do k-means fica vazia aqui.
COLUMNS = ("company_id", "employee_id", "department_id", "period", "model_version",
           "profile_status", "usage_evidence_band", "profile_id",
           "tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m", "active_days_3m")
VAZIAS = ("distinct_tools_3m", "success_rate_3m")
CORTES = PIPELINE / "output" / "axes_cuts.csv"
COLUNAS_CORTE = ("company_id", "period", "model_version", "feature", "boundary", "cut_source", "eligible_count")


def conferir_artefato() -> None:
    manifesto = json.loads((PIPELINE / "output" / "axes_artifact_manifest.json")
                           .read_text(encoding="utf-8"))
    modelo = PIPELINE / "output" / "model_axes.joblib"
    if hashlib.sha256(modelo.read_bytes()).hexdigest() != manifesto["model_sha256"]:
        raise ValueError("Artefato diferente do modelo homologado por eixos.")
    if manifesto["model_version"] != VERSION:
        raise ValueError("A versão do manifesto não corresponde à do pipeline.")
    if sorted(manifesto["profiles"]) != sorted(AXES_PROFILES):
        raise ValueError("As siglas do manifesto não correspondem ao contrato.")


def inferir() -> list[dict[str, str]]:
    conferir_artefato()
    with SourceBundle(SOURCE) as source:
        painel = source.table(TABLE)
        c01 = painel.loc[painel.company_id.eq(TENANT)]
        departamentos = {
            (linha.company_id, linha.employee_id, linha.period): linha.department_id
            for linha in c01.itertuples(index=False)
        }
    with TemporaryDirectory() as tmp:
        destino = Path(tmp) / "scores.csv"
        score_axes_bundle(PIPELINE / "output", SOURCE, TABLE, destino)
        with destino.open(encoding="utf-8", newline="") as fluxo:
            linhas = [linha for linha in csv.DictReader(fluxo) if linha["company_id"] == TENANT]
    if not linhas or len(linhas) != len(departamentos) \
            or any(linha["model_version"] != VERSION for linha in linhas):
        raise ValueError("A inferência de C01 não corresponde ao painel e à versão publicados.")
    for linha in linhas:
        linha["department_id"] = departamentos[tuple(linha[campo] for campo in KEY)]
        for coluna in VAZIAS:
            linha[coluna] = ""
        if linha["profile_status"] != "ELIGIBLE":
            for feature in AXES_FEATURES:
                linha[feature] = ""
        elif linha["profile_id"] not in AXES_PROFILES:
            raise ValueError(f"Sigla fora do contrato na publicação: {linha['profile_id']}.")
    return linhas


def inferir_atualizacao(pasta: Path) -> tuple[list[dict[str, str]], list[dict[str, str]]]:
    """Lê somente a saída íntegra do score-axes-refresh para uma janela nova."""
    manifesto = json.loads((pasta / "refresh_manifest.json").read_text(encoding="utf-8"))
    atribuicoes_bytes = (pasta / "axes_assignments.csv").read_bytes()
    cortes_bytes = (pasta / "axes_cuts.csv").read_bytes()
    conferir_artefato()
    artefato = json.loads((PIPELINE / "output" / "axes_artifact_manifest.json")
                          .read_text(encoding="utf-8"))
    if (manifesto.get("source_type") != "SYNTHETIC"
            or manifesto.get("company_id") != TENANT
            or manifesto.get("complete_window") is not True
            or manifesto.get("model_version") != VERSION
            or manifesto.get("model_sha256") != artefato.get("model_sha256")
            or hashlib.sha256(atribuicoes_bytes).hexdigest() != manifesto.get("assignments_sha256")
            or hashlib.sha256(cortes_bytes).hexdigest() != manifesto.get("cuts_sha256")):
        raise ValueError("Manifesto, artefato ou arquivos da atualização não conferem.")

    atribuicoes = list(csv.DictReader(io.StringIO(atribuicoes_bytes.decode("utf-8"))))
    if len(atribuicoes) != manifesto.get("rows") or not atribuicoes:
        raise ValueError("Quantidade de linhas da atualização não confere.")
    periodos = {linha["period"] for linha in atribuicoes}
    if periodos != {manifesto.get("period")} or any(linha["company_id"] != TENANT for linha in atribuicoes):
        raise ValueError("A atualização precisa conter um único período e somente C01.")
    chaves = [tuple(linha[campo] for campo in KEY) for linha in atribuicoes]
    if len(set(chaves)) != len(atribuicoes):
        raise ValueError("O painel contém chaves de colaborador/período duplicadas.")

    linhas: list[dict[str, str]] = []
    elegiveis = 0
    for origem in atribuicoes:
        linha = dict(origem)
        if linha.get("model_version") != VERSION or not linha.get("department_id"):
            raise ValueError("Versão ou departamento ausente em uma atribuição.")
        linha["department_id"] = linha["department_id"]
        for coluna in VAZIAS:
            linha[coluna] = ""
        if linha["profile_status"] == "ELIGIBLE":
            elegiveis += 1
            if linha["profile_id"] not in AXES_PROFILES:
                raise ValueError("Perfil fora das quatro siglas do modelo ativo.")
            for feature in AXES_FEATURES:
                valor = float(linha[feature])
                if not math.isfinite(valor) or valor < 0:
                    raise ValueError("Feature de uma pessoa elegível ausente ou inválida.")
        elif linha["profile_status"] in {
                "NO_OBSERVED_USAGE", "INSUFFICIENT_HISTORY", "EMPLOYMENT_STATUS_UNDATED"}:
            if linha["profile_id"] not in ("", None):
                raise ValueError("Pessoa sem elegibilidade não pode receber perfil.")
            linha["profile_id"] = ""
            for feature in AXES_FEATURES:
                linha[feature] = ""
        else:
            raise ValueError("Estado de elegibilidade fora do contrato.")
        linhas.append(linha)
    if elegiveis != manifesto.get("eligible_rows"):
        raise ValueError("Quantidade de elegíveis do manifesto não confere.")

    cortes_de_origem = list(csv.DictReader(io.StringIO(cortes_bytes.decode("utf-8"))))
    cortes: list[dict[str, str]] = []
    for corte in cortes_de_origem:
        if (corte.get("company_id") != TENANT or corte.get("period") not in periodos
                or corte.get("feature") not in AXES_FEATURES
                or corte.get("cut_source") not in {"COHORT_NATURAL_BREAK", "DEVELOPMENT_REFERENCE"}):
            raise ValueError("Corte fora do contrato de publicação.")
        limite = float(corte["cut"])
        elegiveis_corte = int(corte["eligible_count"])
        if not math.isfinite(limite) or limite < 0 or elegiveis_corte != elegiveis:
            raise ValueError("Valor ou quantidade de elegíveis do corte inválidos.")
        cortes.append({
            "company_id": TENANT, "period": corte["period"], "model_version": VERSION,
            "feature": corte["feature"], "boundary": repr(math.expm1(limite)),
            "cut_source": corte["cut_source"], "eligible_count": corte["eligible_count"],
        })
    esperado = {(periodo, feature) for periodo in periodos for feature in AXES_FEATURES if elegiveis}
    if (len(cortes) != len(esperado)
            or {(linha["period"], linha["feature"]) for linha in cortes} != esperado):
        raise ValueError("Cortes ausentes ou duplicados para o período atualizado.")
    return linhas, cortes


def fronteiras(periodos: set[str]) -> list[dict[str, str]]:
    """Cortes publicados de C01, na escala original (o pipeline corta em log1p)."""
    with CORTES.open(encoding="utf-8", newline="") as fluxo:
        cortes = [linha for linha in csv.DictReader(fluxo)
                  if linha["company_id"] == TENANT and linha["period"] in periodos]
    esperados = {(periodo, feature) for periodo in periodos for feature in AXES_FEATURES}
    if {(linha["period"], linha["feature"]) for linha in cortes} != esperados:
        raise ValueError("Falta corte de algum eixo em algum mês publicado.")
    return [{
        "company_id": TENANT, "period": linha["period"], "model_version": VERSION,
        "feature": linha["feature"], "boundary": repr(math.expm1(float(linha["cut"]))),
        "cut_source": linha["cut_source"], "eligible_count": linha["eligible_count"],
    } for linha in cortes]


def escrever_publicacao(fluxo: TextIO, linhas: list[dict[str, str]],
                        cortes: list[dict[str, str]]) -> None:
    fluxo.write(r"""\set ON_ERROR_STOP on
BEGIN;
CREATE TEMP TABLE ai_profiles_lote_eixos (LIKE ai_usage_profile_snapshots) ON COMMIT DROP;
CREATE TEMP TABLE ai_profiles_cortes_eixos (LIKE ai_usage_profile_axis_cuts) ON COMMIT DROP;
""")
    fluxo.write(f"COPY ai_profiles_cortes_eixos ({', '.join(COLUNAS_CORTE)}) FROM STDIN WITH (FORMAT csv);\n")
    csv.DictWriter(fluxo, COLUNAS_CORTE, lineterminator="\n").writerows(cortes)
    fluxo.write("\\.\n")
    fluxo.write(f"COPY ai_profiles_lote_eixos ({', '.join(COLUMNS)}) FROM STDIN WITH (FORMAT csv);\n")
    csv.DictWriter(fluxo, COLUMNS, extrasaction="ignore", lineterminator="\n").writerows(linhas)
    fluxo.write(r"""\.
LOCK TABLE ai_usage_profile_snapshots IN SHARE ROW EXCLUSIVE MODE;
LOCK TABLE ai_usage_profile_axis_cuts IN SHARE ROW EXCLUSIVE MODE;
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ai_profiles_lote_eixos novo
        JOIN ai_usage_profile_snapshots existente USING (company_id, employee_id, period, model_version)
        WHERE ROW(novo.*) IS DISTINCT FROM ROW(existente.*)
    ) THEN
        RAISE EXCEPTION 'Uma versão publicada não pode substituir atribuições anteriores.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM ai_profiles_cortes_eixos novo
        JOIN ai_usage_profile_axis_cuts existente USING (company_id, period, model_version, feature)
        WHERE ROW(novo.*) IS DISTINCT FROM ROW(existente.*)
    ) THEN
        RAISE EXCEPTION 'Uma versão publicada não pode substituir cortes anteriores.';
    END IF;
END $$;
INSERT INTO ai_usage_profile_snapshots SELECT * FROM ai_profiles_lote_eixos
    ON CONFLICT (company_id, employee_id, period, model_version) DO NOTHING;
INSERT INTO ai_usage_profile_axis_cuts SELECT * FROM ai_profiles_cortes_eixos
    ON CONFLICT (company_id, period, model_version, feature) DO NOTHING;
COMMIT;
""")


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", required=True, type=Path, help="Novo arquivo SQL UTF-8.")
    parser.add_argument("--through-period", metavar="YYYY-MM-01",
                        help="Inclui somente os meses auditados até este mês final.")
    parser.add_argument("--refresh-dir", type=Path,
                        help="Usa a saída conferida de score-axes-refresh para uma nova janela sintética.")
    args = parser.parse_args()
    if args.refresh_dir and args.through_period:
        parser.error("--refresh-dir e --through-period são fluxos distintos; use apenas um.")
    if args.refresh_dir:
        linhas, cortes = inferir_atualizacao(args.refresh_dir)
    else:
        linhas = inferir()
        if args.through_period:
            if args.through_period not in {linha["period"] for linha in linhas}:
                parser.error("--through-period deve ser um mês final presente no painel auditado, "
                             "no formato YYYY-MM-01.")
            limite = date.fromisoformat(args.through_period)
            linhas = [linha for linha in linhas if date.fromisoformat(linha["period"]) <= limite]
        # Meses sem ninguém elegível não têm corte: não há fronteira a mostrar.
        cortes = fronteiras({linha["period"] for linha in linhas if linha["profile_status"] == "ELIGIBLE"})
    with args.output.open("x", encoding="utf-8", newline="") as fluxo:
        escrever_publicacao(fluxo, linhas, cortes)
    print(f"{len(linhas)} atribuições e {len(cortes)} cortes de {TENANT} escritos em {args.output}.")


if __name__ == "__main__":
    main()
