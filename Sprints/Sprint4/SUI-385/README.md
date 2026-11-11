# SUI-385 | Fronteiras modulares, BFF e jornadas da Sprint 4

Baseline `f82381885e443155a659db483c3a01ca28272883`, branch `SUI30-SUI385`, em 11/11/2026. A candidata local corresponde aos arquivos identificados em `blobs-git.txt` no [pacote de evidências](evidencias.zip). O pipeline do commit final deve apontar para o mesmo conteúdo. [Card SUI-385][sui385] · [Curadoria SUI-382][sui382]

## Fronteiras e decisão

| Módulo | APIs públicas autorizadas pelo Spring Modulith |
| --- | --- |
| Organização | Nenhuma |
| Identidade | Organização |
| Ingestão | Organização, Identidade, Governança |
| Gateway de IA | Identidade, Organização, Governança |
| Governança | Identidade |
| Métricas | Organização, Identidade |
| AI Credits | Métricas |
| Dashboards | Métricas, Governança, AI Credits, Identidade |

As quatro verificações de `QsoftAiGovernanceApplicationTests` incluem a carga do contexto, a verificação estrutural e a conferência da matriz declarada. As dez regras de `LayerArchitectureTests` verificam, entre outros pontos, ausência de ciclos, acesso entre camadas, esterótipos e uso dos contratos públicos da aplicação entre contextos. Os relatórios da baseline e da candidata estão no pacote de evidências. [Spring Modulith][modulith] · [ArchUnit][archunit]

A baseline passava nas duas suítes mesmo com três consultas por `JdbcClient` na interface HTTP de detalhes gerenciais. A regra de interfaces bloqueia dependências em pacotes de infraestrutura internos, deixando o JDBC do Spring fora da checagem. Essa era a violação confirmada na SUI-382. O controller passou a receber a consulta de aplicação e adaptar o resultado aos DTOs HTTP. O serviço valida o período, resolve o escopo e compõe as quatro projeções. A implementação JDBC, no módulo de métricas, mantém as três consultas e o serviço reaproveita o classificador de política já compartilhado com a MET-09. A matriz e as regras arquiteturais atuais foram preservadas. [Controller antes][controller-antes] · [Controller depois][controller] · [Aplicação][servico] · [Porta][porta] · [JDBC][jdbc]

## Fluxo real pelo BFF

1. Em `/gestor/dashboard`, `ManagerDashboard` chama `getManagerDashboard` para `GET /api/bff/dashboards/manager`. O frontend seleciona o período, apresenta os estados e formata os indicadores. [Tela][gestor] · [Cliente do frontend][cliente-front]
2. `getDashboard` valida o formato dos filtros, consulta as opções autorizadas quando recebe ferramenta e calcula janelas atual e anterior segundo o calendário UTC do dashboard. As duas consultas seguem em paralelo. `metricsApiClient` monta a URL de `GET /api/v1/empresas/{empresaId}/metricas` e encaminha o Bearer. A leitura de `company_id` pelo BFF direciona a URL. O backend valida o JWT e confere o vínculo e o escopo. [BFF][bff] · [Janelas][janelas] · [Cliente da API][cliente-bff]
3. `MetricasController` despacha para `ConsultarMetricasMvpService`, que deriva departamento ou colaborador pelo contexto autenticado e calcula os indicadores. Por exemplo, `MetricasMvpRepositoryJdbc` agrega `request_count` e os contadores de tokens em `ai_usage_logs`. A MET-01 representa a soma das chamadas e a MET-03 divide os tokens de entrada e saída pelas chamadas quando a cobertura permite. A fonte desse fluxo é o banco. [Endpoint][metricas] · [Fórmulas e escopo][formula] · [Persistência][fonte]
4. O BFF reúne as respostas por `metricId` em `atual` e `anterior`, conservando valor, status, versão e cobertura. A tela recebe uma resposta comparativa pronta e usa o mesmo contrato nos três papéis. `/gestor/detalhes-de-uso` tem outro cliente, `managerUsageDetails.ts`, que consulta diretamente o endpoint detalhado refatorado. [Composição][bff] · [Cliente de detalhes][cliente-detalhes]

| Estado do dashboard | Tratamento observado |
| --- | --- |
| Métrica ausente de um período | A posição `atual` ou `anterior` recebe `null`. |
| Zero válido | `valor: 0` com estado conclusivo passa pela projeção. |
| Inconclusão | `status: INCONCLUSIVO`, `valor: null` e cobertura preservados. |
| Indisponibilidade | Falha ou timeout de comunicação retorna erro `503`. Falha upstream não tratada e payload inválido retornam `502`. A tela pode acionar nova tentativa. |

O BFF evita que cada tela implemente a consulta e reconciliação dos dois períodos. Os testes de dashboard e do cliente cobrem também a propagação de negativas `401/403`. [Testes BFF][test-bff] · [Teste do cliente][test-cliente-bff] · [Estados no frontend][hook-front]

### Auditoria de regras entre camadas

| Trecho revisado | Evidência e decisão |
| --- | --- |
| Indicadores do dashboard | O BFF projeta valores do backend. `ManagerDashboard.tokens()` usa `MET-01 × MET-03` arredondada para apresentar um total estimado. Trata-se de uma derivação visual a partir dos indicadores publicados. O risco de interpretação segue na SUI-312. [Estimativa][gestor] · [MET-03][formula] |
| Metadados de ranking | O BFF valida o conjunto MET-03/MET-04/MET-09 e a direção de cada métrica com uma tabela que repete os valores publicados pelo DTO Java. Isso protege a projeção atual e cria dois pontos de ajuste se a API mudar o ranking. A decisão desta rodada é manter a validação e revisar esse acoplamento junto a uma evolução do contrato de ranking. [Validador do BFF][ranking-bff] · [DTO do backend][ranking-backend] |
| Visualização de detalhes | A página gera o calendário e insere zero para os meses sem linha em `chamadasMensais`. A ausência da linha continua visível no JSON. Essa representação visual pode dificultar distinguir ausência de atividade e zero observado. O risco de explicabilidade segue na SUI-312. [Detalhes][tela-detalhes] |
| Autorização e filtros | A tela aplica guardas de navegação e o BFF limita parâmetros e valida ferramenta com as opções do backend. A decisão de empresa, departamento e funcionário permanece no backend e também é aplicada a chamadas diretas. A lista de ferramentas no BFF funciona como validação da seleção no dashboard. [Rotas][rotas] · [BFF][bff] · [Escopo][escopo] · [Testes HTTP][teste-pg] |
| Elegibilidade e recomendações | `getAiProfiles` encaminha período e modo para o endpoint. O cliente valida o contrato e projeta os estados vindos do backend. Critérios de histórico, cálculo de perfil e seleção de ações ficam no processamento de perfis e no motor de recomendações. [BFF de perfis][bff-perfis] · [Projeção de estados][cliente-bff] · [Motor de recomendações][recomendacoes] |

## Jornadas verificadas

| Papel | Objetivo e evidência | Card de acompanhamento |
| --- | --- | --- |
| Colaborador | `/colaborador/dashboard` explica chamadas, tokens por chamada e sucesso para a própria pessoa. Compara períodos e apresenta perfil/recomendações quando disponíveis. Os testes conferem mudança de período, ausência e inconclusão. [Tela][colab] · [Testes][test-colab] | [SUI-375][sui375] |
| Gestor | `/gestor/dashboard` apresenta métricas da equipe e ranking. `/gestor/detalhes-de-uso` mostra projeções do departamento, e `/gestor/meu-uso` separa a jornada pessoal. A caracterização HTTP valida o departamento autenticado. [Tela][gestor] · [Rotas][rotas] · [Testes HTTP][teste-pg] | [SUI-312][sui312] |
| Admin da empresa | `/admin/inicio` apresenta perfis e recomendações agregadas. `/admin/dashboard` trata indicadores e orçamento corporativo. `/admin/oportunidades-processos` apresenta o piloto sintético. As rotas analítica e de oportunidades exigem `TENANT_ADMIN`. [Rotas][rotas] · [Painel][admin] · [Teste de oportunidades][test-admin] | [SUI-313][sui313] |

A inspeção e as suítes de componentes registram diferenças de finalidade, dados e acesso. A validação em navegador dos três papéis, teclado, foco, contraste e leitura de gráficos segue nos cards de frontend. A execução automatizada desta task cobriu a API HTTP com PostgreSQL e H2 e as suítes de BFF e frontend.

## Contrato caracterizado dos detalhes gerenciais

`GET /api/v1/empresas/{empresaId}/gerencia/detalhes-uso` usa JWT de gestor, a empresa da sessão e o departamento derivado do vínculo. `inicio` e `fim` são obrigatórios, em `YYYY-MM`, com um a seis meses inclusivos e sem padrão. O SQL usa `TIMESTAMP` sem fuso, da meia-noite do primeiro dia inicial à meia-noite do primeiro dia após o mês final, exclusiva. O teste PostgreSQL comprova que `departamentoId` extra é ignorado. [OpenAPI][openapi] · [Segurança][seguranca] · [Migration V1][v1]

| Chave do `200` | Campos, fonte e significado |
| --- | --- |
| `departamentoId` | Identificador do departamento resolvido pela identidade autenticada. |
| `porHora` | `{dia, hora, tokens, registrosSemTokens}`. Data `YYYY-MM-DD`, hora 0–23. Soma de tokens de entrada e saída de `ai_usage_logs` por dia/hora e contagem de registros com contador ausente. A expressão SQL mantém `null` para tokens nessas condições. |
| `modelos` | `{ferramentaId, ferramentaNome, modeloId, modeloNome, chamadas}`. Soma de `request_count` por ferramenta/modelo, com nomes de `ai_tools` e `ai_models`, em ordem decrescente de chamadas. |
| `chamadasMensais` | `{mes, chamadas}`. Soma de `request_count` por mês com registros, em ordem cronológica. |
| `foraPolitica` | `{mes, tokensForaPolitica, chamadas, chamadasForaPolitica, classificacaoCompleta}`. Para cada mês solicitado, soma de tokens conhecidos dos usos classificados fora da política, total de chamadas e total de chamadas fora da política. A cobertura é completa quando as chamadas com evidência obrigatória são iguais ao total. Usa a regra de aprovação da MET-09. |

A resposta é agregada, com `Cache-Control: no-store` e versão das consultas identificada pelo SHA. Os DTOs excluem identificadores de colaboradores, conteúdo, credenciais e dados de outros escopos. As três primeiras listas de medidas incluem somente grupos encontrados. O mês vazio na série de política tem contadores zero e cobertura completa por igualdade. A migração exige os dois contadores na tabela consultada, por isso o caminho de token ausente continua preservado no SQL e no DTO, com cobertura impossível por uma linha válida da tabela vigente. [SQL][jdbc] · [Política][politica] · [Regras compartilhadas][regras-politica]

| Situação | Resultado da baseline e da candidata |
| --- | --- |
| Gestor do departamento, período válido | `200` com a projeção do departamento autenticado. |
| JWT ausente | `401` do resource server. |
| JWT válido de colaborador ou admin | `403` do filtro de segurança. |
| Campo obrigatório ausente ou formato inválido | `400`, Problem Detail `REQUISICAO_INVALIDA`. |
| Gestor tenta acessar outra empresa | Negativa registrada em auditoria, sem projeção, com `500` e Problem Detail `ERRO_INTERNO`. O OpenAPI descreve `403`. |
| Período invertido ou maior que seis meses | `500` e Problem Detail `ERRO_INTERNO`. O OpenAPI descreve `400`. |

O advice específico de métricas deixa essa rota fora da lista de controllers atendidos. O tratamento geral usa `type: about:blank`, `title`, `status`, `detail`, `instance`, `codigo` e `traceId` quando disponível. A diferença entre contrato documentado e execução é preexistente. Sua correção exige revisão contratual própria. [Advice de métricas][advice] · [Tratamento geral][advice-global]

## Validação reproduzível

Ambiente Windows 11 25H2, Java 25.0.4, Maven 3.9.12, H2 2.4.240, PostgreSQL 16.14, Node.js 24.13.1 e npm 11.21.2. PostgreSQL em loopback com banco descartável e as migrations vigentes.

~~~text
backend> mvn -B -ntp clean verify
backend> mvn -B -ntp "-Dtest=RbacMultiTenantEndpointTests#detalhesGerenciaisSeparamUsoDoDepartamentoDeMesSemAtividade" test
backend> mvn -B -ntp -Ppostgres-integration "-Dit.test=RbacMultiTenantPostgreSqlIT,MetricasSegurancaPostgreSqlIT" test-compile failsafe:integration-test failsafe:verify
bff> node --test
frontend> npm ci --offline --no-audit --no-fund
frontend> npm test
frontend> npm run build
~~~

| Verificação | Baseline | Candidata |
| --- | --- | --- |
| Maven completo, sem falhas | 947 | 948 |
| Spring Modulith | 4/4 | 4/4 |
| ArchUnit | 10/10 | 10/10 |
| HTTP, RBAC e política com PostgreSQL | 5/5 | 5/5 |
| JaCoCo linhas, gate 86% | 6587/7115 (92,58%) | 6655/7146 (93,13%) |
| JaCoCo branches, gate 90% | 2685/2981 (90,07%) | 2694/2981 (90,37%) |
| Complexidade máxima por método/construtor, gate 10 | 10 | 10 |

O novo cenário H2 foi executado isoladamente na baseline e está incluído na suíte completa da candidata. Os mesmos cenários passaram no PostgreSQL antes e depois. Os 47 testes do BFF e os 153 do frontend passaram, assim como o build do frontend. Os arquivos dessas duas camadas correspondem ao SHA da baseline. O build do frontend manteve o aviso de chunks acima de 500 kB.

O pacote contém as verificações arquiteturais, os XMLs JaCoCo e os hashes Git dos arquivos exercitados. SHA-256 do ZIP 72ED644670B42A7F6DA23F313DE2332752A0DF686A1EF470E54F57B449E99B66.

## Pendências

- Confirmar o gate de regressão no pipeline do SHA publicado.
- Tratar a divergência do OpenAPI com as respostas de período e empresa inválidos em revisão contratual própria.
- Concluir as verificações visuais e de acessibilidade no navegador com os responsáveis pelos cards vinculados.

[sui385]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-385
[sui382]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-382
[sui375]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-375
[sui312]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-312
[sui313]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-313
[modulith]: ../../../backend/src/test/java/espm/qsoftaigovernance/QsoftAiGovernanceApplicationTests.java
[archunit]: ../../../backend/src/test/java/espm/qsoftaigovernance/LayerArchitectureTests.java
[controller-antes]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/f82381885e443155a659db483c3a01ca28272883/backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/DetalhesUsoGerenteController.java#L29
[controller]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/DetalhesUsoGerenteController.java
[servico]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/application/internal/ConsultarDetalhesUsoGerenteService.java
[porta]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/application/spi/DetalhesUsoGerenteRepository.java
[jdbc]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/DetalhesUsoGerenteRepositoryJdbc.java
[gestor]: ../../../frontend/src/pages/manager/ManagerDashboard.tsx
[cliente-front]: ../../../frontend/src/services/dashboards.ts
[bff]: ../../../bff/src/application/getDashboard.js
[janelas]: ../../../bff/src/domain/dashboardPeriod.js
[cliente-bff]: ../../../bff/src/infrastructure/metricsApiClient.js
[metricas]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/MetricasController.java
[formula]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/application/internal/ConsultarMetricasMvpService.java
[fonte]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/MetricasMvpRepositoryJdbc.java
[cliente-detalhes]: ../../../frontend/src/services/managerUsageDetails.ts
[test-bff]: ../../../bff/test/dashboard.test.js
[test-cliente-bff]: ../../../bff/test/metricsApiClient.test.js
[hook-front]: ../../../frontend/src/hooks/useDashboardQuery.ts
[tela-detalhes]: ../../../frontend/src/pages/manager/ManagerUsageDetails.tsx
[rotas]: ../../../frontend/src/routes/AppRoutes.tsx
[escopo]: ../../../backend/src/main/java/espm/qsoftaigovernance/identidade/infrastructure/security/EscopoEmpresaJwtService.java
[teste-pg]: ../../../backend/src/test/java/espm/qsoftaigovernance/identidade/RbacMultiTenantPostgreSqlIT.java
[bff-perfis]: ../../../bff/src/application/getAiProfiles.js
[recomendacoes]: ../../../backend/src/main/java/espm/qsoftaigovernance/dashboards/application/internal/ConsultarRecomendacoesIaService.java
[colab]: ../../../frontend/src/pages/collaborator/CollaboratorDashboard.tsx
[test-colab]: ../../../frontend/src/pages/collaborator/CollaboratorDashboard.test.tsx
[admin]: ../../../frontend/src/pages/admin/AdminAnalyticsDashboard.tsx
[test-admin]: ../../../frontend/src/pages/admin/ProcessOpportunitiesPage.test.tsx
[openapi]: ../../../backend/src/main/resources/static/openapi/metricas-v1.yaml#L532
[seguranca]: ../../../backend/src/main/java/espm/qsoftaigovernance/identidade/infrastructure/security/JwtSecurityConfiguration.java#L102
[v1]: ../../../backend/src/main/resources/db/migration/V1__create_mvp_schema.sql#L161
[politica]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/TokensForaPoliticaRepositoryJdbc.java
[regras-politica]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/RegrasMetricasUsoSql.java
[advice]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/MetricasExceptionHandler.java
[advice-global]: ../../../backend/src/main/java/espm/qsoftaigovernance/governanca/interfaces/HttpExceptionHandler.java
[ranking-bff]: ../../../bff/src/infrastructure/metricsApiClient.js#L174
[ranking-backend]: ../../../backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/RankingMetricasController.java#L105
