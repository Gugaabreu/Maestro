# Plataforma de Governança, Maturidade e Valor em IA

Projeto Integrado IV desenvolvido pela equipe **Ananditos**, da ESPM, em parceria com a **QSOFT**.

A solução tem como objetivo ajudar empresas a compreender como a Inteligência Artificial é utilizada por seus colaboradores, quanto esse uso custa, quais resultados gera e quais riscos precisam ser tratados. A plataforma transforma dados dispersos de consumo de IA em indicadores, análises, previsões e recomendações para apoiar decisões de gestores e colaboradores.

> **Status atual (16/11/2026):** Sprint 4 em fechamento. As funcionalidades da release foram congeladas em 13/11/2026, o aceite da sprint está previsto para 16/11 e a apresentação final para 24/11. O MVP integrado — backend, BFF, frontend e carga da base sintética — está implementado; as pendências de release estão listadas em [Pendências conhecidas](#pendências-conhecidas).

## Estado atual da implementação

O repositório contém o MVP integrado do MAESTRO, executável por Docker Compose:

- **Backend** — Java 25, Spring Boot 4.1.1 e Spring Modulith; monólito com oito módulos de negócio, esquema PostgreSQL versionado por Flyway (migrations V1 a V37), autenticação JWT, RBAC e isolamento multiempresa;
- **BFF** — aplicação Node.js 22 separada, que atende dashboards, ranking e telas administrativas encaminhando o JWT ao backend, sem acessar banco ou CSV;
- **Frontend** — React, Vite, TypeScript e Tailwind, com painéis para Admin Geral, Admin da Empresa, Gestor e Colaborador;
- **Dados** — carga inicial idempotente dos 17 CSVs tratados para a empresa de demonstração `C01` e fluxo de importação com staging, preview, idempotência e histórico;
- **Indicadores** — métricas `MET-01` a `MET-11`, comparação entre períodos, ranking por departamento com pesos configuráveis e alertas FinOps;
- **Analítico** — perfis descritivos de uso de IA (K-means em lote), recomendações do agente, oportunidades por recorrência, resultados por tarefa e simulação de otimização de licenças;
- **Gateway de IA** — porta independente de fornecedor, adapter da OpenAI, catálogo de modelos autorizados por empresa, políticas e persistência de metadados de uso;
- **Qualidade** — testes automatizados nas três camadas, ArchUnit, Spring Modulith, JaCoCo, GitHub Actions e Jenkins com gates de cobertura.

Medição da candidata técnica `1b7eea1` (12/11/2026), detalhada em [SUI-387](Sprints/Sprint4/SUI-387/README.md):

| Camada | Resultado |
| --- | --- |
| Backend | 957 testes Maven aprovados; JaCoCo com 93,22% de linhas e 90,50% de branches; complexidade máxima 10 |
| BFF | 50 testes aprovados com `node --test` |
| Frontend | 153 testes aprovados em 36 arquivos e build aprovado |

**Uso atual: desenvolvimento, homologação e demonstração local com base sintética.** A plataforma não foi validada com dados reais de clientes nem publicada em rede.

### Pendências conhecidas

- vincular o pipeline Jenkins aprovado e a referência de delta de cobertura ao SHA final da release;
- registrar a sessão de homologação e o aceite do PO ([SUI-381](Sprints/Sprint4/SUI-381/README.md));
- geração real bem-sucedida na OpenAI: as tentativas de 11 e 12/11 retornaram erro de credencial e, depois, saldo esgotado; os erros foram rastreados e persistidos ([SUI-386](Sprints/Sprint4/SUI-386/README.md));
- a rota de detalhes gerenciais retorna `500` em dois casos para os quais o OpenAPI prevê `403` e `400`;
- endpoint público de geração do gateway e avaliação prévia de risco e custo ainda não existem;
- o módulo `creditos` (AI Credits) possui apenas a estrutura de pacotes;
- explicabilidade dos indicadores e acessibilidade no navegador seguem em aberto.

## Problema

Empresas adotam ferramentas de IA com rapidez, mas frequentemente não possuem uma visão consolidada sobre:

- custos e consumo de tokens;
- produtividade e retorno sobre o investimento;
- diferenças de adoção entre áreas, cargos e colaboradores;
- maturidade organizacional no uso de IA;
- exposição de informações corporativas em ferramentas abertas;
- necessidade de capacitação e boas práticas;
- critérios confiáveis e padronizados para tomada de decisão.

Esse cenário favorece a chamada **Shadow AI**: o uso de ferramentas de IA sem visibilidade, governança ou orientação suficiente por parte da organização.

## Proposta de valor

A plataforma centraliza dados de utilização de IA e os converte em informações acionáveis. A proposta não é apenas medir volume de uso, mas relacionar IA a valor de negócio, eficiência, custo, segurança e desenvolvimento das pessoas.

O produto será projetado para atender diferentes empresas e departamentos, com isolamento de dados por organização e indicadores comparáveis dentro do contexto de cada área ou faixa de cargo.

## Escopo priorizado do MVP

O recorte oficial do MVP está documentado em:

- [Definição e Priorização do Escopo do MVP](docs/product/mvp-scope.md);
- [Backlog Priorizado do MVP](docs/product/backlog-priorizado.md).

Esta seção descreve o escopo a entregar, não uma lista de funcionalidades já concluídas. O estado implementado está resumido acima.

O núcleo obrigatório prioriza:

- organização, autenticação, RBAC e isolamento por empresa;
- ingestão mensal dos 17 CSVs com qualidade, idempotência e rastreabilidade;
- indicadores de adoção, consumo, FinOps, segurança, AI Literacy e produtividade, com comparação entre períodos;
- ROI inicial para equipes de software e AI Maturity Score microssegmentado;
- APIs e dashboards para diretor, gestor e colaborador;
- testes, reconciliação dos indicadores e validação de pelo menos dois ciclos mensais end-to-end com PO e equipe;
- registro e acompanhamento de ações de custo, risco e capacitação.

Gateway com um provedor real, AI Credits básico e recomendações são os primeiros incrementos após o núcleo estar demonstrável. O gateway avaliará risco e custo em toda solicitação, apresentando alertas somente quando houver gatilho; bloqueio automático por orçamento não faz parte da regra provisória. Recursos preditivos, otimização, gamificação avançada, filtros adicionais e histórico privado opcional de conversas permanecem priorizados no backlog, sem bloquear a validação da hipótese principal.

## Visão completa das capacidades do produto

As capacidades abaixo representam a visão funcional completa: nem todas estão implementadas ou pertencem ao recorte essencial do primeiro MVP. A classificação oficial entre Must, Should, Could e Won't now está nos documentos de produto relacionados acima.

### Gestão de organizações e acesso

- cadastro e administração de empresas;
- cadastro de usuários e perfis de acesso;
- autenticação com JWT;
- autorização baseada em papéis (RBAC);
- isolamento dos dados entre empresas;
- bloqueio e tratamento de tentativas inválidas de acesso.

### Ingestão e governança de dados

- importação recorrente dos 17 arquivos CSV previstos no projeto;
- validação de formato, estrutura e qualidade dos dados;
- processamento idempotente, evitando duplicidades;
- rastreabilidade e auditoria das importações;
- registro de erros e rejeições para correção;
- preparação dos dados para análises estatísticas e modelos preditivos.

### Gateway de Inteligência Artificial

- integração funcional com um provedor real de IA;
- arquitetura baseada em adaptadores, preparada para novos provedores;
- registro apenas de metadados, métricas e classificações de risco;
- identificação de possíveis dados sensíveis antes do envio;
- avaliação de risco e custo antes de cada envio;
- alerta educativo somente quando houver gatilho, com explicação do risco ou previsão de estouro do orçamento;
- ausência de bloqueio automático por limite financeiro até decisão do PO e da governança;
- acompanhamento de tokens, modelo utilizado, custo, contexto organizacional e resultado da requisição.

### Dashboards e indicadores

- visão organizacional para diretores;
- visão da área e da equipe para gestores;
- visão individual para colaboradores;
- indicadores de adoção, custo, segurança e produtividade;
- acompanhamento de consumo e distribuição de tokens;
- indicadores de FinOps;
- ROI inicial voltado a equipes de software;
- evolução histórica por empresa, departamento, equipe e colaborador.

### AI Maturity Score

- modelo padrão de maturidade definido pela QSOFT;
- pesos, metas e faixas configuráveis por empresa;
- construção dos indicadores com apoio de análise exploratória e técnicas multivariadas;
- comparação contextual por área, função ou faixa de cargo;
- interpretação dos resultados para apoio à decisão.

### AI Credits e engajamento

- pontos virtuais de reconhecimento por boas práticas;
- níveis, missões e histórico de evolução;
- recomendações de capacitação e melhoria;
- ranking completo acessível somente ao gestor;
- participantes do Top 3 informados apenas sobre a própria posição;
- uso do ranking como indicador complementar, nunca como único critério para decisões sobre pessoas;
- AI Credits sem bloqueio ou restrição de acesso à IA.

### Inteligência analítica e apoio à decisão

- análise exploratória dos dados;
- construção e validação de modelos preditivos;
- previsão de uso, desempenho ou consumo de IA;
- recomendações inteligentes integradas à plataforma;
- modelagem matemática para otimização de recursos;
- simulação de cenários *what-if*;
- alertas e sugestões de ação para gestores e colaboradores.

## Perfis de usuário

Os quatro perfis abaixo estão implementados. O escopo efetivo é sempre imposto pelo backend a partir do JWT.

| Perfil | Papel | Escopo e telas |
| --- | --- | --- |
| Admin Geral do MAESTRO | `PLATFORM_ADMIN` | Plataforma: empresas, pessoas e acessos; consulta indicadores da empresa selecionada, com auditoria. Não recebe ranking nem nomes de colaboradores. |
| Admin da Empresa | `TENANT_ADMIN` | Todos os departamentos da própria empresa: página inicial, métricas, dashboard, recomendações do agente e pesos do ranking. |
| Gestor | `MANAGER` | Somente o departamento ao qual está atribuído: painel e dashboard do departamento, além do próprio uso. |
| Colaborador | `COLLABORATOR` | Somente os próprios dados: painel, detalhes de uso e perfil de uso. |

A área administrativa do frontend reúne Pessoas e acessos, Empresas, Departamentos, Cargos e funções e Pesos do ranking; a área de análises reúne Página inicial, Métricas, Dashboard e Recomendações do agente.

## Arquitetura adotada

O backend utiliza um **monólito modular com Spring Modulith**, organizado por capacidades de negócio. Cada módulo contém suas próprias camadas `interfaces`, `application`, `domain` e `infrastructure`; não se trata de uma divisão global apenas por camadas técnicas.

Os limites estão documentados nos [diagramas C4](docs/architecture/c4/03-modulos-backend.md) e nas [decisões arquiteturais (ADRs)](docs/architecture/adr/README.md). Spring Modulith e ArchUnit verificam dependências permitidas, encapsulamento, camadas e ausência de ciclos no build.

O frontend mantém chamadas diretas à API para autenticação e parte das operações core.
Consultas analíticas de dashboards e ranking passam pelo [BFF](bff/README.md), que também
expõe rotas administrativas e encaminha o JWT à API; o backend continua responsável por RBAC e isolamento multiempresa.

```mermaid
flowchart TD
    B["Frontend React"] -->|"REST/JSON + JWT — dashboards e ranking"| E["BFF Node.js 22 — aplicação separada"]
    B -->|"REST/JSON + JWT — autenticação e operações core"| C["Backend Spring Boot / monólito modular"]
    E -->|"REST/JSON + JWT"| C
    C --> D[("PostgreSQL 17")]
    C -. "Adapter implementado; endpoint público de geração pendente" .-> F["OpenAI Responses API"]
```

Os oito módulos já estruturados em `backend/src/main/java/espm/qsoftaigovernance` são:

| Módulo | Responsabilidade e implementação atual |
| --- | --- |
| `identidade` | Ciclo JWT, refresh/logout, bloqueio de login, auditoria de autenticação e autorização, administração de usuários, pessoas e gerentes, perfil próprio e escopo por empresa e departamento. |
| `organizacao` | Administração de empresas, departamentos, cargos e estrutura organizacional. |
| `ingestao` | Importação CSV com staging, idempotência, versões e histórico; normalização da base tratada; carga inicial dos 17 CSVs. |
| `gatewayia` | Porta independente de fornecedor, adapter da OpenAI, catálogo de modelos autorizados, políticas de IA, alertas e metadados de uso. Endpoint público de geração pendente. |
| `governanca` | Registro e consulta de consumo de IA, consumo da equipe, alertas FinOps, avaliação de utilidade dos registros de uso e rastreio por `traceId`. |
| `metricas` | Métricas `MET-01` a `MET-11`, métricas de segurança, ranking com pesos, adoção por departamento, orçamento executado, uso e custo por modelo, detalhes gerenciais e resultados por tarefa. |
| `creditos` | Apenas a estrutura de pacotes; regras de AI Credits não implementadas. |
| `dashboards` | Perfis de uso de IA, recomendações do agente, diagnóstico de processos e oportunidades por recorrência. |

A organização executável dos pacotes, as responsabilidades das camadas e as regras de dependência estão descritas em [Estrutura Inicial do Monólito Modular](docs/architecture/backend-structure.md).

As entidades JPA, os relacionamentos, as restrições e o procedimento de validação do PostgreSQL estão documentados em [Modelo ORM e esquema físico do MVP](docs/database/orm-schema.md). Os 17 CSVs de referência deram origem a 18 tabelas de negócio, incluindo a associação normalizada `approved_ai_tool_departments`. As migrations `V1` a `V37` estão versionadas em `backend/src/main/resources/db/migration` e incluem autenticação, importações, catálogo e políticas de IA, alertas FinOps, pesos do ranking, avaliações de utilidade, perfis de uso, recomendações e resultados por tarefa.

As convenções da exportação tratada, os valores ausentes e as regras para importação
estão definidos no [Contrato da base definitiva](docs/database/definitive-dataset-contract.md).

> Stack atual do backend: Java 25, Spring Boot 4.1.1, Spring Modulith 2.1.1 e Maven 3.9.12 por meio do Maven Wrapper.

PostgreSQL 17 é o SGBD principal, com Spring Data JPA/Hibernate e Flyway. H2 é utilizado nos testes comuns. O BFF usa Node.js 22 e o frontend usa React, Vite, TypeScript, Tailwind e Zustand, com Vitest e Playwright. Os pipelines analíticos em Python e R ficam em `Sprints/` e `scripts/` e não fazem parte do runtime da aplicação.

## Métricas, ranking e análises

As métricas são consultadas em `GET /api/v1/empresas/{empresaId}/metricas`. Cada resultado informa valor, unidade, período, versão da fórmula, cobertura e estado (`CONCLUSIVO` ou `INCONCLUSIVO`); dado ausente nunca é convertido em zero.

| ID | Indicador |
| --- | --- |
| MET-01 | Chamadas de IA |
| MET-02 | Taxa de usuários ativos |
| MET-03 | Tokens por chamada |
| MET-04 | Taxa de sucesso |
| MET-05 | Custo total em USD |
| MET-06 | Custo por chamada |
| MET-07 | Orçamento consumido |
| MET-08 | Custo sem modelo |
| MET-09 | Uso fora da política |
| MET-10 | Eventos de segurança por 10 mil chamadas |
| MET-11 | Utilidade percebida dos registros de uso |

As métricas de custo (MET-05 a MET-08) só são conclusivas em mês-calendário completo, no escopo da empresa e com faturamento em USD. O ranking por departamento usa MET-03, MET-04 e MET-09 com normalização por z-score e pesos de 1 a 5 definidos pelo Admin da Empresa. Os dashboards comparam o período selecionado (bimestral, trimestral ou semestral) com o período anterior de mesma duração.

Fórmulas, limitações e rastreabilidade estão no [catálogo de métricas do MVP 1](backend/docs/mvp1-metricas-rastreabilidade.md). Componentes analíticos relacionados:

- [perfis descritivos de uso de IA](Sprints/Sprint4/SUI-376/README.md) e sua [publicação](Sprints/Sprint4/SUI-377/README.md);
- [perfil contínuo do colaborador](docs/product/perfil-continuo-uso-ia.md);
- [oportunidades por recorrência](docs/api/oportunidades-recorrencia.md) e [resultados por tarefa](docs/api/resultados-tarefas.md);
- [otimização de licenças](scripts/pesquisa-operacional/otimizacao_licencas.py), uma simulação que não altera dados.

## Entregáveis do semestre

O projeto integra os componentes curriculares do semestre em uma única solução:

| Área | Entregas previstas |
| --- | --- |
| Projeto Integrado IV | Product Vision, hipótese de inovação, backlog, planejamento ágil, MVP integrado, Sprint Reviews, pitch e validação final com a QSOFT. |
| Modelagem e Construção de Software | Documento de visão, requisitos, arquitetura C4, ADRs, monolito modular, TDD, CI/CD, integração final e documentação técnica. |
| Programação Back End | Estrutura da aplicação, APIs, banco de dados, regras de negócio, interface responsiva e integração frontend-backend. |
| Qualidade de Software | Master Test Plan, testes automatizados, métricas de qualidade, processos baseados em CMMI, auditorias PPQA e relatório de melhoria contínua. |
| Estatística Multivariada | Definição de indicadores, preparação dos dados, EDA, técnicas multivariadas, indicador composto e AI Maturity Score. |
| Machine Learning | Preparação dos dados, engenharia de atributos, treinamento, tuning, validação, API de inferência e recomendações. |
| Análise Preditiva | Definição do alvo, construção da base histórica, modelos preditivos, métricas de erro, integração aos dashboards e alertas. |
| Pesquisa Operacional | Função objetivo, restrições, análise multicritério, solver, simulações *what-if* e recomendações de otimização. |
| Marketing Estratégico | Diagnóstico de mercado, benchmarking, SWOT, segmentação, proposta de valor, Business Model Canvas, 7 Ps, lançamento e apresentação executiva. |

## Roadmap

| Etapa | Situação em 16/11/2026 | Entregas |
| --- | --- | --- |
| Sprint 0 — planejamento e direcionamento | Concluída | Base de produto, requisitos, priorização do MVP e documentação arquitetural. |
| Sprint 1 — fundação técnica e APIs core | Concluída | Backend Java 25, oito módulos, entidades ORM, migrations, PostgreSQL e endpoints de consumo de IA; tratamento e análise exploratória da base. |
| Sprint 2 — acesso, ingestão e ambiente | Concluída | Autenticação e RBAC, importação CSV, frontend inicial e ambiente Docker reproduzível. |
| Sprint 3 — métricas e dashboards | Concluída | Motor de métricas, API com período e filtros, ranking, dashboards por perfil, BFF e carga inicial dos 17 CSVs. |
| Sprint 4 — análises, curadoria e homologação | Em fechamento | Perfis de uso, recomendações, oportunidades de processos, revisão SOLID, evidências de testes e homologação integrada. |
| Apresentação final | Prevista para 24/11/2026 | Demonstração do MVP e validação com a QSOFT. |

O Jira é a fonte oficial para responsáveis, critérios de aceite, Definition of Done e andamento de cada tarefa. Este resumo não substitui a aprovação da equipe nem o aceite do PO. A ordenação funcional permanece no [backlog priorizado](docs/product/backlog-priorizado.md).

## Processo de desenvolvimento

Cada tarefa deve ser desenvolvida em uma branch própria e integrada por Pull Request:

```text
Desenvolvimento -> Pull Request -> Code Review -> Testes -> Homologação -> Merge
```

Convenção de branches:

```text
feature/SUI-000-descricao-curta
fix/SUI-000-descricao-curta
test/SUI-000-descricao-curta
docs/SUI-000-descricao-curta
```

Regras principais:

- a branch `main` deve permanecer estável;
- não são permitidos commits diretos na `main`;
- todo merge exige Pull Request e aprovação de outro integrante;
- testes e critérios de aceite devem ser verificados antes do merge;
- alterações devem estar vinculadas à respectiva issue do Jira;
- o histórico deve utilizar mensagens de commit claras e padronizadas.

Exemplos de commits:

```text
feat(auth): implementar autenticação JWT
test(usuario): adicionar testes de RBAC
fix(ingestao): impedir duplicidade no processamento
docs(arquitetura): registrar decisão do gateway de IA
```

## Execução local

O projeto Maven está em `backend`; execute os comandos de build nesse diretório. Nos exemplos com `cd backend`, o ponto de partida é a raiz do repositório. Se já estiver em `backend`, não repita essa mudança de diretório.

### Pré-requisitos

- JDK 25 instalado e disponível no `PATH` ou configurado em `JAVA_HOME`.
- Acesso à internet na primeira execução para baixar o Maven 3.9.12 e as dependências.
- Não é necessário instalar Maven globalmente: utilize o wrapper versionado no repositório.
- PostgreSQL 17 instalado localmente ou Docker com suporte a Compose para executar a aplicação no perfil `dev`.

Confirme a versão do Java:

```powershell
java -version
```

O resultado deve indicar a versão 25. O build é interrompido quando executado com outra versão principal do Java.

### Build e testes do backend

No Windows, execute a partir da raiz do repositório:

```powershell
cd backend
.\mvnw.cmd --version
.\mvnw.cmd clean verify
```

No Linux ou macOS:

```bash
cd backend
chmod +x mvnw
./mvnw --version
./mvnw clean verify
```

O comando `clean verify` remove resultados anteriores, resolve as dependências, compila a aplicação, executa os testes e gera o JAR executável em `backend/target/qsoft-ai-governance.jar`.

Esse build utiliza H2 para os testes comuns e não exige PostgreSQL ativo. Ele não substitui a validação com o SGBD principal, executada pelo perfil de integração descrito abaixo.

Para executar somente os testes comuns, ainda no diretório `backend`:

```powershell
.\mvnw.cmd test
```

### PostgreSQL para desenvolvimento

Na raiz do repositório, crie o arquivo local de configuração **somente se ele ainda não existir**:

```powershell
if (-not (Test-Path -LiteralPath backend/.env)) {
    Copy-Item backend/.env.example backend/.env
}
```

O exemplo já contém credenciais conhecidas e exclusivas para o ambiente Docker local. Revise
`DB_HOST`, `DB_PORT` e `DB_NAME` caso use um PostgreSQL instalado na máquina. Não sobrescreva
um arquivo já configurado e substitua todos os valores de exemplo antes de usar um ambiente
compartilhado.

Escolha uma das alternativas:

- **PostgreSQL local:** utilize um banco e usuário existentes ou siga o [guia de conexão](docs/database/postgresql-connection.md) para criá-los. Não é necessário iniciar o Docker.
- **Docker Compose:** com o Docker ativo e o `.env` preenchido, execute na raiz:

```powershell
docker compose --env-file backend/.env up --build --detach
docker compose --env-file backend/.env ps
```

O Compose completo constrói e inicia PostgreSQL, backend, BFF e frontend, além do serviço `initial-data`, que executa a carga sintética uma única vez. Por padrão, o backend fica em `127.0.0.1:8080`, o BFF em `127.0.0.1:3001` e o frontend em `127.0.0.1:5173`. Para validar health
checks e migrations em uma única execução, use:

```powershell
pwsh ./scripts/environment/Test-Sprint2Environment.ps1
```

O procedimento reproduzível e o diagnóstico de conflitos estão em
[Ambiente Docker reproduzível da Sprint 2](docs/operations/sprint2-docker-environment.md).
Para iniciar somente o banco, acrescente `postgres` ao comando `up`. Se houver conflito de
porta, configure `POSTGRES_PORT`, `BACKEND_PORT`, `BFF_PORT` ou `FRONTEND_PORT` no arquivo local.

O único local adotado para o arquivo é `backend/.env`. O backend encontra esse mesmo arquivo quando é iniciado pela raiz do repositório ou pelo diretório `backend`. Variáveis configuradas no sistema operacional ou na IDE têm precedência.

O procedimento completo, incluindo PostgreSQL instalado localmente, validação e solução de problemas, está em [PostgreSQL — configuração e validação da conexão](docs/database/postgresql-connection.md).

### Inicialização da aplicação

No Windows:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

No Linux ou macOS:

```bash
cd backend
./mvnw spring-boot:run
```

Após a mensagem `Started QsoftAiGovernanceApplication`, consulte [http://127.0.0.1:8080/actuator/health](http://127.0.0.1:8080/actuator/health). O resultado esperado é `{"status":"UP"}`. Encerre a aplicação com `Ctrl+C`.

Também é possível executar o JAR gerado a partir da raiz:

```powershell
java -jar backend/target/qsoft-ai-governance.jar
```

O perfil padrão `dev` utiliza PostgreSQL, executa as migrations Flyway pendentes e valida o esquema com Hibernate (`ddl-auto=validate`). Iniciado dessa forma, o backend não importa os CSVs nem cadastra dados de demonstração; a base sintética é carregada pelo procedimento descrito em [Carga inicial dos 17 CSVs](backend/docs/operations/carga-inicial-17-csvs.md). Os testes comuns utilizam H2 no perfil `test`.

### BFF e frontend

O BFF requer Node.js 22 ou superior:

```powershell
cd bff
npm test
npm start
```

Para o frontend:

```powershell
cd frontend
npm ci
npm test
npm run dev
```

`npm run build` gera os arquivos estáticos e `npm run test:e2e` executa os cenários Playwright. As variáveis de ambiente do BFF estão em [bff/README.md](bff/README.md) e as do frontend em `frontend/.env.example`.

### Validação com PostgreSQL e CI

Com um banco de desenvolvimento/testes disponível e `backend/.env` configurado, execute a partir da raiz:

```powershell
cd backend
.\mvnw.cmd clean verify -Ppostgres-integration
```

No Linux/macOS, utilize `./mvnw clean verify -Ppostgres-integration` dentro de `backend`.

Além dos testes comuns, esse perfil executa:

- `PostgreSqlConnectionIT`: conexão real e persistência/consulta por JPA;
- `ConsumoIaPostgreSqlIT`: integração dos serviços de consumo com o banco;
- `ConsumoIaEndpointPostgreSqlIT`: contrato HTTP de POST/GET sobre PostgreSQL, incluindo gravação, consulta e rejeição de entradas inválidas.

As fixtures são temporárias e não deixam uma base de demonstração pronta para uso. Os relatórios ficam em `backend/target/surefire-reports` e `backend/target/failsafe-reports`. Não execute a suíte contra um banco de produção.

O workflow [Database integration](.github/workflows/database-integration.yml) executa `./mvnw -Ppostgres-integration verify` com Java 25 e PostgreSQL 17 efêmero em PRs e pushes na `main` que alterem `backend/**`, `compose.yaml` ou o próprio workflow. Alterações apenas no README da raiz ou em `docs/**` não disparam esse workflow.

Nenhuma credencial deve ser versionada. Arquivos `.env` devem permanecer ignorados, mantendo apenas `backend/.env.example` sem valores sensíveis.

## Autenticação JWT

O backend expõe `POST /api/login`, `POST /api/refresh` e `POST /api/logout`.
Access tokens duram 15 minutos e refresh tokens duram 7 dias por padrão. O refresh
é opaco, persistido somente como hash e rotacionado a cada renovação.

O primeiro administrador global é criado de forma idempotente quando
`AUTH_BOOTSTRAP_ADMIN_EMAIL` e `AUTH_BOOTSTRAP_ADMIN_PASSWORD` são informados.
A senha deve possuir entre 12 e 72 bytes UTF-8. Essa conta recebe o papel
`PLATFORM_ADMIN`, sem vínculo com empresa, e servirá ao cadastro administrativo
de empresas em endpoint próprio de uma task posterior.

Contas corporativas são criadas com o papel `COLLABORATOR` e podem ser promovidas a
`MANAGER` por um `PLATFORM_ADMIN`. O papel `TENANT_ADMIN` representa o Admin da Empresa. O gerente consulta somente funcionários e consumos
de IA de seu departamento; sua lotação atual é conferida no banco a cada acesso.
Por padrão, cinco falhas em
15 minutos bloqueiam a conta por 15 minutos; limiar, janela e duração são
configuráveis por ambiente. Login, refresh, logout, bloqueios e revogações são
registrados em `authentication_login_events`, sem senhas ou tokens. A consulta
técnica `GET /api/admin/authentication-events` é exclusiva do administrador
global. A regra completa e os filtros estão no
[contrato de autenticação, bloqueio e auditoria](docs/api/autenticacao.md). A matriz
de autorização e os endpoints gerenciais estão no
[contrato de RBAC e isolamento multi-tenant](docs/api/rbac-multi-tenant.md).

O papel e a situação atuais dos usuários corporativos são conferidos no banco nos
limites de tenant. Mudanças administrativas revogam refresh tokens, e tentativas de
autorização negadas são registradas na trilha técnica sem armazenar o JWT.

## Gateway de IA

O backend possui um contrato interno independente de fornecedor e um adapter funcional
para a OpenAI Responses API. Modelo, URL, timeout e credencial são configurados por
ambiente; a chave não possui valor versionado. Cada geração consulta o catálogo de
modelos autorizados da empresa e grava apenas metadados de uso. Ainda não existe endpoint
público para enviar prompts nem avaliação prévia de risco e custo: o adapter é consumido
internamente pelo caso de uso. Contratos, mapeamentos, erros e teste controlado estão
documentados em [Contrato do Gateway de IA](docs/api/gateway-ia.md).

## API de consumo de IA

Base local: `http://127.0.0.1:8080`. As operações passam pela camada de serviço; os controllers adaptam as requisições e respostas HTTP.

| Método e rota | Finalidade | Sucesso |
| --- | --- | --- |
| `POST /api/v1/consumos-ia` | Registrar um consumo com corpo JSON e referências existentes. | `201 Created` com o registro normalizado. |
| `GET /api/v1/consumos-ia/{id}?empresaId=...` | Consultar um consumo na empresa informada. | `200 OK` com a mesma representação do POST. |
| `GET /api/v1/consumos-ia?id=...&empresaId=...` | Alternativa para consultar chaves com caracteres reservados, codificados na URL. | `200 OK` com o registro. |
| `GET /api/v1/consumos-ia?empresaId=...&inicio=...&fim=...&pagina=0&tamanho=20` | Listar consumos por empresa e período, com paginação. | `200 OK` com `itens`, `pagina`, `tamanho`, `totalElementos` e `totalPaginas`. |

O fluxo vertical de importação CSV está disponível em `/api/v1/importacoes`. O upload
cria um lote de staging rastreável; preview, confirmação, cancelamento, resultado e
histórico respeitam o tenant do JWT. Reenvios idênticos geram uma tentativa com status
`DUPLICADO`, sem repetir as linhas ou a carga final. Arquivos corrigidos podem informar
`loteAnteriorId` e recebem uma nova `versaoProcessamento`. O contrato OpenAPI completo está em
[`docs/api/importacoes.openapi.yaml`](docs/api/importacoes.openapi.yaml).

O staging reconhece e valida os 17 tipos de CSV previstos no MVP. A confirmação com
persistência final está implementada para `ai_usage_logs.csv`; os outros 16 tipos ficam
disponíveis para as etapas de persistência específicas de incrementos posteriores.

A listagem exige empresa e período de até **31 dias**, inclui o início e exclui o fim. A página começa em `0`; o tamanho padrão é `20`, com máximo de `100` registros. Uma consulta sem resultados retorna uma página vazia com `200`, não `404`.

POST e GET usam `application/json` e exigem `Authorization: Bearer <access-token>`; erros tratados usam `application/problem+json`, com `type`, `title`, `status`, `detail`, `instance` e `codigo`. Entre os retornos previstos estão `400` para entrada inválida, `401` para token ausente ou inválido, `403` para empresa fora do escopo, `404` para consumo não encontrado, `409` para identificador duplicado e `422` para referências inexistentes ou incompatíveis.

Para a demonstração no Insomnia, prepare referências válidas de empresa, departamento, colaborador, ferramenta e modelo; registre um consumo por POST e consulte-o por GET individual e por período. Os testes automatizados não substituem essa preparação do banco local. O endpoint registra metadados fornecidos pelo cliente: não chama um provedor de IA nem calcula custos.

Payload completo, campos obrigatórios, filtros, limites, exemplos de respostas e testes estão no [Contrato dos endpoints de consumo de IA](docs/api/consumos-ia.md).

## Segurança e privacidade

### Proteções atuais e limite de uso

Os endpoints gerais de consumo continuam disponíveis somente nos perfis `dev` e `test`.
O backend compara o `empresaId` solicitado com o `company_id` do JWT; contas de
outra empresa e o administrador global não acessam dados corporativos por essa API.
O endpoint gerencial de leitura está disponível nos demais perfis, mas exige `MANAGER`
e restringe empresa, departamento e funcionário pelo vínculo persistido. Rotas sem
regra explícita são negadas por padrão, conforme a ADR-005.

### Princípios do MVP

O MVP seguirá os seguintes princípios:

- minimização da coleta de dados;
- no núcleo do MVP, armazenamento de metadados e métricas sem persistência integral de prompts e respostas;
- isolamento de dados entre empresas;
- autenticação e autorização para acesso aos dashboards;
- visibilidade restrita de dados individuais e rankings;
- detecção educativa de possíveis informações sensíveis;
- registros de auditoria para operações críticas;
- uso responsável dos indicadores, sem transformar a IA no único critério de avaliação de pessoas.

Um histórico privado e opcional para reutilização de conversas pelo próprio colaborador permanece como ideia futura. Antes de implementá-lo, a equipe deverá revisar a ADR de dados sensíveis e definir consentimento, criptografia, retenção, exclusão, isolamento e aderência à LGPD.

## Fora do escopo do MVP

- integração funcional simultânea com múltiplos provedores de IA;
- integrações corporativas em tempo real com todas as ferramentas utilizadas pelos clientes;
- armazenamento obrigatório, irrestrito ou sem consentimento de prompts, respostas e conversas privadas;
- bloqueios punitivos baseados em AI Credits ou desempenho;
- benchmark público entre empresas concorrentes;
- aplicativo móvel;
- plataforma completa de cursos ou LMS;
- ROI genérico e validado para todos os setores econômicos;
- funcionalidades de Green AI.

## Equipe

| Integrante | Responsabilidades no projeto |
| --- | --- |
| Gustavo Santos Abreu | Product Owner e Analista de Dados |
| Rodrigo Naohan Rodrigues Neiland | Scrum Master e Tech Lead |
| Betina Volpi Nazário | UX/UI |
| Ícaro Dias Marculino | Implementador e Tester |

## Contexto acadêmico

Este repositório faz parte do Projeto Integrado IV do curso de Ciência de Dados e Negócios da ESPM. A solução é desenvolvida como projeto acadêmico em parceria com a QSOFT, reunindo conhecimentos de produto, marketing, engenharia de software, qualidade, estatística, Machine Learning, análise preditiva e pesquisa operacional.
