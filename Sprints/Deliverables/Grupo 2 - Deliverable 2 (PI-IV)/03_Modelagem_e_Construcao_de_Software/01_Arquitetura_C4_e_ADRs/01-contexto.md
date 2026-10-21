# Diagrama de Contexto — C4 Nível 1

> **Versão:** 1.1<br>
> **Atualizado em:** 21/10/2026<br>
> **Status:** Pronto para revisão da equipe<br>
> **Fonte editável:** este arquivo Markdown<br>
> **Exportação:** [01-contexto.svg](exports/01-contexto.svg)

## Objetivo e escopo

Este diagrama apresenta a **Plataforma Corporativa de Governança e Eficiência no Uso de IA** como o sistema de interesse. Ele identifica os perfis que utilizam a plataforma, os sistemas externos do MVP e as principais relações de negócio, sem detalhar containers ou módulos internos.

## Diagrama

```mermaid
flowchart LR
    subgraph pessoas["Pessoas"]
        direction TB
        colaborador["Colaborador<br/>Acompanha uso, alertas, recomendações e AI Credits"]
        gestor["Gestor<br/>Acompanha equipe, custos, riscos e maturidade"]
        diretor["Diretor / Administrador<br/>Administra acessos e analisa indicadores corporativos"]
    end

    plataforma["Sistema de interesse<br/><b>Plataforma de Governança de IA</b><br/>Centraliza dados, controla acessos, calcula indicadores<br/>e intermedeia o uso corporativo de IA"]

    subgraph externos["Sistemas externos"]
        direction TB
        fontes["Fontes corporativas de dados<br/>17 arquivos CSV do MVP"]
        provedor["Provedor externo de IA<br/>Processamento de solicitações autorizadas"]
    end

    colaborador -->|"Usa IA e consulta dados pessoais<br/>HTTPS"| plataforma
    gestor -->|"Acompanha equipe e indicadores<br/>HTTPS"| plataforma
    diretor -->|"Administra e consulta a visão corporativa<br/>HTTPS"| plataforma
    plataforma -->|"Importa dados corporativos<br/>CSV em lote"| fontes
    plataforma -->|"Solicitações, respostas e metadados<br/>HTTPS/API"| provedor

    classDef person fill:#e8f1fb,stroke:#1f5f99,color:#17324d,stroke-width:1px
    classDef system fill:#dceeff,stroke:#0b67b2,color:#11324d,stroke-width:2px
    classDef external fill:#f2f2f2,stroke:#666,color:#222,stroke-width:1px

    class colaborador,gestor,diretor person
    class plataforma system
    class fontes,provedor external
```

## Legenda C4

- **Pessoa:** perfil humano que utiliza o sistema.
- **Sistema:** sistema de interesse sob responsabilidade da equipe.
- **Sistema externo:** software ou fonte de dados fora do limite de responsabilidade da plataforma.
- **Relacionamento:** interação nomeada, acompanhada do protocolo ou formato quando aplicável.

## Pessoas e sistemas

| Elemento | Tipo C4 | Responsabilidade |
| --- | --- | --- |
| Colaborador | Pessoa | Utilizar o gateway de IA e consultar informações individuais, alertas, recomendações, evolução e AI Credits. |
| Gestor | Pessoa | Acompanhar sua área e equipe, incluindo consumo, custos, riscos, maturidade, ranking e capacitação. |
| Diretor/Administrador | Pessoa | Administrar organizações e acessos e analisar indicadores corporativos, ROI, FinOps, maturidade e riscos. |
| Plataforma de Governança de IA | Sistema de interesse | Consolidar dados, aplicar governança, produzir indicadores e oferecer acesso controlado a IA. |
| Fontes corporativas de dados | Sistema externo | Disponibilizar os 17 arquivos CSV previstos para ingestão e análise. |
| Provedor externo de IA | Sistema externo | Executar as solicitações encaminhadas pelo gateway e fornecer resposta e metadados técnicos. |

## Limites e decisões representadas

- A plataforma é o único sistema de interesse deste nível.
- Pessoas e sistemas externos permanecem fora do limite lógico da plataforma.
- A autenticação e a autorização são responsabilidades internas da plataforma no MVP.
- O frontend não se integra diretamente ao provedor externo.
- O conteúdo integral de prompts e respostas não é persistido por padrão; somente metadados autorizados são registrados.
- Os detalhes internos são apresentados no [Diagrama de Containers — C4 Nível 2](02-container.md).

## Decisões arquiteturais relacionadas

- [ADR-005 — Autenticação JWT e RBAC](../adr/ADR-005-autenticacao-jwt-rbac.md)
- [ADR-006 — Integração extensível com provedores de IA](../adr/ADR-006-integracao-provedores-ia.md)
- [ADR-007 — Privacidade dos dados de IA](../adr/ADR-007-privacidade-dados-ia.md)

## Histórico de revisão

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão |
| 21/10/2026 | 1.1 | Equipe Ananditos | A definir | Contexto revisado em conjunto com os containers: BFF é detalhe interno do sistema e o pipeline analítico permanece planejado. |

## Critérios atendidos

- Usuários e sistemas externos identificados.
- Sistema de interesse e relacionamentos nomeados.
- Responsabilidades dos elementos descritas.
- Fonte Mermaid renderizável e exportação SVG associada.
