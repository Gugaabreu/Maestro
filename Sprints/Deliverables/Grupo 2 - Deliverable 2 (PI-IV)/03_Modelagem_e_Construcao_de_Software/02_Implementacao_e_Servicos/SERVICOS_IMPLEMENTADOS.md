# Implementação da arquitetura e serviços relevantes

## Serviços executáveis no repositório

| Serviço | Tecnologia | Responsabilidade | Evidência de execução/configuração |
| --- | --- | --- | --- |
| Backend | Java 25, Spring Boot e Spring Modulith | APIs, autenticação JWT, RBAC, isolamento multiempresa, métricas, ingestão e persistência. | `backend/`, migrations Flyway, testes Maven e `compose.yaml`. |
| BFF de dashboards | Node.js 22 | Valida período permitido, encaminha JWT e consulta a API de métricas; não calcula métricas nem acessa o banco. | `bff/`, testes Node e `compose.yaml`. |
| Frontend | React | Interface e dashboards; operações core e consultas integradas aos serviços internos. | `frontend/`, testes e build no Jenkinsfile. |
| PostgreSQL | PostgreSQL 17 | Persistência transacional, dados tratados, métricas e auditoria. | `compose.yaml`, migrations e workflow `database-integration.yml`. |

## Padrões aplicados

- Monólito modular por domínio, com módulos Spring Modulith.
- Camadas internas `interfaces`, `application`, `domain` e `infrastructure`.
- Portas e adaptadores para persistência e integrações externas.
- REST/JSON sobre HTTPS e JWT para operações autenticadas.
- RBAC e isolamento multiempresa impostos no backend.
- Migrations Flyway, PostgreSQL e testes de integração.

## Itens explicitamente planejados

O pipeline de ETL/Analytics em Python está definido pela ADR-004, mas ainda não possui módulo executável no repositório. Machine Learning e Pesquisa Operacional dependem de contratos e módulos próprios antes de uma integração funcional. Essa distinção também está registrada no C4 atualizado para não confundir arquitetura planejada com serviço já executável.
