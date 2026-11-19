# Architecture Decision Records — MVP

## Objetivo

Este diretório contém os Architecture Decision Records (ADRs) da Plataforma Corporativa de Governança e Eficiência no Uso de IA. Cada ADR registra uma decisão relevante, o contexto que a motivou, as alternativas avaliadas, a justificativa, as consequências, os riscos e a relação com os diagramas C4.

Os ADRs complementam, sem substituir:

- o [Diagrama de Contexto — C4 Nível 1](../c4/01-contexto.md);
- o [Diagrama de Containers — C4 Nível 2](../c4/02-container.md);
- o [Diagrama dos Módulos do Backend](../c4/03-modulos-backend.md).

## Modelo oficial

Novos ADRs devem utilizar o arquivo [ADR-000-modelo.md](ADR-000-modelo.md). As seções obrigatórias são:

1. metadados e status;
2. contexto;
3. direcionadores da decisão;
4. decisão;
5. alternativas consideradas;
6. justificativa técnica e de negócio;
7. consequências positivas e negativas;
8. riscos e mitigações;
9. relação com a arquitetura C4;
10. critérios de conformidade;
11. histórico de revisão.

## Convenções

- Um ADR registra somente uma decisão principal.
- O nome segue o padrão `ADR-NNN-descricao-curta.md`.
- O número é sequencial e não deve ser reutilizado.
- Um ADR aceito não é apagado nem reescrito para esconder a decisão anterior.
- Mudanças relevantes criam um novo ADR que substitui o anterior.
- Correções editoriais e links podem atualizar o ADR existente sem alterar seu significado.
- Alternativas rejeitadas devem permanecer documentadas.
- Afirmações sobre a arquitetura devem ser consistentes com os diagramas C4.
- O responsável pelo Pull Request deve solicitar revisão de pelo menos outro integrante.

## Estados permitidos

| Status | Significado |
| --- | --- |
| Proposto | A decisão está em discussão e ainda pode mudar. |
| Aceito | A decisão foi adotada para o escopo indicado. |
| Rejeitado | A proposta foi avaliada e não será adotada. |
| Substituído | Um ADR posterior tomou seu lugar. |
| Obsoleto | A decisão deixou de se aplicar e não possui substituição direta. |

## Índice das decisões

| ADR | Decisão | Status | Relação principal com C4 |
| --- | --- | --- | --- |
| [ADR-001](ADR-001-monolito-modular.md) | Monólito modular com Spring Modulith e camadas internas | Aceito | Limite interno da API e módulos do backend |
| [ADR-002](ADR-002-spring-boot-backend.md) | Java 25, Spring Boot 4.1.1 e Spring Modulith 2.1.1 | Aceito | Container API de Negócio |
| [ADR-003](ADR-003-postgresql.md) | PostgreSQL como banco principal do MVP | Aceito | Container Banco de Dados |
| [ADR-004](ADR-004-python-etl-analytics.md) | Python para ETL e Analytics em lote | Aceito | Container Pipeline de ETL e Analytics |
| [ADR-005](ADR-005-autenticacao-jwt-rbac.md) | JWT, Spring Security e RBAC | Aceito | Relação Aplicação Web–API e módulo Identidade e Acesso |
| [ADR-006](ADR-006-integracao-provedores-ia.md) | Gateway e adaptadores para provedores de IA | Aceito | Relação API–Provedor de IA e módulo Gateway de IA |
| [ADR-007](ADR-007-privacidade-dados-ia.md) | Minimização de dados e proteção de conteúdo sensível | Aceito | Gateway de IA, Governança e FinOps e metadados |
| [ADR-008](ADR-008-comunicacao-api-rest.md) | REST/JSON sobre HTTPS para frontend e API | Aceito | Relação Aplicação Web–API de Negócio |
| [ADR-009](ADR-009-react-frontend.md) | React para a Aplicação Web | Aceito | Container Aplicação Web |
| [ADR-010](ADR-010-modulo-aprendizado.md) | Módulo de aprendizado e leitura de sinais persistidos | Proposto | Módulos da API de Negócio |

## Processo de criação e revisão

1. Copiar o modelo para o próximo número disponível.
2. Preencher todas as seções obrigatórias.
3. Relacionar explicitamente a decisão aos diagramas C4.
4. Conferir se tecnologias, limites e relacionamentos usam os mesmos nomes do C4.
5. Abrir Pull Request vinculado à task do Jira.
6. Solicitar revisão de pelo menos outro integrante.
7. Resolver os comentários e registrar o revisor no histórico.
8. Integrar o ADR somente após aprovação.

## Matriz de cobertura da T2.2

| Decisão mínima | ADR |
| --- | --- |
| Estilo arquitetural | ADR-001 |
| Tecnologia de backend | ADR-002 |
| Banco de dados | ADR-003 |
| Comunicação por API | ADR-008 |
| Autenticação e autorização | ADR-005 |
| Integração com provedor de IA | ADR-006 |
| Metadados e dados sensíveis | ADR-007 |
| Processamento analítico | ADR-004 |
| Tecnologia de frontend | ADR-009 |

## Revisão desta entrega

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão no Pull Request |
