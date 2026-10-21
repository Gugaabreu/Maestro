# Diagrama de Containers — C4 Nível 2

> **Versão:** 1.2<br>
> **Atualizado em:** 21/10/2026<br>
> **Status:** Pronto para revisão da equipe<br>
> **Fonte editável:** este arquivo Markdown<br>
> **Exportação:** [02-container.svg](exports/02-container.svg)

## Objetivo e escopo

Este diagrama detalha os containers que formam a **Plataforma de Governança de IA**, suas responsabilidades, tecnologias principais e integrações. Pessoas e sistemas externos são posicionados fora do limite da plataforma.

## Diagrama

```mermaid
flowchart TB
    subgraph pessoas["Pessoas"]
        direction LR
        colaborador["Colaborador"]
        gestor["Gestor"]
        diretor["Diretor / Administrador"]
    end

    subgraph plataforma["Limite do sistema — Plataforma de Governança de IA"]
        direction LR
        frontend["Aplicação Web<br/><b>React</b><br/>Interface responsiva"]
        bff["BFF de Dashboards<br/><b>Node.js 22</b><br/>Encaminha JWT; não calcula métricas"]
        backend["API de Negócio<br/><b>Java 25 + Spring Boot 4.1.1</b><br/>Spring Modulith 2.1.1 — camadas por módulo"]
        analytics["Pipeline de ETL e Analytics<br/><b>Python + Pandas</b><br/>Planejado — ainda não executável no repositório"]
        banco[("Banco de Dados<br/><b>PostgreSQL</b><br/>Dados, métricas e auditoria")]

        frontend -->|"Login e operações core<br/>REST/JSON + JWT"| backend
        frontend -->|"Dashboards<br/>REST/JSON + JWT"| bff
        bff -->|"Consulta de métricas<br/>REST/JSON + JWT encaminhado"| backend
        backend -->|"Dados transacionais<br/>SQL/JPA"| banco
        analytics -. "Publicação futura de dados tratados e indicadores<br/>SQL" .-> banco
    end

    subgraph externos["Sistemas externos"]
        direction LR
        fontes["Arquivos CSV / Fontes corporativas<br/>Dados brutos do MVP"]
        provedor["API do provedor externo de IA<br/>Respostas e metadados de consumo"]
    end

    colaborador -->|"Uso de IA e visão pessoal<br/>HTTPS"| frontend
    gestor -->|"Equipe, custos, riscos e maturidade<br/>HTTPS"| frontend
    diretor -->|"Administração e visão corporativa<br/>HTTPS"| frontend
    analytics -->|"Importa e valida<br/>CSV em lote"| fontes
    backend -->|"Solicitações, respostas e metadados<br/>Gateway de IA / HTTPS API"| provedor

    classDef person fill:#e8f1fb,stroke:#1f5f99,color:#17324d,stroke-width:1px
    classDef container fill:#dceeff,stroke:#0b67b2,color:#11324d,stroke-width:1.5px
    classDef planned fill:#f5f5f5,stroke:#777,color:#444,stroke-width:1px,stroke-dasharray: 5 5
    classDef database fill:#e9eef8,stroke:#4f6387,color:#23314a,stroke-width:1.5px
    classDef external fill:#f2f2f2,stroke:#666,color:#222,stroke-width:1px

    class colaborador,gestor,diretor person
    class frontend,bff,backend container
    class analytics planned
    class banco database
    class fontes,provedor external
```

## Legenda C4

- **Pessoa:** perfil humano que utiliza a plataforma.
- **Container:** aplicação ou unidade executável com responsabilidade e tecnologia próprias.
- **Banco de dados:** armazenamento persistente utilizado pelos containers.
- **Sistema externo:** dependência fora do limite da plataforma.
- **Relacionamento:** comunicação nomeada, acompanhada do protocolo ou formato.

## Containers e responsabilidades

| Container | Responsabilidades principais | Tecnologias |
| --- | --- | --- |
| Aplicação Web | Interface responsiva, autenticação e operações core; consulta dashboards pelo BFF. | React. |
| BFF de Dashboards | Receber consultas de dashboard, validar o período permitido, encaminhar o Bearer token e propagar respostas seguras da API. Não calcula métricas, não acessa banco nem concede autorização. | Node.js 22. |
| API de Negócio | API REST, regras de negócio, JWT/RBAC, isolamento por empresa, auditoria, persistência transacional e integração com IA. | Java 25, Spring Boot 4.1.1, Spring Modulith 2.1.1, Spring Web, Spring Security, Spring Data JPA e Bean Validation. |
| Pipeline de ETL e Analytics | Arquitetura planejada para leitura dos CSVs, validação, limpeza, padronização, cálculo e publicação de resultados analíticos. Ainda não há módulo executável no repositório. | Python, Pandas e Scikit-learn quando aplicável. |
| Banco de Dados | Dados organizacionais, usuários, auditoria, metadados de IA, custos, métricas, maturidade e resultados analíticos. | PostgreSQL. |

## Integrações e protocolos

| Origem | Destino | Finalidade | Protocolo/formato |
| --- | --- | --- | --- |
| Pessoas | Aplicação Web | Usar as funcionalidades permitidas pelo perfil. | HTTPS |
| Aplicação Web | API de Negócio | Executar login e operações core autenticadas. | REST/JSON sobre HTTPS + JWT |
| Aplicação Web | BFF de Dashboards | Solicitar dashboards por perfil. | REST/JSON sobre HTTPS + JWT |
| BFF de Dashboards | API de Negócio | Encaminhar consulta de métricas e o JWT original; a API impõe RBAC e isolamento. | REST/JSON sobre HTTPS + JWT |
| API de Negócio | Banco de Dados | Consultar e persistir dados transacionais e analíticos. | SQL por JPA |
| Pipeline de ETL e Analytics | Fontes corporativas | Ler e validar os arquivos de entrada. | CSV em lote |
| Pipeline de ETL e Analytics | Banco de Dados | Publicar dados tratados e indicadores após processamento válido. | SQL |
| API de Negócio | Provedor externo de IA | Encaminhar solicitações após autenticação e análise de risco. | HTTPS/API |
| Provedor externo de IA | API de Negócio | Retornar resposta e metadados de consumo ou falha. | HTTPS/API |

## Limites e regras arquiteturais

- A Aplicação Web, a API, o pipeline analítico e o PostgreSQL pertencem ao limite da plataforma.
- O BFF é um container separado para dashboards. Ele não é fonte de autorização: encaminha o JWT e a API Spring Boot impõe RBAC e isolamento multiempresa.
- O pipeline Python permanece uma decisão arquitetural planejada conforme o ADR-004; não é serviço executável no compose atual.
- Quando implementado, o pipeline executará em lote e trocará dados com a API por dados publicados no PostgreSQL; não haverá chamada Python durante requisições HTTP comuns.
- O Gateway de IA é um módulo interno da API e o único ponto autorizado de acesso ao provedor externo.
- O Spring Modulith define e verifica os módulos de negócio; cada módulo organiza internamente suas camadas de apresentação, aplicação, domínio e infraestrutura.
- O frontend não acessa diretamente o banco de dados nem o provedor de IA.
- O PostgreSQL é compartilhado fisicamente, mas cada tabela deve possuir um módulo proprietário.
- O limite interno do monólito é detalhado no [Diagrama dos Módulos do Backend](03-modulos-backend.md).

## Tecnologias confirmadas para o MVP

- **Frontend:** React.
- **Backend:** Java 25, Spring Boot 4.1.1 e Spring Modulith 2.1.1.
- **Banco de dados do MVP:** PostgreSQL.
- **BFF de dashboards:** Node.js 22.
- **ETL e Analytics planejado:** Python e Pandas, com Scikit-learn quando aplicável.

Essas tecnologias e seus impactos estão documentados nos ADRs relacionados abaixo. O [índice de ADRs](../adr/README.md) mantém a matriz completa de decisões do MVP.

## Decisões arquiteturais relacionadas

- [ADR-001 — Monólito modular](../adr/ADR-001-monolito-modular.md)
- [ADR-002 — Spring Boot no backend](../adr/ADR-002-spring-boot-backend.md)
- [ADR-003 — PostgreSQL](../adr/ADR-003-postgresql.md)
- [ADR-004 — Python para ETL e Analytics](../adr/ADR-004-python-etl-analytics.md)
- [ADR-005 — Autenticação JWT e RBAC](../adr/ADR-005-autenticacao-jwt-rbac.md)
- [ADR-006 — Integração com provedores de IA](../adr/ADR-006-integracao-provedores-ia.md)
- [ADR-007 — Privacidade e minimização dos dados de IA](../adr/ADR-007-privacidade-dados-ia.md)
- [ADR-008 — Comunicação REST/JSON sobre HTTPS](../adr/ADR-008-comunicacao-api-rest.md)
- [ADR-009 — React na Aplicação Web](../adr/ADR-009-react-frontend.md)

## Histórico de revisão

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão |
| 31/08/2026 | 1.1 | Equipe Ananditos | A definir | Incluídos Spring Modulith e camadas internas por módulo |
| 21/10/2026 | 1.2 | Equipe Ananditos | A definir | Incluído BFF de dashboards e separado o pipeline analítico planejado dos containers executáveis. |

## Critérios atendidos

- Containers, responsabilidades e tecnologias principais identificados.
- Limite da plataforma e sistemas externos representados.
- Protocolos, integrações e relacionamentos nomeados.
- Gateway de IA explicitado como módulo interno da API.
- BFF de dashboards, encaminhamento de JWT e responsabilidade final da API pelo RBAC explicitados.
- Pipeline analítico identificado como planejado, sem afirmar execução inexistente.
- Spring Modulith e organização em camadas por módulo explicitados.
- Fonte Mermaid renderizável e exportação SVG associada.
