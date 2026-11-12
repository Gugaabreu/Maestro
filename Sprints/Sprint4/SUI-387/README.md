# SUI-387 — Evidências de TDD, regressão e curadoria da Sprint 4

Consolidação de 12/11/2026. Candidata técnica `1b7eea1598c05b10e87613b30c3a4aaa11faccf7`, merge do PR #118 em `main` e base de `SUI33-SUI387`. O escopo desta entrega é documental. [SUI-387][sui387] · [Candidata no GitHub][candidata]

## Melhorias selecionadas e decisões

| Oportunidade | Evidência, princípio e alternativa | Decisão e efeito observado |
| --- | --- | --- |
| **SUI-383 — Composição OpenAI** | Na base `6efd0bd670a5b447d7d3761fc9cebaf59d6b6828`, o construtor Spring de `OpenAiResponsesAdapter` criava o transporte. O caso de uso já dependia de `ProvedorIa` (DIP/OCP). A curadoria avaliou injetar também mapeadores e política, com custo de composição sem necessidade demonstrada. | `OpenAiConfiguration` passou a montar o `HttpClient` dedicado. O caso de uso foi exercitado com implementação substituta da porta. A revisão do ciclo de vida trocou o fechamento implícito por `shutdown` após comprovar o bloqueio no encerramento com requisição em andamento. O transporte tem um ponto de composição explícito. [Decisão e testes](../SUI-383/README.md) · [PR #112][pr112] |
| **SUI-385 — Fronteira do endpoint gerencial** | Em `f82381885e443155a659db483c3a01ca28272883`, `DetalhesUsoGerenteController.consultar` autorizava a requisição e executava três consultas via `JdbcClient`. Isso misturava HTTP e persistência (SRP). A regra ArchUnit sobre pacotes internos permitia o uso direto desse tipo externo. A alternativa de apenas caracterizar a rota preservaria esse acoplamento. | O controller delega a `ConsultarDetalhesUsoGerenteService` e o SQL foi movido para `DetalhesUsoGerenteRepositoryJdbc` por uma porta tipada. Os testes registram preservação de escopo, período, agregações e resposta. A composição e o SQL ganharam pontos de mudança próprios. [Fluxo, código e testes](../SUI-385/README.md) · [PR #114][pr114] |

**SUI-384 — Decisão de manter a coesão.** A fachada de importação mantém confirmação, carga e histórico na mesma transação. `ControleIdempotenciaImportacao` já concentra a idempotência desde a SUI-368. `RegistrarConsumoIaService` compartilha a validação de domínio entre suas duas portas e só grava em `registrar`. Aceitou-se a dívida de coordenação na fachada para preservar rollback e evitar duplicação da validação. Os 157 testes do recorte PostgreSQL cobriram importação e consumo, incluindo lote inválido, conflito, cancelamento e isolamento. [Decisão e evidências](../SUI-384/README.md) · [PR #113][pr113]

## Evidência de teste por mudança

| Entrega | O que foi efetivamente realizado |
| --- | --- |
| SUI-383 | As 86 verificações do gateway passaram na base e após a extração. Na revisão, o novo teste `deveFecharContextoSemEsperarRespostaEmAndamento` falhou com `TimeoutException` sobre `b1ecc5132cdb488b4ac2ee38df45be5234836a51` com o teste aplicado (RED). Passou após a correção em `22350f8269d0f8790d12ec317a394885507655f5` (GREEN), junto aos 947 testes Maven. Há prova da sequência RED/GREEN de regressão. Uma etapa REFACTOR posterior ou um ciclo TDD completo da extração inicial não foi comprovado. [Logs de revisão](../SUI-383/evidencias.zip) |
| SUI-384 | Reexecução de testes existentes de caracterização e regressão no SHA da decisão. A avaliação não produziu mudança funcional ou etapa RED. [Resultados PostgreSQL](../SUI-384/evidencias.zip) |
| SUI-385 | `detalhesGerenciaisSeparamUsoDoDepartamentoDeMesSemAtividade` passou em H2 na base com o teste aplicado e na candidata. Os mesmos cinco testes direcionados de PostgreSQL passaram antes e depois. A evidência é de caracterização e regressão. [Relatórios e blobs Git](../SUI-385/evidencias.zip) |
| SUI-386 | Regressão controlada de ausência de credencial e três cenários de isolamento do inicializador. A execução explícita com um nome de banco fora do ambiente sintético foi rejeitada antes do pool e do provedor. As falhas reais da OpenAI são evidência de integração e rastreabilidade. [Relatório](../SUI-386/README.md) · [PR #118][pr118] |

## Comparação do backend

| Execução e SHA | Maven aprovado | JaCoCo linhas | JaCoCo branches | Maior complexidade por método/construtor |
| --- | ---: | ---: | ---: | ---: |
| Baseline da curadoria, `8ce72fa22ab203273e81799758c58ba4372d9e02` | 946 | 6.587/7.115 (92,58%) | 2.685/2.981 (90,07%) | 10 |
| Gateway após revisão, `22350f8269d0f8790d12ec317a394885507655f5` | 947 | 6.587/7.115 (92,58%) | 2.685/2.981 (90,07%) | 10 |
| Antes da extração gerencial, `f82381885e443155a659db483c3a01ca28272883` | 947 | 6.587/7.115 (92,58%) | 2.685/2.981 (90,07%) | 10 |
| Depois da extração gerencial, `1ac508f3f83519afceef018490e941f16a6cc656` | 948 | 6.655/7.146 (93,13%) | 2.694/2.981 (90,37%) | 10 |
| Candidata técnica, backend idêntico ao SHA executado `915ac0b3ef7f28dc51526cce6750c875da25c5fd` | **957** | **6.788/7.282 (93,22%)** | **2.745/3.033 (90,50%)** | **10** |

O JaCoCo mede a suíte Maven padrão. ArchUnit (10/10) e Spring Modulith (4/4) passaram na baseline da curadoria, antes e depois da extração gerencial e na candidata. Os resultados da candidata têm zero falhas, erros ou ignorados. Gates locais atendidos de ≥ 86% de linhas, ≥ 90% de branches e ≤ 10 de complexidade. Os arquivos de `backend`, `Jenkinsfile` e `.github` coincidem entre a execução completa de 12/11 e a candidata. [Baseline](../SUI-382/evidencias-baseline.zip) · [JaCoCo XML, comandos e resultados da candidata](evidencias-candidata.zip)

### BFF e frontend

| Camada | SUI-382 | Candidata `1b7eea1` |
| --- | --- | --- |
| BFF | 47 testes | **50** aprovados com `node --test`, incluindo lista/detalhe da recorrência e tratamento de autorização, ausência e falha |
| Frontend | 153 testes e build | **153** aprovados em 36 arquivos e build aprovado. O Vite manteve o aviso de chunk acima de 500 kB |

BFF e frontend foram executados em 12/11 a partir do archive Git da candidata, em Windows 11, Node.js 24.13.1 e npm 11.21.2. O backend foi medido no mesmo sistema com Java 25.0.4 e Maven 3.9.12. O pacote registra os comandos e as árvores Git para reprodução.

### Divergências e CI

- A SUI-385 confirmou negativa e auditoria sem divulgação fora da empresa. Naquela rota, acesso de gestor a outra empresa e intervalo semanticamente inválido retornam `500/ERRO_INTERNO` na base e na candidata da SUI-385. O OpenAPI prevê `403` e `400` respectivamente. A correção contratual segue pendente. [Casos antes/depois](../SUI-385/README.md)
- A SUI-382 registrou restrição de dependências e uma fixture omitida no preparo, corrigida no mesmo SHA. A SUI-386 registrou uma tentativa interrompida por memória nativa e uma falha de constraint ao reduzir o cache de contextos. A execução aprovada usou o cache padrão. Esses eventos ficam fora da contagem de regressão funcional. [Preparação da baseline](../SUI-382/README.md#falhas-de-preparação-e-regressão-histórica) · [Reprodução do backend](../SUI-386/README.md#verificação-e-reprodução)
- O Jenkins aplica delta de linhas e branches com tolerância zero em relação à referência do pipeline. A SUI-380 registrou um build verde em `a55a3c95` e a SUI-382 registrou falha histórica de delta de branches em `main #15`, SHA `027ac455`. Esses resultados pertencem a outros SHAs. Para `1b7eea1`, os checks autenticados não estavam acessíveis e o Jenkins local estava indisponível na conferência. **Pipeline aprovado, referência do delta e SHA final da release seguem pendentes.** [Checks da candidata][checks] · [Política do Jenkins](../../../Jenkinsfile) · [Evidência histórica](../SUI-382/README.md#falhas-de-preparação-e-regressão-histórica)

## Demonstração OpenAI e origem dos indicadores

As tentativas reais de 11 e 12/11 usaram entrada sintética, até 16 tokens de saída e uma chamada por execução. O provedor retornou `invalid_api_key` e, após atualização da chave, `credit_balance_exhausted`. Ambas foram correlacionadas com os IDs de rastreio e do provedor e persistidas em `ai_gateway_usage_metadata` com empresa, usuário, modelo e estado de erro. Cada tentativa incrementou `qsoft.gateway.chamadas{resultado=error}` em 1. Tokens e custo ficaram ausentes. A geração real bem-sucedida aguarda saldo autorizado. [Tentativa de autenticação](../SUI-386/tentativa-openai.json) · [Tentativa com saldo esgotado](../SUI-386/tentativa-openai-saldo.json)

O monitoramento operacional lê os contadores do gateway. MET-01, MET-03 e MET-04 usam `ai_usage_logs` no período selecionado, com as regras vigentes de cobertura. MET-05 a MET-07 usam `ai_billing`, `ai_budgets` e o volume de chamadas conforme cada fórmula. O histórico consolidado da empresa sintética ficou com zero linhas após as tentativas. A atualização do dashboard depende da ingestão consolidada. A de perfis requer a publicação do lote ML. [Fontes, fórmulas e períodos](../SUI-386/README.md#origem-dos-indicadores)

## Matriz do parecer

| Item | Tratamento e evidência | Pendência ou decisão registrada |
| --- | --- | --- |
| 1.1–1.6 — Organização, SOLID, testabilidade e CI | [SUI-382](../SUI-382/README.md), [SUI-368](../../../docs/architecture/solid-hotspots-s3-16.md) e [SUI-380](../../../docs/testing/cobertura-jenkins.md) | Vincular o pipeline e sua referência de delta ao SHA final. |
| 2.1 / 2.3 — Importação e registro | [SUI-384](../SUI-384/README.md) | Divisão adicional não confirmada. Dívida de coordenação aceita, com rollback e validação comum preservados. |
| 2.2 / 2.4 — DIP e OCP no gateway | [SUI-383](../SUI-383/README.md) e [PR #112][pr112] | Cliente injetável e implementação substituta exercitada. A evidência de troca vale para a porta em teste. |
| 2.5 — Testes, TDD e cobertura | [SUI-387][sui387] e [pacote de resultados](evidencias-candidata.zip) | RED/GREEN de regressão confirmado no gateway. Ciclo completo RED–GREEN–REFACTOR sem evidência suficiente nesta rodada. |
| 2.6 — Módulos e BFF | [SUI-385](../SUI-385/README.md) e [PR #114][pr114] | Fronteira gerencial corrigida. Duplicação de cálculo ou autorização de negócio não confirmada no fluxo analisado. A validação espelhada das direções de ranking é um acoplamento documentado. Divergência de status HTTP pendente. |
| 2.7 — Provedor real | [SUI-386](../SUI-386/README.md) e [PR #118][pr118] | Respostas reais de erro e persistência demonstradas. Geração bloqueada por saldo. |
| 3.1–3.3 — Jornadas, curadoria e revisão | [SUI-375][sui375] · [SUI-312][sui312] · [SUI-313][sui313] · [SUI-381](../SUI-381/aceite.md) | Consolidar revisão humana no PR, validação visual e aceite do PO. |

A SUI-385 registrou as jornadas por papel. O colaborador consulta uso próprio, perfil e recomendações. O gestor alterna a visão do departamento autorizado e a pessoal, com detalhes gerenciais. O admin da empresa acompanha indicadores corporativos e oportunidades. Os PRs [#116][pr116] e [#117][pr117] acrescentaram e ajustaram a tela de recomendações do agente na candidata atual. Explicabilidade dos indicadores e acessibilidade no navegador seguem nas SUI-312 e SUI-313.

## Homologação e aceite

A [SUI-381](../SUI-381/aceite.md) complementa a verificação técnica com quatro cenários Playwright em 10/11, no Compose de homologação sintética. O resultado pertence à candidata local de referência `027ac45516158a14bb9435ac731ba2caf806660e` com alterações da SUI-381. A sessão com Ícaro, o registro do aceite, a gravação de contingência e o pipeline da release ainda precisam de evidência. A nota acadêmica de 10,0 registra a avaliação do trabalho. As suítes locais registram a validação técnica. A decisão de aceite cabe a Ícaro na sessão de homologação.

[candidata]: https://github.com/DPFNeiland/Projeto-Integrado-IV/commit/1b7eea1598c05b10e87613b30c3a4aaa11faccf7
[checks]: https://github.com/DPFNeiland/Projeto-Integrado-IV/commit/1b7eea1598c05b10e87613b30c3a4aaa11faccf7/checks
[pr112]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/112
[pr113]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/113
[pr114]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/114
[pr116]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/116
[pr117]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/117
[pr118]: https://github.com/DPFNeiland/Projeto-Integrado-IV/pull/118
[sui375]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-375
[sui312]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-312
[sui313]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-313
[sui387]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-387
