# SUI-382 — Curadoria arquitetural do Maestro

Análise de 11/11/2026, na branch `SUI30-SUI382`, sobre o commit `8ce72fa22ab203273e81799758c58ba4372d9e02`. Nesse commit, `backend`, `bff`, `frontend`, `Jenkinsfile` e workflows têm o mesmo conteúdo de `11893588d6f590d0437af478d0c03688733a9b27`, o merge da SUI-375. As conclusões abaixo orientam os cards de implementação.

## Prioridades até o congelamento de 13/11

| Ordem técnica | Melhoria | Ganho e condição de aceite |
| --- | --- | --- |
| 1 | **SUI-385 — Proteger o contrato de detalhes gerenciais e retirar as consultas JDBC do controller.** Caracterizar o endpoint antes de mover as consultas para a infraestrutura e a composição para a aplicação. O JaCoCo encontrou 0/14 branches cobertos nessa classe. | Isolar o SQL e testar o escopo, os limites de período e os estados de dados. Estimativa de 3–5 h. Se faltar evidência no PostgreSQL ou tempo para regressão, manter somente a caracterização nesta rodada e registrar a dívida. |
| 2 | **SUI-383 — Compor o transporte OpenAI na configuração existente.** Injetar o cliente dedicado pelo construtor disponível e manter mapeadores e política de resiliência no escopo atual do adapter. | Tornar a composição substituível em teste sem reproduzir a montagem de produção. Estimativa de 2–3 h. Reutilizar os testes de HTTP local e o port `ProvedorIa`. |

As duas melhorias somam 5–8 h de esforço de implementação e testes direcionados. Disponibilidade e tempo de CI podem reduzir o recorte. A sequência de dependências do Jira foi definida para o escopo original. A caracterização da SUI-385 pode começar enquanto se avalia a SUI-384. Rever a fila técnica na revisão humana antes de antecipar o fechamento da SUI-385.

## Achados

As referências apontam para o SHA analisado. O princípio, a consequência e a alternativa são avaliados por comportamento e dependência.

| Área e evidência | Princípio e impacto | Alternativa, risco e decisão |
| --- | --- | --- |
| `DetalhesUsoGerenteController.consultar` valida e autoriza a requisição, executa três consultas sobre `ai_usage_logs`, compõe a série de política e monta a resposta. [Controller, linhas 29–95][detalhes] | **SRP e fronteiras de camadas.** A interface HTTP conhece a persistência, o agrupamento e a composição. O uso de `JdbcClient` externo fica fora da regra atual que bloqueia dependências para pacotes internos `..infrastructure..`. | **Confirmado, SUI-385.** Usar o padrão caso de uso/porta/adapter já praticado em métricas. Risco médio de alterar agrupamento, nulabilidade ou escopo durante a extração. Proteger pelo contrato e pelo PostgreSQL primeiro. |
| `OpenAiResponsesAdapter` possui um construtor que aceita `JsonMapper` e `HttpClient`. O construtor Spring cria ambos e o adapter monta a política e os mapeadores. `GerarRespostaIaService` usa `ProvedorIa`. [Construtores][gateway] · [Configuração][gateway-config] · [Caso de uso][gateway-usecase] | **DIP na composição e OCP.** A aplicação já isola o fornecedor. A criação de transporte na implementação limita a substituição na composição Spring. Os mapeadores já separam tradução e classificação de erros. | **Confirmado para a composição, SUI-383.** Montar o cliente dedicado em `OpenAiConfiguration`, mantendo timeout de conexão, configuração e identidade da política de resiliência. Risco baixo a médio por mudança na criação do bean. Os mapeadores existentes continuam com a mesma responsabilidade. |
| `FluxoImportacaoService.analisar` orquestra staging, valida referências de uso em lote e delega deduplicação e versões a `ControleIdempotenciaImportacao`. `confirmar` transiciona, persiste e atualiza histórico na transação. [Análise][importar] · [Confirmação][confirmar] · [Refatoração SUI-368][solid] | **SRP e coesão transacional.** A complexidade histórica de idempotência já tem um componente próprio. Análise, preview e comandos continuam dentro do ciclo do mesmo lote. Não apareceu um segundo motivo de mudança que compense fatiar a transação nesta janela. | **Nova divisão não confirmada, SUI-384.** Registrar a evidência e reutilizar os testes de lote, conflito e rollback. Uma futura extração de validação só vale se houver mudança independente ou duplicação demonstrada. Separar confirmação e histórico traz risco alto de atomicidade. |
| `RegistrarConsumoIaService.registrar` e `validar` compartilham `validarComando`. Só `registrar` grava sob transação, e falhas da persistência ficam fora do tratamento de comando inválido. [Serviço][consumo] | **SRP e segregação de interfaces.** Validação e registro compartilham a mesma construção válida do domínio, com contratos de uso separados para os consumidores. | **Violação não confirmada, SUI-384.** Manter o validador comum e as portas existentes. Separação sem necessidade poderia duplicar validações ou mudar a classificação de erro. |
| `LayerArchitectureTests` verifica ciclos, camadas e dependências de outro contexto apenas por `application` público. `QsoftAiGovernanceApplicationTests` verifica a matriz declarada no Spring Modulith. [ArchUnit][arch] · [Modulith][modulith] | **Isolamento modular.** Os testes cobrem as fronteiras declaradas e a configuração das camadas. A lacuna relativa a JDBC está documentada no primeiro achado. | **Acoplamento entre contextos não confirmado nos testes existentes.** Preservar a matriz. Considerar uma regra de arquitetura apenas se for possível aplicá-la ao recorte aprovado sem mascarar dívida de outros controllers com SQL. |
| `createGetDashboard` combina duas consultas e preserva versão e estado; `dashboardPeriodRanges` traduz a seleção da UI em janelas mensais UTC. O BFF encaminha o Bearer e usa as opções do backend para pré-validar ferramentas. [Agregação][bff] · [Períodos][bff-periodo] | **Separação de responsabilidades.** O BFF agrega, valida a forma da requisição e adapta resultados. O backend calcula as métricas e autoriza o escopo. | **Duplicação de regra de negócio não confirmada no fluxo revisado.** Manter a composição e documentar os pontos de validação. Remover a pré-validação poderia alterar respostas públicas do BFF. |

## Contratos e plano de implementação

- **SUI-385.** Reutilizar `EscopoEmpresaUseCase`, `TokensForaPoliticaRepository`, `ai_usage_logs` da V1 e o padrão de portas e consultas JDBC de métricas. Arquivos previstos incluem `DetalhesUsoGerenteController.java`, classes internas de aplicação e persistência do módulo `metricas` e teste de caracterização da rota. Preservar autenticação JWT de `MANAGER`, departamento resolvido no backend, filtro por empresa, `no-store` e os DTOs públicos do controller. [OpenAPI][openapi] · [RBAC][rbac] · [V1][v1]
- **Contrato vigente da rota gerencial.** `GET /api/v1/empresas/{empresaId}/gerencia/detalhes-uso` exige `inicio` e `fim` no formato `YYYY-MM`, com 1–6 meses inclusivos e sem seleção de departamento. O intervalo da consulta vai do primeiro dia de `inicio` ao primeiro dia do mês após `fim`, exclusivo, com `LocalDateTime`. O endpoint não publica versão de fórmula ou timezone no payload. Os status documentados são `200`, `400`, `401` e `403`. A referência exata do JSON e dos tipos de cada campo é o schema vigente. [OpenAPI][openapi] · [Controller][detalhes]
- **Séries e testes de caracterização da SUI-385.** A resposta contém `departamentoId`, `porHora` (dia/hora, soma de tokens de entrada e saída e contagem de registros sem tokens), `modelos` (soma de requisições por ferramenta/modelo), `chamadasMensais` (soma de requisições por mês) e `foraPolitica` (consulta mensal pelo repositório atual). Caracterizar horas com zero válido, horas com tokens incompletos em `null`, ausência de linhas nas séries SQL, meses sem atividade na série de política, agrupamento, tipos e ordenação. Reutilizar o perfil PostgreSQL para conferir SQL e testar acesso por empresa/papel com as respostas atuais. A projeção permanece agregada, sem conteúdo da requisição nem dados de colaborador. [Consulta e DTOs][detalhes] · [OpenAPI][openapi]
- **SUI-383.** Arquivos previstos `OpenAiConfiguration.java`, `OpenAiResponsesAdapter.java` e testes do gateway já existentes. Caracterizar sucesso, erros 401/403/429, quota, retry e idempotência, timeout, circuito e contadores ausentes com `OpenAiResponsesAdapterTests` e `PoliticaResilienciaOpenAiBranchTests`. Verificar o bean com as propriedades atuais e demonstrar substituição pelo port em teste. A execução real da OpenAI usa o caso de uso interno e pertence à SUI-386. [Teste do adapter][gateway-teste] · [Contrato do gateway][gateway-doc]
- **SUI-384.** Reutilizar `FluxoImportacaoUseCase`, `ImportacaoController`, `ImportacaoHttpDto`, `ImportacaoExceptionHandler` e migrations V15/V18 para staging e histórico. Usar `ImportacaoEndpointTests`, `ImportacaoPostgreSqlIT`, `FluxoImportacaoServiceBranchTests` e `ConsumoIaServiceTests`. Cobrir confirmação atômica, estado do lote após conflito, idempotência, preview, paginação e acesso fora da empresa. Arquivos de produção só entram se surgir um achado concreto. [Controller de importação][import-http] · [Teste de rollback][import-teste] · [V15][v15] · [V18][v18]
- A curadoria pode seguir sem decisão adicional de produto. Os recortes sugeridos preservam o OpenAPI, os DTOs, as migrations, as regras de acesso e o significado dos valores vigentes. Qualquer proposta de mudar esses contratos exige confirmação específica antes da implementação.

## Jornadas e encaminhamento à Betina

| Jornada | Evidência do SHA atual | Registro de validação |
| --- | --- | --- |
| Colaborador | `/colaborador/dashboard` mostra chamadas, tokens por chamada, sucesso, explicação dos indicadores, comparação e perfil próprio. A suíte cobre zero, ausência, inconclusão e falhas sem reter dados quando o acesso é negado. [Tela][colab] · [Testes][colab-test] | **SUI-375:** verificar o fluxo de mudança de período e acesso aos detalhes em navegação real. |
| Gestor | `/gestor/dashboard` mostra adoção, tokens estimados, uso fora da política, segurança, utilidade e ranking do departamento. `/gestor/detalhes-de-uso` e `/gestor/meu-uso` separam a análise da equipe da pessoal. [Tela][gestor] · [Detalhes][gestor-detalhes] · [Rotas][rotas] | **SUI-312:** revisar a proveniência e cobertura nos cards do gestor. `tokens()` multiplica MET-01 pela média MET-03 arredondada e o rótulo já diz «Tokens estimados». A explicação pode deixar claro o arredondamento e a distinção de tokens fora da política. |
| Admin da empresa | `/admin/inicio` inclui perfis e recomendações agregadas. `/admin/dashboard` oferece visão corporativa de adoção, orçamento e custo. `/admin/oportunidades-processos` é um fluxo próprio. As rotas analíticas e de oportunidades exigem `TENANT_ADMIN`. [Entrada][admin] · [Visão analítica][admin-analytics] · [Rotas][rotas] | **SUI-313:** validar teclado, foco, contraste e leitura dos gráficos em navegador, incluindo os controles por dia no calendário do gestor e as áreas de rolagem horizontal. Os rótulos e estados semânticos encontrados servem de evidência estática. |

A revisão de jornadas combina código e testes automatizados do SHA. A execução Playwright da SUI-381 é evidência histórica da candidata com dados sintéticos e não cobre a jornada de detalhes do gestor. A validação visual e a revisão humana seguem nos cards de Betina.

## Rastreabilidade do parecer

| Item | Evidência existente | Card de tratamento e pendência |
| --- | --- | --- |
| 1.1–1.6 — organização, SOLID, injeção, testabilidade, testes e CI | Camadas, `Clock`, Modulith/ArchUnit, Maven/JaCoCo e CI existentes. [Arquitetura][solid] · [Jenkinsfile][jenkins] | SUI-382 / SUI-380. Medição do SHA na baseline abaixo e comparação com o CI histórico. |
| 2.1 — importação | Idempotência extraída na SUI-368 e confirmação transacional com teste de conflito. [Histórico][solid] · [Teste][import-teste] | SUI-384. Registrar por que o workflow atual permanece coeso. |
| 2.2 / 2.4 — composição e extensibilidade | Port `ProvedorIa`, mapeadores e construtor de testes existentes. [Contrato][gateway-doc] · [Construtores][gateway] | SUI-383. Mover composição do cliente e registrar a prova de substituição em teste. |
| 2.3 — coesão de consumo | Validação compartilhada, gravação separada por método e pelo limite de transação. [Serviço][consumo] | SUI-384. Preservar a mesma validação entre importação e registro. |
| 2.5 — TDD, testes e cobertura | SUI-368/SUI-380 registram caracterização e regressão. [Relatório][solid] · [Critérios de cobertura][cobertura] | SUI-387. Vincular evidência autêntica de RED–GREEN–REFACTOR, quando existir, e manter distinção de testes que já estavam verdes. |
| 2.6 — módulos e BFF | ArchUnit, Modulith, agregação comparativa no BFF e consultas diretas no controller gerencial. [ArchUnit][arch] · [BFF][bff] · [Controller][detalhes] | SUI-385. Caracterizar a rota e isolar a persistência. |
| 2.7 — integração real | Adapter Responses, autorização prévia, `store=false` e persistência de metadados em contrato interno. [Contrato][gateway-doc] · [Caso de uso][gateway-usecase] | SUI-386. Registrar chamada real autorizada e correlação com consumo; a evidência local com servidor simulado confirma o comportamento do adapter. A documentação não prevê endpoint HTTP público de geração. |
| 3.1–3.3 — curadoria e evidências | Achados e escolhas deste relatório, testes antes/depois de cada mudança e jornadas mapeadas. [Aceite SUI-381][aceite] | SUI-382 / SUI-387. Registrar revisão humana e incorporar evidências do PR e pipeline da candidata. |

## Baseline reproduzível

Execução em cópia do SHA indicado, em Windows 11, Java 25.0.4, Maven 3.9.12, Node 24.13.1 e npm 11.21.2. O teste dos CSVs usa os 17 arquivos versionados em `Sprints/Sprint1/SUI-141/R_Exportado`. O banco do teste adicional foi PostgreSQL 16.14 temporário em loopback, isolado do banco do projeto. O workflow de CI usa PostgreSQL 17.

| Camada | Comando e diretório | Resultado observado em 11/11 |
| --- | --- | --- |
| Backend | `mvn -B -ntp clean verify` em `backend` | 946 testes, 0 falhas, 0 erros, 0 ignorados. JaCoCo e gates Maven aprovados. 10 verificações ArchUnit e 4 testes da classe de aplicação/Modulith incluídos. |
| PostgreSQL | Após compilar, `mvn -B -ntp -Ppostgres-integration failsafe:integration-test failsafe:verify` em `backend` | 187 testes em 8 classes, 0 falhas, 0 erros, 0 ignorados. Inclui 25 testes de importação e o perfil de RBAC. |
| BFF | `node --test` em `bff` | 47 aprovados. |
| Frontend | `npm ci --offline --no-audit --no-fund`, `npm test`, `npm run build` em `frontend` | 153 aprovados em 36 arquivos e build concluído. O Vite registrou aviso de bundle acima de 500 kB. |
| Playwright integrado | `npm run test:e2e -- sui381-integrated.spec.ts` após preparar Compose sintético conforme a SUI-381 | Pendente no SHA atual. Docker Desktop estava parado. A SUI-381 registra quatro casos aprovados em outra revisão. |

Para reproduzir, use o SHA completo em um checkout limpo com os dados de teste versionados. O parâmetro `--offline` depende de cache npm populado. Para PostgreSQL, configure `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`, `SCHEMA_TEST_DB_URL` e `AUTH_JWT_SECRET` para um banco descartável antes de executar Failsafe. As instruções do workflow e da homologação especificam os ambientes de CI e demonstração. [Workflow PostgreSQL][pg-ci] · [Homologação][aceite]

| Gate Maven | Medição | Limite |
| --- | ---: | ---: |
| Linhas | 6.587/7.115 = **92,58%** | ≥ 86% |
| Branches | 2.685/2.981 = **90,07%** | ≥ 90% |
| Complexidade por método ou construtor | **10** em 1.984 itens medidos, 0 acima de 10 | ≤ 10 |

| Área | Linhas cobertas | Branches cobertos | Maior complexidade |
| --- | ---: | ---: | ---: |
| `FluxoImportacaoService` | 121/125 | 64/66 | 7 |
| `OpenAiResponsesAdapter` | 69/77 | 12/14 | 3 |
| `RegistrarConsumoIaService` | 27/27 | 2/2 | 2 |
| `DetalhesUsoGerenteController` | 3/37 | 0/14 | 7 |

O [pacote de evidências](evidencias-baseline.zip) contém o relatório JaCoCo em XML e os trechos dos logs que registram os resultados das suítes. A cópia do XML remove apenas o metadado de sessão da máquina. Para conferir a cópia, extraia o pacote e compare `Get-FileHash -Algorithm SHA256 ./jacoco.xml` com `evidenciaVersionada.relatorioSha256` no [resumo do JaCoCo](jacoco-resumo.json). O campo `jacocoSha256` registra o hash do XML original. A cobertura é da suíte Maven padrão. Os resultados do perfil PostgreSQL foram registrados separadamente.

### Falhas de preparação e regressão histórica

- O Maven inicial encontrou restrição de rede ao resolver o POM pai. A execução em ambiente com dependências e loopback disponíveis compilou e passou 945 dos 946 testes. A primeira cópia de trabalho omitiu a fixture dos 17 CSVs, o que causou a única falha. Com os CSVs do mesmo SHA incluídos, o `clean verify` inteiro passou e gerou o XML. A preparação não alterou a revisão medida.
- A SUI-380 registrou Jenkins verde no commit `a55a3c95`, com 92,97% de linhas, 90,82% de branches e complexidade máxima 10. A SUI-381 registra 93,38%, 90,59% e 10 na candidata anterior. Comparados a essa candidata, os valores de hoje são menores em cerca de 0,80 p.p. em linhas e 0,52 p.p. em branches. São revisões diferentes. O `main #15`, em `027ac455`, já falhou no delta de branches de −0,15 p.p. contra `main #14`. O gate de regressão do Jenkins precisa de execução no SHA atual e a referência deve ser registrada antes de declarar o pipeline aprovado.
- A evidência da curadoria foi registrada na [SUI-382][sui382] e nas descrições de [SUI-375][sui375], [SUI-312][sui312] e [SUI-313][sui313]. A validação visual em navegador, a prova real de chamada OpenAI na SUI-386 e a revisão humana da priorização são pendências distintas.

O catálogo MET-01 a MET-10 e as limitações sobre moeda, licenças e eventos de segurança estão no [contrato de métricas da Sprint 3](../../Sprint3/SUI-352/CONTRATO_METRICAS_MVP1_v1.0-rc13.md). O OpenAPI apontado nesta análise descreve a rota gerencial no SHA da baseline.

[detalhes]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/metricas/interfaces/DetalhesUsoGerenteController.java#L29
[gateway]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/gatewayia/infrastructure/openai/OpenAiResponsesAdapter.java#L39
[gateway-config]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/gatewayia/infrastructure/openai/OpenAiConfiguration.java#L6
[gateway-usecase]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/gatewayia/application/internal/GerarRespostaIaService.java#L41
[gateway-teste]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/test/java/espm/qsoftaigovernance/gatewayia/infrastructure/openai/OpenAiResponsesAdapterTests.java#L188
[gateway-doc]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/docs/api/gateway-ia.md#L1
[importar]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/ingestao/application/internal/FluxoImportacaoService.java#L67
[confirmar]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/ingestao/application/internal/FluxoImportacaoService.java#L130
[import-http]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/ingestao/interfaces/ImportacaoController.java#L34
[import-teste]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/test/java/espm/qsoftaigovernance/ingestao/ImportacaoEndpointTests.java#L629
[consumo]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/governanca/application/internal/RegistrarConsumoIaService.java#L27
[arch]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/test/java/espm/qsoftaigovernance/LayerArchitectureTests.java#L28
[modulith]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/test/java/espm/qsoftaigovernance/QsoftAiGovernanceApplicationTests.java#L25
[bff]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/bff/src/application/getDashboard.js#L45
[bff-periodo]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/bff/src/domain/dashboardPeriod.js#L36
[openapi]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/resources/static/openapi/metricas-v1.yaml#L532
[rbac]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/java/espm/qsoftaigovernance/identidade/infrastructure/security/JwtSecurityConfiguration.java#L102
[v1]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/resources/db/migration/V1__create_mvp_schema.sql
[v15]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/resources/db/migration/V15__generalize_csv_import_staging.sql
[v18]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/backend/src/main/resources/db/migration/V18__create_import_attempt_history.sql
[colab]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/collaborator/CollaboratorDashboard.tsx#L77
[colab-test]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/collaborator/CollaboratorDashboard.test.tsx#L91
[gestor]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/manager/ManagerDashboard.tsx#L24
[gestor-detalhes]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/manager/ManagerUsageDetails.tsx#L9
[rotas]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/routes/AppRoutes.tsx#L45
[admin]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/admin/AdminDashboard.tsx#L154
[admin-analytics]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/frontend/src/pages/admin/AdminAnalyticsDashboard.tsx#L241
[solid]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/docs/architecture/solid-hotspots-s3-16.md
[cobertura]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/docs/testing/cobertura-jenkins.md
[jenkins]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/Jenkinsfile
[pg-ci]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/.github/workflows/database-integration.yml
[aceite]: https://github.com/DPFNeiland/Projeto-Integrado-IV/blob/8ce72fa22ab203273e81799758c58ba4372d9e02/Sprints/Sprint4/SUI-381/aceite.md
[sui382]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-382
[sui375]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-375
[sui312]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-312
[sui313]: https://icarodias1978-1786100621291.atlassian.net/browse/SUI-313
