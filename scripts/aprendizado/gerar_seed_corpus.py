"""Valida o corpus curado do Maestro e gera uma migration Flyway reproduzível."""

from __future__ import annotations

import argparse
from datetime import date
import json
from pathlib import Path
import re
import sys
import unicodedata
from urllib.parse import urlsplit
from uuid import NAMESPACE_URL, uuid5

import yaml


# Matriz da SUI-389, seções 4.1 a 4.3 e 5.3.
CATALOGO = {
    "ML-P01": ({"COLLABORATOR", "MANAGER"}, "OCORRENCIA"),
    "ML-P02": ({"COLLABORATOR", "MANAGER"}, "PEDIDO"),
    "ML-P03": ({"COLLABORATOR", "MANAGER"}, "PEDIDO"),
    "ML-P04": ({"COLLABORATOR"}, "PEDIDO"),
    "ML-P05": ({"COLLABORATOR"}, "PEDIDO"),
    "ML-P06": ({"COLLABORATOR"}, "PEDIDO"),
    "ML-P07": ({"COLLABORATOR"}, "PEDIDO"),
    "ML-I01": ({"MANAGER", "TENANT_ADMIN"}, "TELA"),
    "ML-I02": ({"TENANT_ADMIN"}, "OCORRENCIA"),
    "ML-I03": ({"TENANT_ADMIN"}, "PEDIDO"),
    "ML-G01": ({"COLLABORATOR", "MANAGER", "TENANT_ADMIN"}, "TELA"),
    "ML-G02": ({"COLLABORATOR", "MANAGER"}, "TELA"),
    "ML-G03": ({"MANAGER", "TENANT_ADMIN"}, "TELA"),
}
TIPOS_LICAO = {"P": "PROMPTS", "I": "INSIGHT", "G": "GRAFICOS"}
PARAMETROS = {
    "AUSENCIA_DE_PADRAO": {"padroes"},
    "PRESENCA_DE_MARCADOR": {"marcadores"},
    "PRESENCA_DE_TERMOS": {"termos", "minimo"},
    "PRESENCA_DE_EXPRESSAO": {"expressoes"},
    "CONTAGEM_MINIMA": {"expressao", "minimo"},
    "EXTENSAO": {"minimoCaracteres", "maximoCaracteres"},
}

# Vocabulário e padrões de Rubrica.Padrao no backend.
PADROES_PESSOAIS = {
    "CPF": re.compile(r"(?<!\d)(?:\d{3}\.\d{3}\.\d{3}-\d{2}|\d{11})(?!\d)", re.ASCII),
    "CNPJ": re.compile(r"(?<!\d)(?:\d{2}\.\d{3}\.\d{3}/\d{4}-\d{2}|\d{14})(?!\d)", re.ASCII),
    "EMAIL": re.compile(r"[a-z0-9.!#$%&'*+/=?^_\x60{|}~-]+@[a-z0-9-]+(?:\.[a-z0-9-]+)+"),
    "TELEFONE": re.compile(r"(?<!\d)(?:(?:\+55[ -]?)?(?:\(\d{2}\)|\d{2})[ -]?)?\d{4,5}[- ]\d{4}(?!\d)", re.ASCII),
    "CARTAO": re.compile(r"(?<!\d)\d{4}(?:[ -]?\d{4}){3}(?!\d)", re.ASCII),
}
VERSAO_CORPUS = re.compile(r"([0-9]{4}-[0-9]{2}-[0-9]{2})\.[1-9][0-9]*")


class ErroCorpus(ValueError):
    """Dado de autoria incompatível com a publicação."""


class CarregadorCorpus(yaml.SafeLoader):
    def construct_mapping(self, node, deep=False):
        campos = super().construct_mapping(node, deep=deep)
        if len(campos) != len(node.value):
            raise ErroCorpus("YAML contém chave repetida")
        return campos


def _objeto(valor, campo, obrigatorios, opcionais=()):
    if not isinstance(valor, dict) or any(not isinstance(chave, str) for chave in valor):
        raise ErroCorpus(f"{campo}: informe um objeto com chaves textuais")
    chaves = set(valor)
    faltantes = sorted(set(obrigatorios) - chaves)
    extras = sorted(chaves - set(obrigatorios) - set(opcionais))
    if faltantes or extras:
        partes = []
        if faltantes:
            partes.append("campos ausentes: " + ", ".join(faltantes))
        if extras:
            partes.append("campos desconhecidos: " + ", ".join(extras))
        raise ErroCorpus(f"{campo}: {'; '.join(partes)}")
    return valor


def _texto(valor, campo):
    if not isinstance(valor, str) or not valor.strip() or "\0" in valor:
        raise ErroCorpus(f"{campo}: informe texto não vazio sem caracteres nulos")
    return valor


def _normalizar(valor):
    return "".join(
        caractere for caractere in unicodedata.normalize("NFD", valor.lower())
        if not unicodedata.category(caractere).startswith("M")
    )


def _lista_textos(valor, campo):
    if not isinstance(valor, list) or not valor:
        raise ErroCorpus(f"{campo}: informe uma lista não vazia")
    textos = [_texto(item, campo) for item in valor]
    if len({_normalizar(item) for item in textos}) != len(textos):
        raise ErroCorpus(f"{campo}: há valores repetidos")
    return textos


def _inteiro(valor, campo, minimo=1):
    if type(valor) is not int or valor < minimo:
        raise ErroCorpus(f"{campo}: informe um inteiro maior ou igual a {minimo}")
    return valor


def _data(valor, campo):
    if type(valor) is date:
        return valor.isoformat()
    if isinstance(valor, str) and re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", valor):
        try:
            return date.fromisoformat(valor).isoformat()
        except ValueError:
            pass
    raise ErroCorpus(f"{campo}: informe uma data válida em AAAA-MM-DD")


def _validar_fonte(valor):
    fonte = _objeto(valor, "fonte", ("referencia", "tipo", "consultadaEm"), ("url",))
    _texto(fonte["referencia"], "fonte.referencia")
    if fonte["tipo"] not in ("DOCUMENTACAO_PUBLICA", "MATERIAL_DA_DISCIPLINA"):
        raise ErroCorpus("fonte.tipo: use DOCUMENTACAO_PUBLICA ou MATERIAL_DA_DISCIPLINA")
    _data(fonte["consultadaEm"], "fonte.consultadaEm")
    if fonte.get("url") is not None:
        try:
            url = urlsplit(_texto(fonte["url"], "fonte.url"))
        except ValueError as erro:
            raise ErroCorpus("fonte.url: informe uma URL válida HTTP ou HTTPS") from erro
        if url.scheme not in ("http", "https") or not url.hostname:
            raise ErroCorpus("fonte.url: informe uma URL válida HTTP ou HTTPS")


def _validar_revisao(valor, rascunho):
    campos_identidade = ("autor", "revisor", "data")
    revisao = _objeto(valor, "revisao", (*campos_identidade, "aprovada"))
    if type(revisao["aprovada"]) is not bool:
        raise ErroCorpus("revisao.aprovada: informe true ou false")
    if rascunho and not revisao["aprovada"]:
        for chave in ("autor", "revisor"):
            if revisao[chave] is not None:
                _texto(revisao[chave], f"revisao.{chave}")
        if revisao["data"] is not None:
            _data(revisao["data"], "revisao.data")
        return
    if not revisao["aprovada"]:
        raise ErroCorpus("revisao.aprovada: revisão humana pendente")
    autor = _texto(revisao["autor"], "revisao.autor")
    revisor = _texto(revisao["revisor"], "revisao.revisor")
    if _normalizar(" ".join(autor.split())) == _normalizar(" ".join(revisor.split())):
        raise ErroCorpus("revisao.revisor: escolha uma pessoa diferente do autor")
    _data(revisao["data"], "revisao.data")


def _verificar_sintetico(texto, campo):
    for nome, padrao in PADROES_PESSOAIS.items():
        if padrao.search(_normalizar(texto)):
            raise ErroCorpus(f"{campo}: contém padrão de dado pessoal ({nome})")


def _declarados(usados, declarados, campo):
    if {_normalizar(valor) for valor in usados} - {_normalizar(valor) for valor in declarados}:
        raise ErroCorpus(f"{campo}: use apenas valores declarados na própria rubrica")


def _validar_verificacao(valor, campo, marcadores, termos):
    if not isinstance(valor, dict):
        raise ErroCorpus(f"{campo}: informe um objeto com o tipo de verificação")
    tipo = _texto(valor.get("tipo"), f"{campo}.tipo")
    if tipo not in PARAMETROS:
        raise ErroCorpus(f"{campo}.tipo: tipo de verificação desconhecido")
    _objeto(valor, campo, {"tipo", *PARAMETROS[tipo]})

    if tipo == "AUSENCIA_DE_PADRAO":
        padroes = _lista_textos(valor["padroes"], f"{campo}.padroes")
        if set(padroes) - PADROES_PESSOAIS.keys():
            raise ErroCorpus(f"{campo}.padroes: padrão de dado pessoal desconhecido")
    elif tipo == "PRESENCA_DE_MARCADOR":
        usados = _lista_textos(valor["marcadores"], f"{campo}.marcadores")
        _declarados(usados, marcadores, f"{campo}.marcadores")
    elif tipo == "PRESENCA_DE_TERMOS":
        usados = _lista_textos(valor["termos"], f"{campo}.termos")
        _declarados(usados, termos, f"{campo}.termos")
        if _inteiro(valor["minimo"], f"{campo}.minimo") > len(usados):
            raise ErroCorpus(f"{campo}.minimo: excede o número de termos")
    elif tipo == "PRESENCA_DE_EXPRESSAO":
        _lista_textos(valor["expressoes"], f"{campo}.expressoes")
    elif tipo == "CONTAGEM_MINIMA":
        _texto(valor["expressao"], f"{campo}.expressao")
        _inteiro(valor["minimo"], f"{campo}.minimo")
    elif tipo == "EXTENSAO":
        minimo = _inteiro(valor["minimoCaracteres"], f"{campo}.minimoCaracteres", minimo=0)
        maximo = _inteiro(valor["maximoCaracteres"], f"{campo}.maximoCaracteres")
        if maximo < minimo:
            raise ErroCorpus(f"{campo}: máximo de caracteres menor que o mínimo")


def _validar_desafio(valor):
    desafio = _objeto(valor, "desafio", ("moldeEnunciado", "rubrica"))
    enunciado = _texto(desafio["moldeEnunciado"], "desafio.moldeEnunciado")
    _verificar_sintetico(enunciado, "desafio.moldeEnunciado")
    rubrica = _objeto(
        desafio["rubrica"], "desafio.rubrica", ("marcadoresObrigatorios", "termosChave", "criterios")
    )
    marcadores = _lista_textos(rubrica["marcadoresObrigatorios"], "rubrica.marcadoresObrigatorios")
    termos = _lista_textos(rubrica["termosChave"], "rubrica.termosChave")
    enunciado_normalizado = _normalizar(enunciado)
    if any(_normalizar(item) not in enunciado_normalizado for item in [*marcadores, *termos]):
        raise ErroCorpus("desafio.moldeEnunciado: apresente todos os marcadores obrigatórios e termos-chave")

    criterios = rubrica["criterios"]
    if not isinstance(criterios, list) or not criterios:
        raise ErroCorpus("rubrica.criterios: informe uma lista não vazia")
    codigos = []
    for indice, valor_criterio in enumerate(criterios, start=1):
        campo = f"rubrica.criterios[{indice}]"
        criterio = _objeto(valor_criterio, campo, ("codigo", "descricao", "obrigatorio", "verificacao", "feedback"))
        codigos.append(_texto(criterio["codigo"], f"{campo}.codigo"))
        _texto(criterio["descricao"], f"{campo}.descricao")
        _texto(criterio["feedback"], f"{campo}.feedback")
        if type(criterio["obrigatorio"]) is not bool:
            raise ErroCorpus(f"{campo}.obrigatorio: informe true ou false")
        _validar_verificacao(criterio["verificacao"], f"{campo}.verificacao", marcadores, termos)
    if len(set(codigos)) != len(codigos):
        raise ErroCorpus("rubrica.criterios: há códigos de critério repetidos")
    if not any(criterio["obrigatorio"] for criterio in criterios):
        raise ErroCorpus("rubrica.criterios: inclua ao menos um critério obrigatório")


def _validar_licao(licao, rascunho):
    _objeto(
        licao, "lição", ("codigo", "versao", "tipo", "titulo", "perfisAlvo",
                        "duracaoAlvoSegundos", "gatilho", "fonte", "revisao", "conteudo", "desafio")
    )
    codigo = _texto(licao["codigo"], "codigo")
    if codigo not in CATALOGO:
        raise ErroCorpus(f"codigo: {codigo} não consta no catálogo da SUI-389")
    papeis, tipo_gatilho = CATALOGO[codigo]
    _inteiro(licao["versao"], "versao")
    if licao["tipo"] != TIPOS_LICAO[codigo[3]]:
        raise ErroCorpus("tipo: incompatível com o código no catálogo")
    if len(_texto(licao["titulo"], "titulo")) > 200:
        raise ErroCorpus("titulo: excede 200 caracteres")
    if set(_lista_textos(licao["perfisAlvo"], "perfisAlvo")) != papeis:
        raise ErroCorpus("perfisAlvo: incompatíveis com a matriz da SUI-389")
    _inteiro(licao["duracaoAlvoSegundos"], "duracaoAlvoSegundos")
    gatilho = _objeto(licao["gatilho"], "gatilho", ("tipo", "ativo"))
    if gatilho["tipo"] != tipo_gatilho or type(gatilho["ativo"]) is not bool:
        raise ErroCorpus("gatilho: use o tipo da SUI-389 e informe ativo como true ou false")
    _validar_fonte(licao["fonte"])
    _validar_revisao(licao["revisao"], rascunho)
    conteudo = _objeto(licao["conteudo"], "conteudo", ("teoria", "conceito", "moldePratica"))
    for campo in ("teoria", "conceito"):
        _verificar_sintetico(_texto(conteudo[campo], campo), f"conteudo.{campo}")
    pratica = _objeto(conteudo["moldePratica"], "conteudo.moldePratica", ("antes", "depois"))
    for parte in ("antes", "depois"):
        campo = f"conteudo.moldePratica.{parte}"
        _verificar_sintetico(_texto(pratica[parte], campo), campo)
    _validar_desafio(licao["desafio"])


def _ler_corpus(diretorio):
    caminhos = sorted([*diretorio.glob("*.yaml"), *diretorio.glob("*.yml")])
    if not caminhos:
        raise ErroCorpus(f"{diretorio}: nenhum YAML de lição encontrado")
    licoes = {}
    for arquivo in caminhos:
        try:
            licao = yaml.load(arquivo.read_text(encoding="utf-8-sig"), Loader=CarregadorCorpus)
            if not isinstance(licao, dict) or licao.get("codigo") != arquivo.stem:
                raise ErroCorpus("codigo deve corresponder ao nome do arquivo")
            if arquivo.stem in licoes:
                raise ErroCorpus(f"codigo repetido: {arquivo.stem}")
        except (OSError, UnicodeError, yaml.YAMLError, ErroCorpus) as erro:
            raise ErroCorpus(f"{arquivo.name}: {erro}") from erro
        licoes[arquivo.stem] = licao
    return licoes


def _conteudo_versionado(licao):
    campos = {chave: valor for chave, valor in licao.items() if chave not in {"versao", "revisao"}}
    fonte = dict(campos["fonte"])
    fonte["consultadaEm"] = _data(fonte["consultadaEm"], "fonte.consultadaEm")
    if fonte.get("url") is None:
        fonte.pop("url", None)
    return {**campos, "fonte": fonte}


def _validar_historico(licao, anterior):
    versao_anterior = _inteiro(anterior.get("versao"), "versao anterior")
    versao = licao["versao"]
    if versao < versao_anterior:
        raise ErroCorpus(f"versao: não pode ser menor que a versão anterior ({versao_anterior})")
    if versao == versao_anterior and _conteudo_versionado(licao) != _conteudo_versionado(anterior):
        raise ErroCorpus(f"versao: alteração de conteúdo exige versão maior que a anterior ({versao_anterior})")


def validar_corpus(diretorio, *, rascunhos=False, codigos=(), anterior=None):
    """Valida o corpus inteiro ou as técnicas explicitamente selecionadas."""
    atual = _ler_corpus(Path(diretorio))
    historico = _ler_corpus(Path(anterior)) if anterior is not None else {}
    escolhidos = sorted(set(codigos) or atual.keys())
    licoes = []
    for codigo in escolhidos:
        if codigo not in atual:
            raise ErroCorpus(f"{codigo}: lição ausente no corpus")
        licao = atual[codigo]
        try:
            _validar_licao(licao, rascunhos)
            if codigo in historico:
                _validar_historico(licao, historico[codigo])
        except ErroCorpus as erro:
            raise ErroCorpus(f"{codigo}: {erro}") from erro
        licoes.append(licao)
    return licoes


def _literal(valor):
    return "'" + str(valor).replace("'", "''") + "'"


def _json(valor):
    return json.dumps(valor, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def _id(versao, codigo, finalidade):
    return uuid5(NAMESPACE_URL, f"urn:maestro:aprendizado:{versao}:{codigo}:{finalidade}")


def _inserir(tabela, colunas, valores):
    return f"INSERT INTO {tabela} ({colunas})\nVALUES ({', '.join(valores)});"


def _sql_licao(licao, versao):
    codigo = licao["codigo"]
    tecnica = _literal(_id(versao, codigo, "tecnica"))
    versao_sql = _literal(versao)
    conteudo = licao["conteudo"]
    pratica = conteudo["moldePratica"]
    desafio = licao["desafio"]
    blocos = [
        f"-- {codigo}, versão autoral {licao['versao']}",
        f"UPDATE learning_techniques SET active = FALSE WHERE code = {_literal(codigo)} AND active = TRUE;",
        _inserir(
            "learning_techniques",
            "technique_id, code, title, lesson_type, target_roles, target_duration_seconds, rubric, corpus_version, active",
            [tecnica, _literal(codigo), _literal(licao["titulo"]), _literal(licao["tipo"]),
             f"CAST({_literal(_json(licao['perfisAlvo']))} AS JSONB)", str(licao["duracaoAlvoSegundos"]),
             f"CAST({_literal(_json(desafio['rubrica']))} AS JSONB)", versao_sql, "TRUE"],
        ),
    ]
    metadados = {
        "versao": licao["versao"],
        "gatilho": licao["gatilho"],
        "fonte": {**licao["fonte"], "consultadaEm": _data(licao["fonte"]["consultadaEm"], "fonte.consultadaEm")},
        "revisao": {**licao["revisao"], "data": _data(licao["revisao"]["data"], "revisao.data")},
    }
    for tipo, entrada in (("METADADOS_CORPUS", metadados), ("MOLDE_PRATICA", pratica)):
        blocos.append(_inserir(
            "learning_corpus_entries", "entry_id, technique_id, company_id, entry_type, content, corpus_version",
            [_literal(_id(versao, codigo, tipo)), tecnica, "NULL", _literal(tipo), _literal(_json(entrada)), versao_sql],
        ))
    for papel in sorted(licao["perfisAlvo"]):
        blocos.append(_inserir(
            "learning_lessons", "lesson_id, technique_id, role, theory, concept, practice, "
            "challenge_statement, corpus_version, origin",
            [_literal(_id(versao, codigo, papel)), tecnica, _literal(papel), _literal(conteudo["teoria"]),
             _literal(conteudo["conceito"]), _literal(f"Antes:\n{pratica['antes'].rstrip()}\n\nDepois:\n{pratica['depois'].rstrip()}"),
             _literal(desafio["moldeEnunciado"]), versao_sql, "'CURADA'"],
        ))
    # A implementação vigente dos sinais automáticos só reconhece ML-P01.
    if codigo == "ML-P01" and licao["gatilho"]["ativo"]:
        blocos.append(_inserir(
            "learning_trigger_rules", "rule_id, technique_id, trigger_type, active, conditions, precedence",
            [_literal(_id(versao, codigo, "gatilho")), tecnica, "'OCORRENCIA'", "TRUE", "CAST('[]' AS JSONB)", "1"],
        ))
    return "\n".join(blocos)


def gerar_sql(licoes, versao_corpus):
    """Emite somente lições com aprovação humana registrada."""
    versao = VERSAO_CORPUS.fullmatch(versao_corpus)
    if not versao or len(versao_corpus) > 40:
        raise ErroCorpus("versao-corpus: use AAAA-MM-DD.sequencial, por exemplo 2026-11-21.1")
    _data(versao[1], "versao-corpus")
    if not licoes:
        raise ErroCorpus("nenhuma lição para publicar")
    codigos = set()
    blocos = [f"-- Corpus curado do Maestro, versão {versao_corpus}. Gerado de YAML por gerar_seed_corpus.py."]
    for licao in sorted(licoes, key=lambda item: item["codigo"]):
        _validar_licao(licao, rascunho=False)
        codigo = licao["codigo"]
        if codigo in codigos:
            raise ErroCorpus(f"codigo repetido: {codigo}")
        codigos.add(codigo)
        blocos.append(_sql_licao(licao, versao_corpus))
    return "\n\n".join(blocos) + "\n"


def _escrever_sql(saida, sql):
    dados = sql.encode("utf-8")
    if saida is None:
        sys.stdout.buffer.write(dados)
    else:
        try:
            with saida.open("xb") as destino:
                destino.write(dados)
        except FileExistsError:
            if saida.read_bytes() != dados:
                raise ErroCorpus(f"{saida}: o arquivo já existe com conteúdo diferente")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--corpus", type=Path, default=Path(__file__).resolve().with_name("corpus"))
    parser.add_argument("--corpus-anterior", type=Path)
    parser.add_argument("--licao", action="append", default=[])
    parser.add_argument("--validar-rascunhos", action="store_true")
    parser.add_argument("--versao-corpus")
    parser.add_argument("--saida", type=Path)
    args = parser.parse_args()
    if args.validar_rascunhos and (args.versao_corpus or args.saida):
        parser.error("--validar-rascunhos apenas valida, sem emissão de SQL")
    if not args.validar_rascunhos and not args.versao_corpus:
        parser.error("--versao-corpus é obrigatória para gerar SQL")
    try:
        licoes = validar_corpus(
            args.corpus, rascunhos=args.validar_rascunhos, codigos=args.licao, anterior=args.corpus_anterior
        )
        if args.validar_rascunhos:
            print(f"{len(licoes)} lição(ões) validada(s) como rascunho. Nenhum SQL foi gerado.")
        else:
            _escrever_sql(args.saida, gerar_sql(licoes, args.versao_corpus))
    except (ErroCorpus, OSError) as erro:
        print(f"Corpus inválido: {erro}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
