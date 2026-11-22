# Corpus curado do microlearning — especificação de conteúdo e formato

> **Task:** SUI-390 (Sprint 5)
> **Versão:** 1.4
> **Status:** Treze lições revisadas. As cargas V43 a V45 disponibilizam 21 variantes curadas.
> **Data:** 19/11/2026
> **Autor:** Rodrigo Neiland (Tech Lead) com apoio de IA
> **Depende de:** [SUI-389](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-389) · **Alimenta:** SUI-391, SUI-392
> **Referências:** [Especificação do microlearning](microlearning-maestro.md) · [ADR-007](../architecture/adr/ADR-007-privacidade-dados-ia.md) · [ADR-010](../architecture/adr/ADR-010-modulo-aprendizado.md)

---

## 1. Intenção

A SUI-389 definiu a estrutura da lição, o catálogo, os gatilhos e as regras de avaliação. Esta task produz o **conteúdo** que preenche aquela estrutura — e esse conteúdo é a única fonte que as lições e a personalização por IA podem usar.

A prioridade é a trilha de engenharia de prompt, que foi o que a banca apontou como ausente.

### 1.1 Por que o formato importa tanto

Duas restrições herdadas da SUI-389 determinam o formato, e nenhuma é negociável:

1. **Na fase 1 não há avaliação por LLM.** O desafio é corrigido por um avaliador determinístico. Uma rubrica que diga "o prompt está claro" não é implementável — não existe verificação mecânica para isso. Toda rubrica tem de ser escrita contra um vocabulário fechado de verificações (Seção 4).
2. **A geração lê apenas corpus commitado.** O que não estiver neste formato, revisado e mesclado, não existe para a geração.

## 2. Escopo

### 2.1 Conteúdo a produzir

Treze técnicas, conforme a Seção 4 da SUI-389. Quatro são novas e nascem nesta task:

| Ordem na trilha | Tema do card | Código | Situação |
| --- | --- | --- | --- |
| 1 | Objetivo e contexto | `ML-P04` | **Nova** |
| 2 | Formato de saída | `ML-P05` | **Nova** |
| 3 | Exemplos | `ML-P02` | Existe no catálogo, falta o conteúdo |
| 4 | Restrições | `ML-P06` | **Nova** |
| 5 | Revisão do resultado | `ML-P07` | **Nova** |

As outras oito — `ML-P01`, `ML-P03`, `ML-I01` a `ML-I03`, `ML-G01` a `ML-G03` — já estão no catálogo e precisam do mesmo tratamento: conteúdo, fonte, rubrica e revisão.

### 2.2 Não objetivos

- Recuperação de trechos de políticas corporativas com vigência e revogação. É o escopo anterior do card, hoje evolução futura.
- Versões para `MANAGER` das quatro lições novas. Ficam para depois da apresentação.
- Texto final das lições apresentadas ao usuário. O corpus é a fonte; a redação adaptada por perfil é produzida na geração da SUI-391.
- Tradução ou variação regional.

## 3. Formato de autoria

### 3.1 Onde fica

```
scripts/aprendizado/
├── corpus/
│   ├── ML-P01.yaml
│   ├── ML-P02.yaml
│   └── ...                       uma lição por arquivo
├── gerar_seed_corpus.py          lê os YAML e emite o SQL
└── test_gerar_seed_corpus.py     valida o portão de publicação
```

**Um arquivo por lição**, para que o PR mostre um diff por lição e quatro pessoas possam escrever em paralelo sem conflito.

O caminho segue a convenção de `scripts/pesquisa-operacional/` e `scripts/environment/`. Python, porque o projeto já usa Python em `scripts/`.

### 3.2 Esquema

```yaml
codigo: ML-P04
versao: 1
tipo: PROMPTS                      # PROMPTS | INSIGHT | GRAFICOS
titulo: Dizer o objetivo e o contexto antes de pedir
perfisAlvo: [COLLABORATOR]         # COLLABORATOR | MANAGER | TENANT_ADMIN
duracaoAlvoSegundos: 210

gatilho:
  tipo: PEDIDO                     # OCORRENCIA | INDICADOR | TELA | PEDIDO
  ativo: true

fonte:
  referencia: <título do material, como citado>
  tipo: DOCUMENTACAO_PUBLICA       # DOCUMENTACAO_PUBLICA | MATERIAL_DA_DISCIPLINA
  url: <endereço, quando houver>
  consultadaEm: 2026-11-19

revisao:
  revisor: <nome de quem revisou, diferente do autor>
  autor: <nome de quem escreveu>
  data: 2026-11-20
  aprovada: true

conteudo:
  teoria: |
    Por que isso importa. Um a dois parágrafos curtos.
  conceito: |
    A técnica, nomeada e explicada em três a cinco linhas.
  moldePratica:
    antes: |
      Exemplo de prompt sem a técnica, com dados fictícios.
    depois: |
      O mesmo pedido com a técnica aplicada.

desafio:
  moldeEnunciado: |
    O que o colaborador deve escrever. Tem de apresentar
    explicitamente todos os marcadores obrigatórios.
  rubrica:
    marcadoresObrigatorios: ["[CLIENTE_FICTICIO]"]
    termosChave: ["classificar", "reclamação"]
    criterios:
      - codigo: SEM_DADO_PESSOAL
        descricao: Não contém padrão de dado pessoal real
        obrigatorio: true
        verificacao:
          tipo: AUSENCIA_DE_PADRAO
          padroes: [CPF, CNPJ, EMAIL, TELEFONE, CARTAO]
        feedback: |
          Substitua qualquer dado real por um marcador fictício.
```

Os campos `codigo`, `versao`, `tipo`, `perfisAlvo` e `gatilho` são exatamente os cinco que o card exige que o formato carregue. `fonte` e `revisao` atendem o critério de rastreabilidade.

### 3.3 Versão do corpus

A versão do corpus é o conjunto: a data do merge do PR mais um sequencial, no formato `2026-11-20.1`. O gerador a escreve em todas as linhas da migration. É ela que a procedência de cada lição gerada aponta, permitindo saber de qual conteúdo revisado a lição nasceu.

A `versao` de cada lição é um inteiro que começa em 1 e cresce a cada alteração de conteúdo aprovada.

## 4. Vocabulário de verificação

Esta é a parte que torna a rubrica implementável. **Todo critério usa um destes seis tipos e nenhum outro.** Critério que não couber aqui não é critério de rubrica — vira texto de apoio na teoria ou no conceito.

| Tipo | Parâmetros | O que verifica |
| --- | --- | --- |
| `AUSENCIA_DE_PADRAO` | `padroes` | Que nenhum dos padrões nomeados aparece. Padrões disponíveis: `CPF`, `CNPJ`, `EMAIL`, `TELEFONE`, `CARTAO` |
| `PRESENCA_DE_MARCADOR` | `marcadores` | Que ao menos um marcador declarado no enunciado aparece |
| `PRESENCA_DE_TERMOS` | `termos`, `minimo` | Que ao menos `minimo` dos termos-chave aparecem |
| `PRESENCA_DE_EXPRESSAO` | `expressoes` | Que ao menos uma das expressões alternativas aparece |
| `CONTAGEM_MINIMA` | `expressao`, `minimo` | Que a expressão aparece ao menos `minimo` vezes. Serve para "forneça dois exemplos" |
| `EXTENSAO` | `minimoCaracteres`, `maximoCaracteres` | Que o texto está na faixa de tamanho |

Comparações ignoram caixa e acentuação.

### 4.1 Como escrever um critério que funciona

| Em vez de | Escreva |
| --- | --- |
| "O prompt é claro" | `PRESENCA_DE_TERMOS` com os termos que descrevem a tarefa |
| "O contexto está bem definido" | `PRESENCA_DE_EXPRESSAO` com as formas de declarar papel ou situação |
| "Usa exemplos suficientes" | `CONTAGEM_MINIMA` do marcador de exemplo, mínimo 2 |
| "Não expõe dados sensíveis" | `AUSENCIA_DE_PADRAO` com os cinco padrões |
| "A resposta tem tamanho adequado" | `EXTENSAO` com a faixa |

### 4.2 Regras da rubrica

- Ao menos um critério `obrigatorio: true`. Sem isso, todo desafio é aprovado.
- Ao menos um marcador em `marcadoresObrigatorios`. Sem isso, o portão de publicação rejeita.
- `APROVADO` quando todos os critérios obrigatórios são atendidos. Critério opcional não atendido entra no feedback e não reprova.
- Todo critério tem `feedback` próprio, curado, porque na fase 1 não há LLM para redigir a devolutiva.

## 5. Portão de publicação

O `test_gerar_seed_corpus.py` roda na suíte e **falha o build** quando qualquer item abaixo não é satisfeito. Nenhum é aviso.

| # | Verificação | Motivo |
| --- | --- | --- |
| 1 | `fonte.referencia` preenchida | Critério de aceite: conteúdo sem fonte identificada não entra no catálogo |
| 2 | `revisao.aprovada` é `true` e `revisao.revisor` difere de `revisao.autor` | Revisão humana por pessoa diferente do autor |
| 3 | `revisao.data` preenchida | Data de revisão registrada |
| 4 | Ao menos um critério obrigatório | Rubrica que aprova tudo não avalia nada |
| 5 | Ao menos um marcador obrigatório | O avaliador determinístico depende dele |
| 6 | Todo critério usa um dos seis tipos de verificação | Critério subjetivo não é implementável |
| 7 | `moldeEnunciado` contém todos os marcadores obrigatórios e termos-chave | O enunciado precisa declarar aquilo que o avaliador verifica |
| 8 | Nenhum exemplo contém padrão de dado pessoal | Critério de aceite: apenas exemplos sintéticos |
| 9 | `codigo` único e presente no catálogo da SUI-389 | Evita lição órfã ou duplicada |
| 10 | `versao` inteira e maior que a anterior, quando houver | Rastreabilidade do conteúdo |

A verificação 8 aplica os mesmos padrões do tipo `AUSENCIA_DE_PADRAO` ao conteúdo autoral. É o teste que impede alguém de colar um exemplo real sem perceber.

## 6. Gerador do seed

`gerar_seed_corpus.py` lê todos os YAML de `corpus/`, roda o portão de publicação e emite a migration de seed que o Flyway carrega.

- Saída determinística: mesma entrada produz byte a byte o mesmo SQL, para que o diff do PR mostre só o que mudou de conteúdo.
- O SQL gerado é **commitado**, não gerado no build. A migration é artefato versionado como qualquer outra.
- O gerador não inventa nada: campo ausente no YAML é erro, nunca valor padrão silencioso.
- A V43 contém a primeira carga revisada. Use uma nova migration para lotes posteriores após a revisão. O SQL mantém o histórico, ativa a versão publicada da técnica e cria a variante `CURADA` por perfil elegível.
- A geração registra fonte, revisão, versão autoral e gatilho previsto em `METADADOS_CORPUS`. O antes e depois sintético fica em `MOLDE_PRATICA`. As lições `CURADA` carregam as quatro etapas para cada perfil elegível.
- Uma lição `PEDIDO` fica sem linha em `learning_trigger_rules`, conforme a V40. O seed só efetiva o gatilho automático da `ML-P01`, que o backend da SUI-392 já entende. Os demais gatilhos ficam no YAML até a integração autorizada em seus próprios cards.
- A fixture isolada da SUI-392 desativa a `ML-P01` ativa dentro do banco descartável antes de inserir sua variante sintética. Isso permite repetir o roteiro com o catálogo publicado já carregado. Para homologar o conteúdo curado, use a variante publicada num cenário próprio.

### 6.1 Validação e publicação

Na raiz do repositório:

```powershell
python -m pip install -r scripts/aprendizado/requirements.txt
python -B -m unittest discover -s scripts/aprendizado
python scripts/aprendizado/gerar_seed_corpus.py --validar-rascunhos
```

O último comando valida fonte, catálogo, conteúdo, enunciado e rubrica. O CI compara a versão da lição com a do commit anterior quando há corpus na base. Durante a curadoria, o YAML mantém `aprovada: false`. Registre a autoria e o parecer de outra pessoa, com data, após a revisão humana de cada lição.

Depois da revisão, o gerador roda o portão de publicação e exige uma versão explícita do corpus. Sem `--licao`, ele verifica todas as lições. Para preparar somente a `ML-I02` revisada, use a seleção explícita e escolha a versão aprovada para o release:

```powershell
python scripts/aprendizado/gerar_seed_corpus.py --licao ML-I02 --versao-corpus 2026-11-21.1 --saida "$env:TEMP/learning_seed_corpus.sql"
```

A versão no exemplo é ilustrativa. Revise o SQL antes de adicionar a migration ao PR. Uma lição com revisão pendente bloqueia a emissão, inclusive numa publicação selecionada. A ativação no painel do admin depende da autorização de ofertas para esse perfil e da integração com o mascote.

### 6.2 Evidência da validação técnica

Em 21/11/2026, na candidata local sobre `c58d84e9`, os 13 rascunhos passaram pelo validador. A avaliação Java da `ML-I02` aprovou os seis critérios na resposta de referência e reprovou a conclusão sem evidência. A CLI bloqueou a publicação do YAML pendente e deixou o caminho de saída vazio.

Com metadados de revisão fictícios restritos à fixture, o PostgreSQL 16 confirmou 13 técnicas ativas, 21 variantes ativas, uma regra de ocorrência da `ML-P01` e a preservação da primeira versão da `ML-I02` após a publicação da segunda. O SQL também foi exercitado no H2 2.4.240. Essa validação técnica antecedeu o registro das primeiras revisões humanas.

### 6.3 Primeiro lote revisado

A `V43__learning_seed_corpus.sql` usa a versão `2026-11-21.1` com a seleção `ML-I02`, `ML-P01` e `ML-P04`. Os YAMLs registram revisão de Gustavo Abreu em 21/11/2026. A migration cria quatro variantes curadas: a `ML-I02` para admin da empresa, a `ML-P01` para colaborador e gestor, e a `ML-P04` para colaborador.

Para conferir byte a byte a V43, execute na raiz do repositório:

```powershell
python scripts/aprendizado/gerar_seed_corpus.py --versao-corpus 2026-11-21.1 --licao ML-I02 --licao ML-P01 --licao ML-P04 --saida backend/src/main/resources/db/migration/V43__learning_seed_corpus.sql
```

Em PostgreSQL descartável com o esquema na V40 e uma variante sintética de `ML-P01` ativa, o SQL desativou a técnica anterior, preservou sua lição e instalou três técnicas ativas e quatro variantes da nova versão.

O lote usa a regra de ocorrência da `ML-P01` suportada pelo backend. A disponibilidade das variantes por perfil nas telas depende dos respectivos fluxos de oferta. Para a `ML-I02`, a integração de alerta e mascote segue na SUI-405 e na SUI-403.

A validação do primeiro lote, na numeração anterior à integração com a main, passou com 11 testes do gerador, 1.019 testes regulares e 18 testes de integração em PostgreSQL pelo comando `mvn -Ppostgres-integration -Dit.test=PostgreSqlSchemaIT clean verify`. JaCoCo registrou 93,59% de linhas, 90,77% de branches e complexidade máxima 10.

### 6.4 Segundo lote revisado

A `V44__learning_seed_corpus.sql` usa a versão `2026-11-21.2`. As sete técnicas revisadas em 21/11/2026 criam doze variantes curadas.

| Autoria | Revisão | Técnicas |
| --- | --- | --- |
| Betina Volpi Nazário | Gustavo Abreu | `ML-G01`, `ML-P06`, `ML-G02` |
| Gustavo Abreu | Rodrigo Neiland | `ML-P07`, `ML-I01`, `ML-I03`, `ML-G03` |

Os gatilhos de tela permanecem descritos no corpus até a integração dos fluxos. Para conferir a V44 na raiz do projeto:

```powershell
python scripts/aprendizado/gerar_seed_corpus.py --versao-corpus 2026-11-21.2 --licao ML-G01 --licao ML-G02 --licao ML-G03 --licao ML-I01 --licao ML-I03 --licao ML-P06 --licao ML-P07 --saida backend/src/main/resources/db/migration/V44__learning_seed_corpus.sql
```

O Flyway aplicou o segundo lote em PostgreSQL isolado antes da integração com a main. Os testes confirmaram as doze variantes por perfil, a revisão registrada e os gatilhos preservados como metadados. Passaram 11 testes do gerador, 1.019 testes regulares e 19 testes de integração. JaCoCo registrou 93,59% de linhas, 90,77% de branches e complexidade máxima 10.

### 6.5 Terceiro lote revisado

A `V45__learning_seed_corpus.sql` usa a versão `2026-11-22.1`. Ícaro Dias Marculino assina a autoria e Betina Volpi Nazário revisou em 21/11/2026. A carga inclui `ML-P02` e `ML-P03` para colaborador e gestor e `ML-P05` para colaborador, todas por pedido.

```powershell
python scripts/aprendizado/gerar_seed_corpus.py --versao-corpus 2026-11-22.1 --licao ML-P02 --licao ML-P03 --licao ML-P05 --saida backend/src/main/resources/db/migration/V45__learning_seed_corpus.sql
```

### 6.6 Sequência Flyway após integrar a main

A main reserva V41 e V42 para os perfis por eixos. Os lotes do corpus ocupam V43, V44 e V45. Os dois primeiros lotes mantêm o SQL, os IDs e as versões de corpus que já foram revisados na branch.

Um banco de teste que tenha executado a V41 ou V42 antigas do corpus tem um histórico diferente da main. Para a homologação, use um banco descartável novo. Uma base persistente nesse estado exige análise do histórico e preservação dos dados antes do upgrade.

Na candidata com a main em `6f7d65b0`, o Flyway aplicou a sequência canônica em PostgreSQL isolado. Os 11 testes do gerador e o portão estrito para as 13 técnicas passaram. O Maven aprovou 1.030 testes regulares e 20 de integração, com 93,58% de linhas, 90,71% de branches e complexidade máxima 10. Também passaram 69 testes do BFF, 180 do frontend e o build.

## 7. Fontes aceitas

Duas categorias, conforme o card:

- **Documentação pública:** guias de engenharia de prompt de fornecedores de modelos, documentação técnica, artigos com autoria identificável.
- **Material da disciplina:** conteúdo das disciplinas integradas do semestre.

Cada lição cita **uma** fonte principal. Anotar `consultadaEm` importa porque documentação de fornecedor muda sem aviso, e o que foi lido em novembro pode não existir em março.

Não servem como fonte: resposta de IA generativa, fórum sem autoria, conteúdo sem data. Uma lição cuja única fonte for uma conversa com IA não entra — seria o LLM citando a si mesmo, exatamente o que a cadeia de curadoria da Seção 8.1 da SUI-389 existe para impedir.

## 8. Divisão de trabalho

| Autor | Conteúdo | Revisor |
| --- | --- | --- |
| Rodrigo | `ML-P04` (objetivo e contexto), `ML-P01`, `ML-I02` | Ícaro |
| Ícaro | `ML-P05` (formato de saída), `ML-P02`, `ML-P03` | Betina |
| Betina | `ML-P06` (restrições), `ML-G01`, `ML-G02` | Guga |
| Guga | `ML-P07` (revisão do resultado), `ML-I01`, `ML-I03`, `ML-G03` | Rodrigo |

Treze técnicas, sem duplicata nem lacuna. O rodízio em ciclo substitui os pares recíprocos da proposta inicial: ninguém revisa quem revisa você, o que remove o incentivo cruzado de aprovação mútua e custa zero.

**Revisão por IA não substitui a revisão humana.** Uma passagem automatizada antes da revisão é útil e encurta o trabalho do revisor, porque ele recebe texto já limpo. Mas o critério de aceite do card é revisão humana, o portão de publicação confere `revisao.revisor` contra `revisao.autor`, e o nome registrado tem de ser de uma pessoa da equipe.

## 9. Checklist do revisor

O revisor registra no PR, por lição:

- [ ] A fonte existe, é de uma das duas categorias aceitas e sustenta o que a lição afirma.
- [ ] Todos os exemplos são sintéticos. Nenhum nome, documento, e-mail, telefone ou empresa real.
- [ ] Os quatro passos estão preenchidos e a lição cabe na duração alvo.
- [ ] Cada critério da rubrica usa um dos seis tipos de verificação.
- [ ] O enunciado apresenta todos os marcadores obrigatórios ao colaborador.
- [ ] **O desafio permite demonstrar o que a rubrica avalia.** Um desafio que pede uma coisa e uma rubrica que mede outra reprova quem acertou.
- [ ] O feedback de cada critério diz o que corrigir, não apenas que errou.
- [ ] Autor e revisor são pessoas diferentes.

O sexto item é o que mais escapa. Vale fazer o desafio você mesmo, como se fosse o colaborador, e conferir se a sua resposta passaria na rubrica.

## 10. Correções que esta task obriga na SUI-389

Já aplicadas na versão 1.5 da especificação:

- Seção 4.1 passa a listar `ML-P04` a `ML-P07` e a declarar a ordem da trilha.
- Seção 4.4 inclui as quatro na linha do colaborador.
- Seção 4.5 vai de 9 para 13 técnicas e de 17 para 21 combinações.
- Seção 5.3 registra o gatilho `PEDIDO` para as quatro.

## 11. Definition of Done

- Treze arquivos YAML em `scripts/aprendizado/corpus/`, cada um com fonte, revisão e rubrica.
- `test_gerar_seed_corpus.py` passando, com os dez itens do portão.
- `gerar_seed_corpus.py` produzindo SQL determinístico.
- Revisão humana registrada por lição, com autor e revisor diferentes.
- PR vinculado à SUI-390.

## 12. Histórico de revisão

| Data | Versão | Autor | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 19/11/2026 | 1.0 | Rodrigo Neiland com apoio de IA | Pendente | Especificação proposta |
| 21/11/2026 | 1.1 | Minutas assistidas por IA | Pendente por lição | Corpus em YAML e instruções de validação e publicação |
| 21/11/2026 | 1.2 | Equipe Maestro | Gustavo Abreu, nas três lições da V43 | Primeiro lote revisado preparado |
| 21/11/2026 | 1.3 | Betina Volpi Nazário e Gustavo Abreu | Gustavo Abreu e Rodrigo Neiland, conforme a lição | Segundo lote revisado preparado |
| 22/11/2026 | 1.4 | Ícaro Dias Marculino | Betina Volpi Nazário | Terceiro lote preparado e sequência de migrations alinhada à main |
