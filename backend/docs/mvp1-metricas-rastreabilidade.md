# MVP 1 — catálogo de métricas, limitações e rastreabilidade

## Propósito, escopo e legenda de evidências

Este documento é a referência técnica e funcional das métricas `MET-01` a `MET-11` do MVP 1. Ele descreve o comportamento que está implementado no backend, sem transformar limitações de fonte em funcionalidades concluídas.

| Marca | Significado |
|---|---|
| **Confirmada** | Regra comprovada pela implementação, contrato ou teste referenciado. |
| **Premissa provisória** | Regra utilizada pelo MVP, mas cuja fonte não carrega todos os atributos necessários para comprová-la historicamente. |
| **Informação ausente** | Dado ou decisão não existente no contrato atual; o resultado é inconclusivo ou não é oferecido. |

Versões vigentes: o documento OpenAPI de métricas está em `1.0-rc7`; a resposta agregada
das métricas retorna `formulaVersion` `1.0-rc7`; as regras específicas de segurança
MET-09/MET-10 estão em `1.0-rc2`; o ranking usa `ranking-v2-zscore-1`.

## Contrato de consulta

- **Endpoint:** `GET /api/v1/empresas/{empresaId}/metricas`.
- **Autenticação:** Bearer JWT. A resposta nunca inclui prompt, resposta de IA ou conteúdo de requisição.
- **Período:** `inicio` inclusivo e `fim` exclusivo, em `LocalDateTime`. Sem ambos os parâmetros, a API usa o último mês-calendário completo. Um parâmetro isolado ou `inicio >= fim` retorna `400`.
- **Filtros aceitos:** `ferramentaId` e `departamentoId`, ambos com identificador de no máximo 64 caracteres. A API aplica o escopo efetivo no backend; o cliente não escolhe `funcionarioId`.
- **Estados:** `CONCLUSIVO` contém valor calculável; `INCONCLUSIVO` retorna `valor: null`. Zero é um valor válido quando a regra possui denominador e cobertura suficientes.
- **Metadados de toda resposta:** `formulaVersion`, período, unidade, estado e cobertura (`total`, `comDadosObrigatorios`, percentual, completude e observação).

Contrato OpenAPI: [`metricas-v1.yaml`](../src/main/resources/static/openapi/metricas-v1.yaml). Implementação HTTP: [`MetricasController`](../src/main/java/espm/qsoftaigovernance/metricas/interfaces/MetricasController.java). Cálculo central: [`ConsultarMetricasMvpService`](../src/main/java/espm/qsoftaigovernance/metricas/application/internal/ConsultarMetricasMvpService.java).

## Catálogo MET-01 a MET-11

| ID | Indicador e fórmula vigente | Fonte definitiva | Exemplo reproduzível | Estado e limitação | Teste principal |
|---|---|---|---|---|---|
| MET-01 | Chamadas de IA = `SUM(ai_usage_logs.request_count)` | `ai_usage_logs` | Registros com 3 e 2 chamadas resultam em `5 CHAMADAS`. | Confirmada; zero é válido. | `ConsultarMetricasMvpServiceTests.calculaAsOnzeMetricasComMesmaEmpresaEPeriodo` |
| MET-02 | Taxa de usuários ativos = `colaboradores ativos com uso / colaboradores ativos * 100` | `employees`, `ai_usage_logs` | 4 ativos com uso entre 10 ativos resultam em `40%`. | Confirmada para o *snapshot* atual de `employees.active`; não representa elegibilidade histórica. | `ConsultarMetricasMvpServiceTests` |
| MET-03 | Tokens por chamada = `(SUM(input_tokens) + SUM(output_tokens)) / SUM(request_count)` | `ai_usage_logs` | 100 tokens e 5 chamadas resultam em `20 TOKENS_POR_CHAMADA`. | Inconclusiva sem chamadas ou se qualquer chamada não tiver tokens completos. | `ConsultarMetricasMvpServiceTests` |
| MET-04 | Taxa de sucesso = `SUM(request_count com status de sucesso) / SUM(request_count) * 100` | `ai_usage_logs` | 90 chamadas bem-sucedidas em 100 resultam em `90%`. | Inconclusiva sem chamadas ou sem status completo. | `ConsultarMetricasMvpServiceTests` |
| MET-05 | Custo total = `SUM(ai_billing.total_cost)` em USD | `ai_billing` | Faturas USD de 12,50 e 7,50 resultam em `20 USD`. | Só conclusiva em período mensal completo, escopo de empresa e faturamento integralmente USD. | `ConsultarMetricasMvpServiceTests.retornaInconclusivoParaMetricasDeCustoQuandoFonteNaoPermiteORecorte` |
| MET-06 | Custo por chamada = `MET-05 / MET-01` | `ai_billing`, `ai_usage_logs` | Custo de 20 USD e 5 chamadas resultam em `4 USD_POR_CHAMADA`. | Possui as mesmas restrições de MET-05 e requer chamadas maiores que zero. | `ConsultarMetricasMvpServiceTests` |
| MET-07 | Orçamento consumido = `MET-05 / SUM(ai_budgets.budget_amount) * 100` | `ai_billing`, `ai_budgets` | 20 USD de custo em orçamento 100 resulta em `20%`. | Requer período mensal completo, escopo de empresa, faturamento USD e orçamento positivo. A moeda do orçamento é premissa provisória. | `ConsultarMetricasMvpServiceTests` |
| MET-08 | Custo sem modelo = `SUM(custo USD sem model_id) / MET-05 * 100` | `ai_billing` | 2 USD sem modelo em custo total 20 resultam em `10%`. | Inconclusiva se não houver custo USD positivo ou se MET-05 estiver inconclusiva. | `ConsultarMetricasMvpServiceTests` |
| MET-09 | Uso fora da política = `chamadas não permitidas / chamadas classificadas * 100` | `ai_usage_logs`, `approved_ai_tools`, `approved_ai_tool_departments` | 2 chamadas negadas em 10 classificadas resultam em `20%`. | Confirmada pela regra `APPROVAL_COMPANY_TOOL_DATE_DEPARTMENT_DENY_BY_DEFAULT`; ausência de aprovação é negação por padrão. | `MetricasSegurancaPersistenceTests` |
| MET-10 | Eventos de segurança por 10 mil chamadas = `COUNT(DISTINCT event_id) / chamadas * 10.000` | `security_events`, `ai_usage_logs` | 2 eventos distintos em 1.000 chamadas resultam em `20 EVENTOS_POR_10000_CHAMADAS`. | Inconclusiva sem chamadas ou em recorte departamental quando houver eventos sem departamento. Um `event_id` é evento, não incidente. | `MetricasSegurancaPersistenceTests` |
| MET-11 | Utilidade percebida dos registros de uso = `SUM(nota) / registros avaliados` | `ai_usage_logs`, `ai_usage_feedback` | Notas 5, 4, 4 e 2 resultam em média `3,75`. | Escala 1–5, uma avaliação imutável por `usage_id`. Elegíveis: sucesso técnico e `request_count > 0`. Conclusiva com 10 avaliações e 20% de cobertura em empresa/departamento, ou 5 e 20% no colaborador. Ausência e amostra insuficiente retornam valor nulo. | `ConsultarMetricasMvpServiceTests` |

MET-11 usa `ai_usage_logs.occurred_at` para o período e `rated_at` somente para auditoria. Cada registro avaliado pesa 1: `request_count`, tokens, custo e latência não ponderam a nota. A cobertura é `registros elegíveis avaliados / total de registros elegíveis * 100`. O cliente/conector precisa conhecer o `usage_id`. MET-08 permanece ativa com seu significado financeiro, e MET-11 não participa do ranking nesta versão.

As agregações de MET-01 a MET-08 são implementadas por [`MetricasMvpRepositoryJdbc`](../src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/MetricasMvpRepositoryJdbc.java). MET-09 e MET-10 são calculadas por [`ConsultarMetricasSegurancaService`](../src/main/java/espm/qsoftaigovernance/metricas/application/internal/ConsultarMetricasSegurancaService.java) com dados de [`MetricasSegurancaRepositoryJdbc`](../src/main/java/espm/qsoftaigovernance/metricas/infrastructure/persistence/MetricasSegurancaRepositoryJdbc.java).

## Implementação, contrato e visualização por métrica

Todas as métricas são expostas no mesmo elemento `metricas` da resposta de
[`GET /api/v1/empresas/{empresaId}/metricas`](../src/main/resources/static/openapi/metricas-v1.yaml).
O frontend versionado no mesmo repositório as mostra no
[`DashboardMetricGrid`](../../frontend/src/components/analytics/DashboardMetricGrid.tsx), que exibe
valor, unidade, período, versão da fórmula e cobertura. Essa camada não recalcula fórmulas.
O Admin da Empresa também consulta MET-01 a MET-07, MET-09 e MET-10 em
[`AdminMetricsPage`](../../frontend/src/pages/admin/AdminMetricsPage.tsx); MET-08 e MET-11 não são exibidas nessa página.

| Métrica | Implementação | Endpoint/contrato | Visualização e teste de interface | Teste backend |
|---|---|---|---|---|
| MET-01 | `ConsultarMetricasMvpService.chamadas` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Chamadas de IA) | `ConsultarMetricasMvpServiceTests.calculaAsOnzeMetricasComMesmaEmpresaEPeriodo` |
| MET-02 | `ConsultarMetricasMvpService.usuariosAtivos` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Adoção de IA) | `ConsultarMetricasMvpServiceTests.calculaAsOnzeMetricasComMesmaEmpresaEPeriodo` |
| MET-03 | `ConsultarMetricasMvpService.tokensPorChamada` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Tokens por chamada); perfil do colaborador também a reutiliza | `ConsultarMetricasMvpServiceTests.naoCalculaTokensOuSucessoComCoberturaParcialDaFonte` |
| MET-04 | `ConsultarMetricasMvpService.chamadasComSucesso` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Chamadas bem-sucedidas); perfil do colaborador também a reutiliza | `ConsultarMetricasMvpServiceTests.naoCalculaTokensOuSucessoComCoberturaParcialDaFonte` |
| MET-05 | `ConsultarMetricasMvpService.custoTotal` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Custo total) | `ConsultarMetricasMvpServiceTests.retornaInconclusivoParaMetricasDeCustoQuandoFonteNaoPermiteORecorte` |
| MET-06 | `ConsultarMetricasMvpService.custoPorChamada` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Custo por chamada) | `ConsultarMetricasMvpServiceTests.mantemCustoTotalValidoENaoFabricaRazoesComDenominadoresFinanceirosNulos` |
| MET-07 | `ConsultarMetricasMvpService.orcamentoConsumido` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Orçamento consumido) | `ConsultarMetricasMvpServiceTests.mantemCustoTotalValidoENaoFabricaRazoesComDenominadoresFinanceirosNulos` |
| MET-08 | `ConsultarMetricasMvpService.custoSemModelo` e `MetricasMvpRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Custo sem modelo) | `ConsultarMetricasMvpServiceTests.mantemCustoTotalValidoENaoFabricaRazoesComDenominadoresFinanceirosNulos` |
| MET-09 | `ConsultarMetricasSegurancaService` e `MetricasSegurancaRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Uso fora da política) | `MetricasSegurancaPersistenceTests` |
| MET-10 | `ConsultarMetricasSegurancaService` e `MetricasSegurancaRepositoryJdbc` | `GET .../metricas` | `DashboardMetricGrid` (Eventos de segurança) | `MetricasSegurancaPersistenceTests` |
| MET-11 | `ConsultarMetricasMvpService.utilidadePercebida` e `MetricasMvpRepository.resumirUtilidade` | `GET .../metricas` | [`ManagerDashboard`](../../frontend/src/pages/manager/ManagerDashboard.tsx) (Utilidade das respostas); não aparece na página de métricas do Admin da Empresa | `ConsultarMetricasMvpServiceTests.exigeCincoAvaliacoesNoEscopoIndividualENaoPonderaPorQuantidadeDeChamadas` |

## Autorização e isolamento multiempresa

| Perfil | Escopo efetivo imposto pelo backend | Pode escolher departamento? | Auditoria privilegiada |
|---|---|---:|---:|
| Colaborador | Somente o próprio colaborador e seu departamento. | Não. | Não aplicável. |
| Executivo/Gestor | Somente o departamento ao qual está atribuído. | Não; parâmetro divergente é negado. | Não aplicável. |
| Admin da Empresa | Todos os departamentos da própria empresa. | Sim, dentro da própria empresa. | Não aplicável. |
| Admin Geral do MAESTRO (`PLATFORM_ADMIN`) | Empresa existente informada na rota, em escopo de empresa e sem vínculo de colaborador; empresa inexistente retorna `403`. | Sim, um departamento existente da empresa consultada; outro retorna `403`. | Sim, consulta permitida ou negada é auditada. |

Implementação de escopo: [`EscopoEmpresaJwtService`](../src/main/java/espm/qsoftaigovernance/identidade/infrastructure/security/EscopoEmpresaJwtService.java). Evidências automatizadas: `AutenticacaoEndpointTests` e `EscopoEmpresaJwtServiceTests`.

## Relação com ranking e visualizações

O ranking é contrato separado: `GET/PUT /api/v1/empresas/{empresaId}/ranking[/pesos]`, documentado em [`ranking-v1.yaml`](../src/main/resources/static/openapi/ranking-v1.yaml). Ele usa somente MET-03, MET-04 e MET-09, normalização por z-score no escopo e período autorizados, pesos Likert de 1 a 5 e desempate determinístico por `funcionarioId`.

| Item | Evidência no backend | Situação de visualização |
|---|---|---|
| Dashboard individual | A API impõe o colaborador do JWT; MET-01, MET-03 e MET-04 podem ser consumidas no escopo próprio. | [`CollaboratorDashboard`](../../frontend/src/pages/collaborator/CollaboratorDashboard.tsx) e [`CollaboratorAiProfile`](../../frontend/src/components/analytics/CollaboratorAiProfile.tsx) reutilizam dados do dashboard, sem novo cálculo central. |
| Dashboard de gestor/admin | Endpoint de métricas aplica escopo por departamento ou empresa. | [`ScopedDashboard`](../../frontend/src/components/analytics/ScopedDashboard.tsx) usa `DashboardMetricGrid`; os filtros permanecem sujeitos ao backend. |
| Ranking administrativo | [`RankingMetricasController`](../src/main/java/espm/qsoftaigovernance/metricas/interfaces/RankingMetricasController.java) devolve lista já calculada. | Não calcula, normaliza ou ordena no frontend. |

## Decisões, premissas e lacunas conhecidas

| Tema | Classificação | Regra vigente ou limitação |
|---|---|---|
| Moeda do orçamento | Premissa provisória | `ai_budgets` não possui coluna de moeda; o cálculo trata `budget_amount` como USD para permitir MET-07. Não converter nem comparar moedas diferentes sem contrato de câmbio. |
| Elegibilidade de licenciados/ativos | Limitação confirmada | MET-02 usa `employees.active` no momento da consulta. Não há histórico de elegibilidade/licença suficiente para reconstrução retroativa. |
| `incident_id` | Informação ausente | Não existe `incident_id` no contrato de `security_events`. MET-10 conta `event_id` distintos; não infere agrupamento em incidentes. |
| Custo por colaborador/departamento | Limitação confirmada | Faturamento não tem dimensão confiável para colaborador/departamento. MET-05 a MET-08 ficam inconclusivas nesses recortes. |
| Dados ausentes | Decisão confirmada | Ausência não é convertida em zero: o retorno é `INCONCLUSIVO` com `valor: null` quando a regra não puder ser satisfeita. |
| Períodos bimestral, trimestral e semestral | Informação ausente no contrato de métricas | A API aceita intervalo explícito, mas custos MET-05 a MET-08 requerem mês-calendário completo. Qualquer agregação comparativa de tela deve ser validada contra esse limite. |

## Matriz de rastreabilidade para Sprint Review

| Necessidade/artefato | Implementação/contrato | Teste/evidência versionada | Situação |
|---|---|---|---|
| EP-03 — motor de métricas | `ConsultarMetricasMvpService`, `MetricasMvpRepositoryJdbc` | `ConsultarMetricasMvpServiceTests`, `MetricasSegurancaPersistenceTests` | Confirmada no código. |
| S3.5 — API com período e filtros | `MetricasController`, `metricas-v1.yaml` | `MetricasControllerTests`, `ConsultarMetricasMvpServiceTests` | Confirmada no código. |
| S3.6 — RBAC e isolamento multiempresa | `EscopoEmpresaJwtService` e auditoria privilegiada | `EscopoEmpresaJwtServiceTests`, `AutenticacaoEndpointTests` | Confirmada no código. |
| Ranking do MVP 1 | `RankingMetricasService`, `RankingMetricasController`, `ranking-v1.yaml` | `RankingMetricasServiceTests`, `RankingMetricasPersistenceTests` | Confirmada no código. |
| S3.10 / SUI-361 — documentação e rastreabilidade | Este documento | Revisão de código e `mvn clean verify` | Confirmada nesta branch. |
| Evidência Jenkins/Jira da Sprint 3 | Task SUI-361 e execução de CI | Link do build bem-sucedido deve ser anexado à task e à Sprint Review. | Pendente operacional; não é declarada como concluída aqui. |

## Glossário

| Termo | Definição no MAESTRO |
|---|---|
| Tenant / empresa | Fronteira lógica de dados. Consultas de uma empresa não podem retornar dados de outra. |
| RBAC | Controle de acesso baseado em papéis; neste MVP, Colaborador, Gestor, Admin da Empresa e Admin Geral. |
| Escopo efetivo | Filtros que o backend deriva de JWT e registros organizacionais, independentemente de parâmetros enviados pelo cliente. |
| Cobertura | Proporção e observação sobre registros que possuem os dados obrigatórios para uma métrica. Não é cobertura de testes. |
| Conclusivo / inconclusivo | Resultado calculável / resultado que não pode ser calculado de forma confiável. |
| Zero válido | Valor numérico zero obtido por uma regra aplicável; é diferente de dado ausente. |
| Período inclusivo/exclusivo | Intervalo `[inicioInclusivo, fimExclusivo)`: inclui o início e exclui o fim. |
| Fonte definitiva | Tabela de domínio consumida pelo cálculo, não staging nem mock de frontend. |
| Z-score | Normalização usada no ranking: distância do valor em relação à média, medida em desvios-padrão. |
| Idempotência | Reexecução que não duplica nem altera registros já processados com o mesmo conteúdo. |

## Como reproduzir um cálculo

1. Consulte o endpoint autenticado para a empresa e período autorizados.
2. Guarde `formulaVersion`, período, unidade e cobertura da métrica escolhida.
3. Aplique a fórmula desta tabela exclusivamente aos registros da fonte definitiva dentro do mesmo escopo.
4. Antes de comparar valores, confirme que o estado é `CONCLUSIVO` e que a cobertura atende à regra descrita.
5. Para MET-05 a MET-08, use somente período mensal completo e escopo de empresa; para MET-10, não interprete eventos como incidentes.

O procedimento é reproduzível com os testes listados e `mvn clean verify`. O resultado de uma execução de Jenkins deve ser anexado na task da Sprint Review, pois não é um artefato versionado no código.
