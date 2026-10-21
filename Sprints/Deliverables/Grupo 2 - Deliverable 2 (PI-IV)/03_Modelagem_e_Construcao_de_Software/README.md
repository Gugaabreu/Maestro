# Deliverable 2 — Modelagem e Construção de Software

## Projeto

MAESTRO — Plataforma de Governança, Maturidade e Valor no Uso de IA.

- Repositório: <https://github.com/DPFNeiland/Projeto-Integrado-IV>
- Evidências organizadas em: 21/10/2026.
- Fonte de verdade da evolução: repositório GitHub, histórico de Pull Requests e Jira.

## Mapa dos entregáveis

| Entregável avaliado | Evidência neste pacote | Evidência complementar no repositório |
| --- | --- | --- |
| Definição da arquitetura e padrões arquiteturais | `01_Arquitetura_C4_e_ADRs/`, incluindo ADRs e `backend-structure.md`. | `backend/src/test/java/.../LayerArchitectureTests.java` e `QsoftAiGovernanceApplicationTests.java`. |
| Modelo C4 atualizado e decisões justificadas | `01-contexto.md`, `02-container.md`, `03-modulos-backend.md` e as exportações prontas para leitura `01-contexto.pdf`, `02-container.pdf` e `03-modulos-backend.pdf`. | As fontes Mermaid e os SVGs são versionados; os diagramas registram BFF, API, PostgreSQL e o pipeline analítico planejado. |
| Implementação da arquitetura e serviços relevantes | `02_Implementacao_e_Servicos/README_REPOSITORIO.md`. | `backend/`, `bff/`, `frontend/`, migrations Flyway, testes e `compose.yaml`. |
| Evidências da aplicação de TDD | `03_Qualidade_e_TDD/EVIDENCIAS_TDD.md`, testes arquiteturais e relatórios de qualidade. | Histórico de commits e testes automatizados do backend/BFF/frontend. |
| Pipeline de Integração Contínua | `04_Integracao_Continua/`. | Jenkins e GitHub Actions executam build, testes, integração PostgreSQL, ambiente Docker e quality gates JaCoCo. |
| Implementação ou planejamento da inovação por sprint | `05_Inovacao_por_Sprint/`. | Contrato das métricas, backlog priorizado e evidências da Sprint 3. |
| Link do repositório GitHub com evolução | Este documento e o link acima. | <https://github.com/DPFNeiland/Projeto-Integrado-IV> |

## Leitura recomendada para avaliação

1. Começar pelos PDFs C4 de contexto, containers e módulos do backend; em seguida, consultar as ADRs 001, 004, 005 e 008.
2. Consultar `EVIDENCIAS_TDD.md` e os testes/regras de qualidade associados.
3. Examinar Jenkinsfile e workflows de CI.
4. Conferir a hipótese de inovação, backlog e contrato reproduzível das métricas do MVP 1.

## Observação de rastreabilidade

Este pacote contém cópias de documentos para submissão. O repositório GitHub é a fonte de verdade para código, histórico, Pull Requests e versões mais recentes dos documentos.
