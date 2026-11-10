import csv
import io
import json
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

from importar_base import (
    LIMITE_ARQUIVO_BYTES, PREFIXO, duracao_evento, instante, ler_entrada,
    ler_pacote, montar, sha256,
)


PACOTE = Path(__file__).resolve().parents[1] / "SUI-378" / "SUI378_ENTREGA_COMPLETA_v1.1.0.zip"


class ImportarBaseTests(unittest.TestCase):
    def test_importa_o_pacote_aprovado(self):
        resultado = montar(*ler_pacote(PACOTE))
        self.assertEqual(resultado["minimoCasos"], 10)
        self.assertEqual(sum(len(p["casos"]) for p in resultado["processos"]), 309)

    def test_recusa_reducao_do_limiar_com_manifesto_reescrito(self):
        with ZipFile(PACOTE) as original:
            manifesto = json.loads(original.read(PREFIXO + "output/manifest.json"))
            plano = json.loads(original.read(PREFIXO + "config/generation_plan.json"))
            eventos = original.read(PREFIXO + "output/event_log.csv")
            leitor = csv.DictReader(io.StringIO(original.read(PREFIXO + "output/process_catalog.csv").decode()))
            catalogo = list(leitor)
        plano["minimum_cases_for_analysis"] = 1
        for linha in catalogo:
            linha["minimum_cases_for_analysis"] = "1"
            for campo in ("full_sample_adequacy", "calibration_sample_adequacy", "evaluation_sample_adequacy"):
                linha[campo] = "SUFFICIENT"
        csv_catalogo = io.StringIO(newline="")
        escritor = csv.DictWriter(csv_catalogo, fieldnames=leitor.fieldnames)
        escritor.writeheader()
        escritor.writerows(catalogo)
        plano_bytes = json.dumps(plano).encode()
        catalogo_bytes = csv_catalogo.getvalue().encode()
        manifesto["inputs"]["config/generation_plan.json"] = sha256(plano_bytes)
        manifesto["outputs"]["process_catalog.csv"] = sha256(catalogo_bytes)
        with tempfile.TemporaryDirectory() as temp:
            alterado = Path(temp) / "alterado.zip"
            with ZipFile(alterado, "w") as zip_alterado:
                zip_alterado.writestr(PREFIXO + "output/manifest.json", json.dumps(manifesto))
                zip_alterado.writestr(PREFIXO + "config/generation_plan.json", plano_bytes)
                zip_alterado.writestr(PREFIXO + "output/process_catalog.csv", catalogo_bytes)
                zip_alterado.writestr(PREFIXO + "output/event_log.csv", eventos)
            with self.assertRaisesRegex(ValueError, "Manifesto diferente"):
                ler_pacote(alterado)

    def test_limita_tamanho_descompactado_da_entrada(self):
        arquivo = io.BytesIO()
        with ZipFile(arquivo, "w") as pacote:
            pacote.writestr(PREFIXO + "output/manifest.json", b"0" * (LIMITE_ARQUIVO_BYTES + 1))
        with ZipFile(arquivo) as pacote, self.assertRaisesRegex(ValueError, "acima do limite"):
            ler_entrada(pacote, "output/manifest.json")

    def test_preserva_zero_e_nulo_mas_recusa_duracao_negativa_fracionaria(self):
        inicio = instante("2026-01-10T09:00:00.100000Z")
        fim = instante("2026-01-10T09:00:00.000000Z")
        self.assertEqual(duracao_evento(inicio, inicio, "0"), 0)
        self.assertIsNone(duracao_evento(inicio, None, ""))
        with self.assertRaisesRegex(ValueError, "Duração incompatível"):
            duracao_evento(inicio, fim, "0")
