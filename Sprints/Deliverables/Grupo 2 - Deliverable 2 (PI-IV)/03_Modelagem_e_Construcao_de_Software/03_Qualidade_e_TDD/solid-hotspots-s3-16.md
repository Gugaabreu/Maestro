# S3.16 — Investigação SOLID dos hotspots de complexidade

## Critério de análise

O treemap do JaCoCo foi usado como mecanismo de triagem, não como prova de
violação arquitetural. A classificação abaixo considera motivos de mudança,
coesão, contratos consumidos, direção das dependências e efeitos observáveis.
Complexidade acumulada alta é aceitável quando permanece distribuída em métodos
pequenos e dentro de uma única responsabilidade claramente delimitada.

Baseline informado pela task:

| Classe | Complexidade acumulada | Métodos | Maior método |
|---|---:|---:|---:|
| `EscopoEmpresaJwtService` | 89 | 25 | 10 |
| `OpenAiResponsesAdapter` | 83 | 30 | 8 |
| `PoliticasIaJdbcService` | 72 | 22 | 8 |
| `FluxoImportacaoService` | 70 | 29 | 7 |
| `CsvMvpParser` | 69 | 28 | 9 |

## Matriz SOLID

Legenda: **confirmada** exige correção ou dívida rastreada; **não confirmada**
significa que o código observado respeita o princípio; **dívida aceita** possui
evidência, mas excede o escopo seguro desta task.

| Classe | SRP | OCP | LSP | ISP | DIP | Evidência e decisão |
|---|---|---|---|---|---|---|
| `EscopoEmpresaJwtService` | Dívida aceita | Dívida aceita | Não confirmada | Confirmada — dívida aceita | Não confirmada | A implementação reúne leitura do JWT, decisões para vários recursos, vínculo gerencial e auditoria. A interface `EscopoEmpresaUseCase` oferece oito operações, enquanto cada consumidor utiliza apenas um subconjunto. Acesso permanece fail-closed e depende de portas para usuários, gerência e auditoria. A divisão transversal dos contratos de autorização foi registrada em `SOLID-FU-01` porque altera mais de dez consumidores e exige regressão completa de RBAC/cross-tenant. |
| `OpenAiResponsesAdapter` | Confirmada — corrigida | Não confirmada | Não confirmada | Não confirmada | Não confirmada | A classe mudava tanto por transporte HTTP quanto por mudanças no payload e na classificação de erros do fornecedor. Transporte permaneceu no adapter; tradução de respostas foi movida para `RespostaOpenAiMapper` e classificação HTTP para `ErroOpenAiMapper`. O port `ProvedorIa`, os construtores testáveis e o contrato de domínio foram preservados. |
| `PoliticasIaJdbcService` | Dívida aceita | Dívida aceita | Não confirmada | Não confirmada | Não confirmada | O mesmo adapter persiste políticas e avalia solicitações, implementando dois ports estreitos. Novos tipos de regra alteram validação e avaliação. A separação entre repositório e estratégia de regras foi registrada em `SOLID-FU-02`; exige migrations, testes JDBC e compatibilidade de alertas, ultrapassando o risco aceito nesta task. |
| `FluxoImportacaoService` | Confirmada — corrigida | Não confirmada | Não confirmada | Não confirmada | Não confirmada | A orquestração também implementava deduplicação, lineage de versões e resolução de corrida. Essas regras foram extraídas para `ControleIdempotenciaImportacao`; o serviço continua responsável pelo workflow transacional e depende de ports de parser, repositório, registro e histórico. |
| `CsvMvpParser` | Não confirmada | Dívida aceita | Não confirmada | Não confirmada | Não confirmada | Parsing RFC-like, validação estrutural e conversão pertencem ao mesmo contrato de entrada CSV v1. A dependência de validação de consumo é uma porta estreita. O `switch` de tipos exige mudança ao criar um novo tipo primitivo, mas os 17 contratos do MVP são fechados e versionados; a extensão é dívida de baixa prioridade, sem justificativa para criar estratégias agora. |

## Refatorações selecionadas

### Integração OpenAI

Responsabilidades finais:

- `OpenAiResponsesAdapter`: autenticação da chamada, construção e execução HTTP,
  resiliência e telemetria;
- `RespostaOpenAiMapper`: tradução dos payloads `completed`, `incomplete`,
  `failed` e `cancelled` para o domínio;
- `ErroOpenAiMapper`: classificação segura de status HTTP, códigos externos e
  `x-request-id`.

O recorte acompanha motivos de mudança reais. Não foram criadas classes genéricas
ou métodos que apenas escondam condicionais.

### Importação e idempotência

Responsabilidades finais:

- `FluxoImportacaoService`: orquestra análise, preview, confirmação,
  cancelamento e histórico dentro das transações existentes;
- `ControleIdempotenciaImportacao`: controla lote canônico, duplicatas,
  reprocessamento, versionamento e concorrência da chave idempotente.

Mensagens, status, persistência, hash, lineage, limites e isolamento por empresa
foram preservados.

## Comparação antes e depois

Valores finais extraídos de `backend/target/site/jacoco/jacoco.xml` após
recompilação limpa:

| Componente | Antes | Depois | Métodos finais | Maior método final |
|---|---:|---:|---:|---:|
| `OpenAiResponsesAdapter` | 83 | 19 | 12 | 3 |
| `RespostaOpenAiMapper` | — | 48 | 13 | 8 |
| `ErroOpenAiMapper` | — | 22 | 9 | 6 |
| `FluxoImportacaoService` | 70 | 54 | 21 | 7 |
| `ControleIdempotenciaImportacao` | — | 19 | 10 | 5 |
| `EscopoEmpresaJwtService` | 89 | 89 | 25 | 10 |
| `PoliticasIaJdbcService` | 72 | 72 | 22 | 8 |
| `CsvMvpParser` | 69 | 69 | 28 | 9 |

As responsabilidades extraídas não concentram toda a complexidade original em
uma nova classe. O maior componente novo possui complexidade acumulada 48 e
maior método 8. A varredura global do XML encontrou zero métodos ou construtores
com complexidade maior que 10.

## Testes de caracterização

Comando direcionado executado após `clean`:

```powershell
.\mvnw.cmd --batch-mode --no-transfer-progress clean "-Dtest=RespostaOpenAiMapperTests,PoliticaResilienciaOpenAiBranchTests,FluxoImportacaoServiceBranchTests,CoverageQualityGateConfigurationTests" test jacoco:report
```

Resultado da recompilação limpa: 20 testes, zero falhas, zero erros e zero
ignorados. Em seguida, a bateria de caracterização das cinco classes analisadas
executou 102 testes, também com zero falhas, zero erros e zero ignorados. O
relatório JaCoCo analisou 325 classes. As quatro regras de arquitetura do
`LayerArchitectureTests` também passaram após a extração.

Os testes de integração preexistentes do adapter OpenAI requerem socket
loopback, indisponível no ambiente local atual (`Unable to establish loopback
connection`). A suíte completa, a cobertura global de linhas e o gate global de
branches devem ser confirmados no Jenkins. O gate versionado continua mais
rigoroso que o aceite desta task: 90% de branches, além do máximo 10 por método.

## Dívidas e follow-ups

| ID rastreável | Prioridade | Escopo | Justificativa |
|---|---|---|---|
| `SOLID-FU-01` | Alta | Dividir `EscopoEmpresaUseCase` em ports específicos para acesso comum, catálogo, alertas, gerência e administração; separar obtenção da identidade autenticada das políticas de autorização. | A mudança afeta mais de dez consumidores e precisa de regressão completa permitido/negado, manager, tenant admin, platform admin e cross-tenant. Deve ser planejada como task própria de até 8 pontos. |
| `SOLID-FU-02` | Média | Separar persistência de políticas da estratégia de avaliação e validação por `TipoRegra`. | Exige preservar SQL, migrations, alertas e cálculo de custo. Recomenda-se task própria de 5 a 8 pontos. |
| `SOLID-FU-03` | Baixa | Avaliar registry de conversores caso o contrato CSV v2 introduza novos tipos primitivos. | Não existe necessidade no conjunto fechado dos 17 CSVs v1; antecipar a abstração agora aumentaria complexidade sem requisito real. |

Os IDs são referências técnicas versionadas. As chaves Jira devem ser associadas
a esses IDs quando os itens forem priorizados no backlog, sem inventar uma chave
antes da criação efetiva da task.

## Validação no CI

A conclusão oficial exige um build Jenkins com `mvnw.cmd -B clean verify`,
branches globais iguais ou superiores a 85% — atualmente o pipeline exige 90%
—, ausência de regressão de linhas, complexidade máxima 10 e publicação do
relatório JaCoCo. O link do build deve ser anexado à task.
