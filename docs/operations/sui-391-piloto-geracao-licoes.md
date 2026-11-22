# SUI-391 — Geração prévia para a demonstração

O piloto adapta prática e desafio a partir da lição global curada, preserva teoria e conceito e aplica uma verificação determinística antes de publicar. A rubrica é a da técnica ativa. A checagem confirma requisitos mecânicos e padrões de privacidade da rubrica. A fidelidade pedagógica completa de um exemplo exige leitura humana. A aprovação automática vale para o recorte acordado em 22/11/2026.

| Técnica | Perfil genérico | Cena prevista |
| --- | --- | --- |
| ML-P01 | COLLABORATOR | Prática e desafio de prompt |
| ML-G01 | MANAGER | Interpretação de indicador inconclusivo |
| ML-I02 | TENANT_ADMIN | Leitura de alerta de orçamento |

O catálogo aprovado na SUI-390 contém 21 lições curadas. As outras 18 combinações continuam com a versão curada. A integração das jornadas de gestor e administrador segue nos cards próprios.

## Execução controlada

1. Aplique o Flyway ao banco isolado e confira a técnica ativa, a fonte `CURADA` de cada par, a conta técnica inativa e a autorização `MAESTRO/T13/M20`. Use um JWT de administrador da plataforma para o comando do [contrato da API](../api/aprendizado.md).
2. Antes de chamar o provedor, confirme saldo no projeto da chave e configure o segredo por variável de ambiente. Em uma execução com limite de três chamadas externas, configure `OPENAI_MAX_ATTEMPTS=1` na instância de homologação. A produção continua com os limites vigentes.
3. Envie um par por requisição e registre o horário UTC e o `X-Trace-Id` de cada resposta. A versão publicável usa `technique_id` e `corpus_version` da fonte. Repetir um par publicado devolve `JA_PUBLICADA`. Registre erro ou bloqueio sem trocar o conteúdo curado por uma variante inventada.
4. Use a janela entre o início e o fim de cada requisição para conferir os metadados do ator técnico. A linha de consumo usa o identificador externo quando disponível. A variante usa o trace da requisição do Maestro. Esses identificadores têm origens distintas.

```sql
SELECT t.code, l.role, l.corpus_version, l.model, l.trace_id, l.generated_at
FROM learning_lessons l
JOIN learning_techniques t ON t.technique_id = l.technique_id AND t.corpus_version = l.corpus_version
WHERE l.origin = 'GERADA'
ORDER BY l.generated_at;

SELECT occurred_at, company_id, model, input_tokens, output_tokens, cost_usd, status, external_request_id
FROM ai_gateway_usage_metadata
WHERE company_id = 'MAESTRO' AND user_id = 'MAESTRO-APRENDIZADO'
ORDER BY occurred_at DESC;
```

No registro da apresentação, inclua SHA, ambiente, versão do corpus, procedência observada e estado por par. Guarde a chave e o conteúdo da requisição fora das evidências.

## Consumo observado na homologação

| Execução | Chamadas | Tokens de entrada | Tokens de saída | Estimativa pelo consumo observado |
| --- | ---: | ---: | ---: | ---: |
| Primeira rodada | 3 | 1.463 | 913 | US$ 0,00076725 |
| Rodada em modo JSON | 3 | 1.463 | 866 | US$ 0,00073905 |
| **Total** | **6** | **2.926** | **1.779** | **US$ 0,00150630** |

O total medido foi **4.705 tokens**. A estimativa multiplica os tokens registrados pelos preços do catálogo V46 em USD por mil tokens (0,00015 de entrada e 0,00060 de saída). O gateway deixou `cost_usd` nulo em todas as chamadas. O valor faturado permanece sem comprovação e depende de um extrato do provedor que identifique essa execução. [Contrato do gateway](../api/gateway-ia.md)

Para a fase 2, o exemplo de planejamento de quatro semanas usa até duas ofertas por pessoa por semana e calcula o custo a partir do volume projetado. O teto mensal por empresa segue pendente e depende de contabilidade e bloqueio em runtime.

## Homologação real de 22/11/2026

PostgreSQL 16 descartável, backend local em `dev,homologacao`, Java 25 e Flyway até V46. A execução usou a base `a644190b` com as alterações locais do piloto e uma tentativa externa por par. O gateway registrou os três consumos no tenant `MAESTRO` com o modelo retornado `gpt-4o-mini-2024-07-18`.

| Lição | Horário UTC do consumo | Entrada | Saída | Trace no Maestro | Publicação |
| --- | --- | ---: | ---: | --- | --- |
| ML-P01 | 14:33:34 | 437 | 237 | `24df809d-2a6e-4551-a694-59f06c887e21` | `RESPOSTA_INVALIDA` |
| ML-G01 | 14:33:39 | 474 | 336 | `98105aac-8ebf-4b34-8399-b910a4639a7b` | `RESPOSTA_INVALIDA` |
| ML-I02 | 14:33:45 | 552 | 340 | `5b6ae500-2d58-440c-a294-3fdadfe7098a` | `RESPOSTA_INVALIDA` |

As três chamadas foram concluídas no provedor, com 1.463 tokens de entrada e 913 de saída. A verificação de estrutura barrou a publicação dos três retornos. O banco manteve as lições curadas. O gateway registrou o custo como nulo em cada chamada.

### Repetição com modo JSON

A segunda rodada usou `text.format.type=json_object` no mesmo gateway. O Maestro continuou exigindo quatro campos de texto e a conformidade com a fonte. O restante das chamadas do gateway manteve o formato padrão. [Modo JSON na Responses API](https://developers.openai.com/api/docs/guides/structured-outputs#json-mode)

| Lição | Horário UTC do consumo | Entrada | Saída | Trace no Maestro | Resultado |
| --- | --- | ---: | ---: | --- | --- |
| ML-P01 | 14:42:49 | 437 | 233 | `eef10243-d87d-446a-ac0d-fc32ee910387` | `PUBLICADA` em `2026-11-21.1` |
| ML-G01 | 14:42:53 | 474 | 297 | `98a30da9-a723-4f6a-b9f6-b1c6f3ae7fce` | `RESPOSTA_INVALIDA`, versão curada `2026-11-21.2` |
| ML-I02 | 14:42:59 | 552 | 336 | `2d4223de-a389-40b9-b54c-efe446f2a1bc` | `PUBLICADA` em `2026-11-21.1` |

As três chamadas do segundo lote foram concluídas no provedor, com 1.463 tokens de entrada e 866 de saída. As duas variantes publicadas contêm procedência real e foram restauradas em outro banco descartável. Reaplicar a exportação inseriu zero linhas. O gateway manteve `cost_usd` nulo. Os dois lotes somaram 4.705 tokens. A cena de gestor tem a versão curada disponível.

## Preparação da demonstração de 24/11

Aplique a [exportação versionada](../../scripts/environment/seed-variantes-aprendizado-demo.sql) ao PostgreSQL isolado após o Flyway concluir a V46. O roteiro usa as variantes já publicadas, com o corpus ativo `2026-11-21.1` para ML-P01 e ML-I02. A preparação consiste em carregar esse SQL no banco da demo, com **zero chamadas adicionais** ao provedor.

```sh
psql -v ON_ERROR_STOP=1 -f scripts/environment/seed-variantes-aprendizado-demo.sql
```

O script preserva os quatro blocos, o modelo, o trace e o horário de geração da exportação. A reaplicação aceita as mesmas variantes e trata as diferenças de quebra de linha da prática entre o SQL original e o versionado. Se o corpus esperado estiver ausente ou inativo, ou se outra variante já ocupar o mesmo par e versão, o script aborta a transação.

No PostgreSQL 16.14 com V46, a primeira aplicação inseriu duas variantes. A reaplicação e a execução sobre um banco que já havia recebido a exportação antiga inseriram zero linhas. Os 21 registros curados permaneceram intactos. Os testes com corpus inativo e com uma prática diferente no mesmo par falharam com rollback integral.

Na jornada de colaborador, o repositório prioriza `GERADA` quando ela corresponde à técnica ativa, ao papel e à rubrica. Uma oferta existente continua vinculada à lição original. Para demonstrar ML-P01, use uma conta sintética que ainda possa receber uma nova oferta da técnica. No SHA `5d58cfb8`, a jornada disponível atende colaborador e lições de prompt. ML-I02 pode ser mostrada pelo texto publicado e sua procedência. A exibição na jornada administrativa depende da SUI-405.

A homologação com o JAR da candidata e PostgreSQL 16 confirmou a seleção com os dados reais da exportação. Uma conta sintética pediu ML-P01 e recebeu HTTP 200 na leitura da nova oferta, com `origem=GERADA` e o identificador da variante exportada. Uma segunda conta sintética leu a oferta já iniciada e recebeu `origem=CURADA`. O teste registrou zero linhas de consumo do gateway.

### Leitura pedagógica para o telão

| Lição | Leitura assistida | Orientação para a demo |
| --- | --- | --- |
| ML-P01 | Os quatro blocos coincidem com a curada após retirar espaços nas bordas. O exercício preserva minimização, risco de reidentificação e uso de dados fictícios. | Mostre a origem gerada e a trilha de validação. Use a palavra literal `resumir` ao responder ao desafio. |
| ML-I02 | Só mudou a frase do exemplo negativo. O cenário de 92% crítico e a distinção entre evidência, hipótese e verificação permanecem coerentes. O enunciado cita `[ORCAMENTO_FICTICIO]`, que a rubrica exige na resposta. | Ao apresentar o desafio, oriente a copiar o marcador para a linha de evidência. |

Exemplo de resposta para ML-P01.

> Sua tarefa é resumir a solicitação de [CLIENTE_FICTICIO] em duas frases, usando somente dados fictícios.

Exemplo de resposta para ML-I02.

```text
Evidência — [ORCAMENTO_FICTICIO] atingiu 92% (crítico).
Hipótese — aumento do volume.
Verificação — comparar o volume de chamadas em competências equivalentes na tela de Métricas.
```

**Aceite humano para o telão**

| Variante exportada | Decisão | Revisores | Data do registro |
| --- | --- | --- | --- |
| ML-P01 · Colaborador | Aprovada | Rodrigo Neiland e Ícaro Dias Marculino | 22/11/2026 |
| ML-I02 · Admin da empresa | Pendente | — | — |

## Verificação técnica da candidata local

Base Git `a644190b`, branch `SUI277-SUI391`, Java 25 e Windows. A rodada `mvn clean verify -Ppostgresql-schema` aprovou 22 testes de schema no PostgreSQL 16 isolado. A V46 também foi verificada com o catálogo vazio e com T13/M20 já cadastrados. Os testes de atualização de H2 V31 e V32 usam bancos temporários em arquivo para exercitar a reabertura do banco entre as etapas do Flyway.

Depois de reforçar os testes de contrato, troca de versão e preservação da primeira publicação, o `mvn clean verify` padrão concluiu **1.075 testes** sem falhas. O JaCoCo mediu **93,64%** de linhas (7.599/8.115) e **90,86%** de branches (3.180/3.500). A complexidade máxima foi **10** por método ou construtor no backend e **9** no módulo de aprendizado. Os gates do Maven passaram. A referência local anterior era de 90,71% de branches. O comparativo do Jenkins depende do build do SHA do PR.

