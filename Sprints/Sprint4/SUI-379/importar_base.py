"""Importa fatos da SUI-378 para o recurso privado da SUI-379."""
import argparse
import csv
import gzip
import hashlib
import io
import json
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path
from zipfile import ZipFile

PREFIXO = "Sprints/Sprint4/SUI-378/"
VERSAO = "1.1.0"
FONTE = "SYNTHETIC_DEMONSTRATION"
SHA256_MANIFESTO = "a740502b86b32316cc33097be8cf726965298e41b89c1599ea526a2be17dc8fa"
LIMITE_ARQUIVO_BYTES = 1024 * 1024


def sha256(dados):
    return hashlib.sha256(dados).hexdigest()


def ler_entrada(pacote, nome):
    with pacote.open(PREFIXO + nome) as entrada:
        dados = entrada.read(LIMITE_ARQUIVO_BYTES + 1)
    if len(dados) > LIMITE_ARQUIVO_BYTES:
        raise ValueError(f"Arquivo do piloto acima do limite: {nome}")
    return dados


def ler_pacote(caminho):
    with ZipFile(caminho) as pacote:
        manifesto_bytes = ler_entrada(pacote, "output/manifest.json")
        if sha256(manifesto_bytes) != SHA256_MANIFESTO:
            raise ValueError("Manifesto diferente da versão aprovada para o piloto.")
        manifesto = json.loads(manifesto_bytes)
        if (manifesto["dataset_version"] != VERSAO or manifesto["source_type"] != FONTE
                or manifesto["personal_data_included"] is not False):
            raise ValueError("O piloto exige o pacote sintético SUI-378 v1.1.0.")

        def verificado(nome, grupo):
            dados = ler_entrada(pacote, nome)
            chave = Path(nome).name if grupo == "outputs" else nome
            if sha256(dados) != manifesto[grupo][chave]:
                raise ValueError(f"Arquivo incompatível com o manifesto: {nome}")
            return dados

        plano = json.loads(verificado("config/generation_plan.json", "inputs"))
        catalogo = verificado("output/process_catalog.csv", "outputs")
        eventos = verificado("output/event_log.csv", "outputs")
    return plano, catalogo, eventos


def linhas(dados):
    return csv.DictReader(io.StringIO(dados.decode("utf-8-sig"), newline=""))


def instante(valor):
    if not valor:
        return None
    resultado = datetime.fromisoformat(valor.replace("Z", "+00:00"))
    if resultado.utcoffset() is None:
        raise ValueError("Timestamp sem timezone.")
    return resultado


def duracao_evento(inicio, fim, valor):
    registrado = int(valor) if valor else None
    if inicio is None or fim is None:
        if registrado is not None:
            raise ValueError("Duração incompatível com os timestamps.")
        return None
    if registrado is None or registrado < 0 or fim - inicio != timedelta(seconds=registrado):
        raise ValueError("Duração incompatível com os timestamps.")
    return registrado


def montar(plano, catalogo, eventos):
    minimo = plano["minimum_cases_for_analysis"]
    processos = {}
    for linha in linhas(catalogo):
        chave = (linha["company_id"], linha["process_id"])
        if chave in processos or linha["is_synthetic"] != "true" or linha["source_type"] != FONTE:
            raise ValueError(f"Processo inválido: {chave}")
        processos[chave] = (linha, {})

    for linha in linhas(eventos):
        chave = (linha["company_id"], linha["process_id"])
        particao = linha["partition"]
        if particao not in {"CALIBRATION", "EVALUATION"} or linha["is_synthetic"] != "true" or linha["source_type"] != FONTE:
            raise ValueError("Evento fora da partição ou da fonte esperada.")
        casos = processos[chave][1]
        caso = casos.setdefault(linha["case_id"], {"id": linha["case_id"], "particao": particao, "eventos": []})
        if caso["particao"] != particao:
            raise ValueError("Caso presente em mais de uma partição.")
        inicio, fim = instante(linha["timestamp_start"]), instante(linha["timestamp_end"])
        duracao = duracao_evento(inicio, fim, linha["duration_seconds"])
        ordem = int(linha["sequence"])
        papel = linha["actor_role"]
        if not papel.strip():
            raise ValueError("Evento sem papel de processo.")
        evento = {"ordem": ordem, "atividade": linha["activity"] or None,
                  "papel": papel, "duracaoSegundos": duracao}
        caso["eventos"].append((ordem, inicio, fim, evento))

    saida = []
    for (empresa, processo), (linha, casos) in sorted(processos.items()):
        particoes = Counter(caso["particao"] for caso in casos.values())
        amostras = (("case_count", "full_sample_adequacy", len(casos)),
                    ("calibration_case_count", "calibration_sample_adequacy", particoes["CALIBRATION"]),
                    ("evaluation_case_count", "evaluation_sample_adequacy", particoes["EVALUATION"]))
        for campo, adequacao, total in amostras:
            if (total != int(linha[campo]) or int(linha["minimum_cases_for_analysis"]) != minimo
                    or linha[adequacao] != ("SUFFICIENT" if total >= minimo else "INSUFFICIENT")):
                raise ValueError(f"Amostra incompatível com o catálogo: {empresa}/{processo}/{campo}")
        for caso in casos.values():
            ordenados = sorted(caso["eventos"], key=lambda item: item[0])
            ordens = [item[0] for item in ordenados]
            inicios = [item[1] for item in ordenados if item[1] is not None]
            fins = [item[2] for item in ordenados if item[2] is not None]
            if min(ordens) < 1 or len(set(ordens)) != len(ordens) or inicios != sorted(inicios) or fins != sorted(fins):
                raise ValueError(f"Sequência inválida: {empresa}/{processo}/{caso['id']}")
            caso["eventos"] = [item[3] for item in ordenados]
        saida.append({"empresa": empresa, "id": processo, "nome": linha["process_name"],
                      "casos": sorted(casos.values(), key=lambda caso: caso["id"])})
    return {"versao": VERSAO, "fonte": FONTE, "sha256Eventos": sha256(eventos),
            "minimoCasos": minimo, "processos": saida}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("pacote", type=Path)
    parser.add_argument("saida", type=Path)
    args = parser.parse_args()
    recurso = montar(*ler_pacote(args.pacote))
    dados = json.dumps(recurso, ensure_ascii=False, separators=(",", ":")).encode()
    with args.saida.open("wb") as arquivo, gzip.GzipFile(filename="", fileobj=arquivo, mode="wb", mtime=0) as gz:
        gz.write(dados)
