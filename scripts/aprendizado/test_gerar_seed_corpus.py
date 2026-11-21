import copy
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

import yaml

from gerar_seed_corpus import ErroCorpus, gerar_sql, validar_corpus


CORPUS = Path(__file__).with_name("corpus")
VERSAO = "2026-11-21.1"
CONTAGEM_POR_PERFIL = {"COLLABORATOR": 9, "MANAGER": 7, "TENANT_ADMIN": 5}


class PublicacaoCorpusTests(unittest.TestCase):
    def setUp(self):
        temporario = TemporaryDirectory()
        self.addCleanup(temporario.cleanup)
        self.diretorio = Path(temporario.name)
        self.licao = yaml.safe_load((CORPUS / "ML-I02.yaml").read_text(encoding="utf-8"))
        self.licao["revisao"] = {
            "autor": None, "revisor": None, "data": None, "aprovada": False,
        }

    def salvar(self, licao, diretorio=None):
        destino = diretorio or self.diretorio
        (destino / f"{licao['codigo']}.yaml").write_text(
            yaml.safe_dump(licao, allow_unicode=True, sort_keys=False),
            encoding="utf-8",
        )

    def aprovada(self):
        """Revisão fictícia confinada à fixture temporária."""
        licao = copy.deepcopy(self.licao)
        licao["revisao"] = {
            "autor": "Autor da fixture",
            "revisor": "Revisor da fixture",
            "data": "2026-11-21",
            "aprovada": True,
        }
        return licao

    def test_corpus_cobre_o_catalogo_e_os_perfis_definidos(self):
        licoes = validar_corpus(CORPUS, rascunhos=True)
        codigos = {licao["codigo"] for licao in licoes}
        esperados = {f"ML-P{i:02d}" for i in range(1, 8)}
        esperados.update(f"ML-{prefixo}{i:02d}" for prefixo in ("I", "G") for i in range(1, 4))
        self.assertEqual(esperados, codigos)
        self.assertEqual(len(esperados), len(licoes))
        por_perfil = {
            perfil: sum(perfil in licao["perfisAlvo"] for licao in licoes)
            for perfil in CONTAGEM_POR_PERFIL
        }
        self.assertEqual(CONTAGEM_POR_PERFIL, por_perfil)

    def test_passa_como_rascunho_e_recusa_publicacao_sem_revisao(self):
        self.salvar(self.licao)
        self.assertEqual(["ML-I02"], [
            item["codigo"] for item in validar_corpus(self.diretorio, rascunhos=True)
        ])
        with self.assertRaises(ErroCorpus):
            validar_corpus(self.diretorio)

    def test_recusa_revisor_igual_ao_autor_ou_sem_data(self):
        for valor in ("sem data", "mesma pessoa"):
            with self.subTest(valor=valor):
                licao = self.aprovada()
                if valor == "sem data":
                    licao["revisao"]["data"] = None
                else:
                    licao["revisao"]["revisor"] = licao["revisao"]["autor"]
                self.salvar(licao)
                with self.assertRaises(ErroCorpus):
                    validar_corpus(self.diretorio)

    def test_recusa_desafio_sem_marcador_ou_termo_do_enunciado(self):
        for campo in ("marcadoresObrigatorios", "termosChave"):
            with self.subTest(campo=campo):
                licao = self.aprovada()
                licao["desafio"]["rubrica"][campo].append("Termo ausente do enunciado")
                self.salvar(licao)
                with self.assertRaises(ErroCorpus):
                    validar_corpus(self.diretorio)

    def test_recusa_rubrica_subjetiva_e_rubrica_sem_criterio_obrigatorio(self):
        for valor in ("critério subjetivo", "todos opcionais"):
            with self.subTest(valor=valor):
                licao = self.aprovada()
                criterios = licao["desafio"]["rubrica"]["criterios"]
                if valor == "critério subjetivo":
                    criterios[0]["verificacao"]["tipo"] = "CLAREZA_SUBJETIVA"
                else:
                    for criterio in criterios:
                        criterio["obrigatorio"] = False
                self.salvar(licao)
                with self.assertRaises(ErroCorpus):
                    validar_corpus(self.diretorio)

    def test_recusa_padrao_de_dado_pessoal_na_pratica(self):
        licao = self.aprovada()
        licao["conteudo"]["moldePratica"]["depois"] += " Contato: pessoa@example.invalid."
        self.salvar(licao)
        with self.assertRaises(ErroCorpus):
            validar_corpus(self.diretorio)

    def test_recusa_fonte_sem_referencia_e_perfil_fora_da_especificacao(self):
        for invalido in ("fonte", "perfil"):
            with self.subTest(invalido=invalido):
                licao = self.aprovada()
                if invalido == "fonte":
                    licao["fonte"]["referencia"] = ""
                else:
                    licao["perfisAlvo"].append("COLLABORATOR")
                self.salvar(licao)
                with self.assertRaises(ErroCorpus):
                    validar_corpus(self.diretorio)

    def test_conteudo_alterado_exige_subir_versao(self):
        anterior = self.diretorio / "anterior"
        anterior.mkdir()
        self.salvar(self.aprovada(), anterior)
        licao = self.aprovada()
        licao["conteudo"]["teoria"] += " Verifique os dados no mesmo recorte."
        self.salvar(licao)
        with self.assertRaises(ErroCorpus):
            validar_corpus(self.diretorio, anterior=anterior)

        licao["versao"] += 1
        self.salvar(licao)
        self.assertEqual(2, validar_corpus(self.diretorio, anterior=anterior)[0]["versao"])

    def test_revisao_sem_alteracao_no_conteudo_preserva_versao(self):
        anterior = self.diretorio / "anterior"
        anterior.mkdir()
        self.salvar(self.licao, anterior)
        self.salvar(self.aprovada())
        self.assertEqual(1, validar_corpus(self.diretorio, anterior=anterior)[0]["versao"])

    def test_sql_reproduzivel_escapa_texto_e_respeita_perfil_e_gatilho(self):
        licao = self.aprovada()
        licao["conteudo"]["conceito"] += " Exemplo: alinhar a fonte d'água fictícia."
        self.salvar(licao)
        selecionadas = validar_corpus(self.diretorio)
        sql = gerar_sql(selecionadas, VERSAO)
        self.assertEqual(sql, gerar_sql(validar_corpus(self.diretorio), VERSAO))
        self.assertIn("learning_techniques", sql)
        self.assertIn("learning_lessons", sql)
        self.assertIn("TENANT_ADMIN", sql)
        self.assertIn("CURADA", sql)
        self.assertIn("d''água", sql)
        self.assertNotIn("INSERT INTO learning_trigger_rules", sql)

    def test_so_p01_emite_regra_automatica_suportada_e_pedido_segue_sem_regra(self):
        for codigo in ("ML-P01", "ML-P02"):
            with self.subTest(codigo=codigo):
                licao = yaml.safe_load((CORPUS / f"{codigo}.yaml").read_text(encoding="utf-8"))
                licao["revisao"] = self.aprovada()["revisao"]
                self.salvar(licao)
                sql = gerar_sql(validar_corpus(self.diretorio, codigos=[codigo]), VERSAO)
                if codigo == "ML-P01":
                    self.assertIn("INSERT INTO learning_trigger_rules", sql)
                    self.assertIn("OCORRENCIA", sql)
                else:
                    self.assertNotIn("INSERT INTO learning_trigger_rules", sql)


if __name__ == "__main__":
    unittest.main()
