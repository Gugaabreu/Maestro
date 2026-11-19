# Limites e Módulos do Backend — Complemento ao C4 Nível 2

> **Versão:** 1.3<br>
> **Atualizado em:** 19/11/2026<br>
> **Status:** Pronto para revisão da equipe<br>
> **Fonte editável:** este arquivo Markdown<br>
> **Exportação:** [03-modulos-backend.svg](exports/03-modulos-backend.svg)

## Objetivo e escopo

Este diagrama complementar apresenta os limites internos da **API Spring Boot com Spring Modulith**, adotada como monólito modular. Ele identifica os módulos de negócio, suas camadas internas, dependências permitidas e os elementos da plataforma que permanecem fora do monólito. O bloco tracejado de Aprendizado indica a proposta registrada no ADR-010.

## Diagrama

```mermaid
flowchart TB
    colaborador["Colaborador"]
    gestor["Gestor"]
    diretor["Diretor / Administrador"]
    provedor["Sistema externo<br/>Provedor de IA"]

    subgraph plataforma["Limite do sistema — Plataforma de Governança de IA"]
        direction TB

        frontend["Aplicação Web<br/>React"]
        bff["BFF de Dashboards<br/>Node.js 22 — encaminha JWT"]

        subgraph backend["Limite interno — Java 25 + Spring Boot 4.1.1<br/>Spring Modulith 2.1.1 / Monólito Modular"]
            direction TB

            identidade["Identidade e Acesso<br/>JWT, RBAC, usuários e perfis"]
            organizacao["Organização<br/>Empresas, áreas, equipes e colaboradores"]
            ingestao["Ingestão de Dados<br/>Lotes, idempotência, validação e rastreabilidade"]
            gateway["Gateway de IA<br/>Risco, AiProvider, adaptadores e metadados"]
            governanca["Governança e FinOps<br/>Consumo, tokens, custos, riscos e auditoria"]
            metricas["Métricas e Maturidade<br/>KPIs, ROI, AI Literacy e Maturity Score"]
            creditos["AI Credits<br/>Pontos, níveis, missões e ranking"]
            dashboards["Dashboards e Relatórios<br/>Consultas por perfil e recomendações"]
            aprendizado["Aprendizado — planejado<br/>Microlearning, progresso e avaliação"]

            camadas["Camadas internas de cada módulo<br/>Apresentação → Aplicação → Domínio ← Infraestrutura<br/>Fronteiras verificadas no build"]
            persistencia["Persistência modular<br/>Repositórios privados e propriedade lógica das tabelas"]
        end

        analytics["Pipeline de ETL e Analytics<br/>Python — planejado, processo em lote"]
        banco[("PostgreSQL<br/>Banco físico compartilhado")]
    end

    colaborador -->|"Usa funcionalidades autorizadas"| frontend
    gestor -->|"Consulta equipe e indicadores"| frontend
    diretor -->|"Administra acessos e consulta visão corporativa"| frontend

    frontend -->|"Login e operações core"| identidade
    frontend -->|"Uso corporativo de IA"| gateway
    frontend -->|"Dashboards, consultas e relatórios"| bff
    bff -->|"Consulta de métricas com JWT encaminhado"| metricas
    bff -. "Jornada de microlearning com JWT" .-> aprendizado

    gateway -->|"Valida identidade e permissões"| identidade
    gateway -->|"Obtém contexto da empresa e do usuário"| organizacao
    gateway -->|"Publica consumo, custo e classificação de risco"| governanca
    gateway -->|"HTTPS pelo adaptador AiProvider"| provedor

    ingestao -->|"Associa lotes e registros à organização"| organizacao
    metricas -->|"Consulta estrutura organizacional"| organizacao
    creditos -->|"Consome eventos e indicadores aprovados"| metricas
    dashboards -->|"Consulta KPIs, ROI e maturidade"| metricas
    dashboards -->|"Consulta custos, consumo, risco e auditoria"| governanca
    dashboards -->|"Consulta evolução e ranking conforme o perfil"| creditos

    aprendizado -. "Identidade e escopo" .-> identidade
    aprendizado -. "Indicadores e estados da métrica" .-> metricas
    aprendizado -. "Orçamento (ML-I02)" .-> governanca
    aprendizado -. "Ocorrências de segurança e geração prévia" .-> gateway

    analytics -. "Publicará dados tratados e indicadores" .-> banco
    persistencia -->|"SQL; cada módulo acessa apenas seus repositórios"| banco

    classDef pessoa fill:#e8f1fb,stroke:#1f5f99,color:#17324d,stroke-width:1px
    classDef externo fill:#f4f4f4,stroke:#666,color:#222,stroke-width:1px
    classDef container fill:#e7f6ec,stroke:#2d7a46,color:#173c24,stroke-width:1px
    classDef planned fill:#f5f5f5,stroke:#777,color:#444,stroke-width:1px,stroke-dasharray: 5 5
    classDef modulo fill:#fff3d6,stroke:#a66b00,color:#4a3300,stroke-width:1px
    classDef regra fill:#f2eafa,stroke:#7751a8,color:#34224d,stroke-width:1px
    classDef database fill:#e9eef8,stroke:#4f6387,color:#23314a,stroke-width:1px

    class colaborador,gestor,diretor pessoa
    class provedor externo
    class frontend,bff container
    class analytics,aprendizado planned
    class identidade,organizacao,ingestao,gateway,governanca,metricas,creditos,dashboards modulo
    class camadas,persistencia regra
    class banco database
```

## Módulos e responsabilidades

| Módulo | Responsabilidades | Dados sob sua propriedade lógica |
| --- | --- | --- |
| Identidade e Acesso | Autenticação, emissão e validação de JWT, RBAC, usuários, perfis e autorização. | Usuários, credenciais protegidas, papéis, permissões e sessões/tokens quando aplicável. |
| Organização | Empresas, departamentos, equipes, colaboradores e isolamento lógico por organização. | Empresas, áreas, equipes, vínculos e contexto organizacional. |
| Ingestão de Dados | Registro de lotes, validação, idempotência, rejeições, erros e rastreabilidade das importações. | Lotes, arquivos recebidos, ocorrências de validação e histórico de processamento. |
| Gateway de IA | Análise de risco, abstração `AiProvider`, adaptador do fornecedor, timeouts, falhas e coleta de metadados. | Solicitações autorizadas, status técnico e metadados permitidos de uso. |
| Governança e FinOps | Consumo, tokens, custos, orçamento, classificação de risco e auditoria do uso de IA. | Consumo, custos, orçamentos, riscos e eventos de auditoria relacionados. |
| Métricas e Maturidade | KPIs, ROI, AI Literacy, AI Maturity Score, metas, pesos, versões de fórmula e histórico. | Indicadores, metas, scores, parâmetros e histórico de cálculo. |
| AI Credits | Pontos, níveis, missões, evolução, reconhecimento e regras de visibilidade do ranking. | Créditos, missões, níveis e histórico de pontuação. |
| Dashboards e Relatórios | Modelos de consulta para colaborador, gestor e diretor, relatórios e recomendações. | Projeções ou modelos de leitura quando necessários; não assume propriedade dos dados transacionais dos demais módulos. |
| Aprendizado (planejado) | Curadoria, oferta de microlearning, progresso, desafios e avaliação por perfil. | Catálogo, lições publicadas, ofertas, progresso e resultados estruturados. |

## Camadas internas

Cada módulo adotará suas próprias camadas sem expor detalhes internos aos demais. O Spring Modulith reconhece e verifica as fronteiras entre módulos; o ArchUnit complementa essa verificação impondo o fluxo permitido entre as camadas internas.

| Camada | Responsabilidade |
| --- | --- |
| Apresentação | Controllers REST, DTOs de entrada e saída e validação do formato das requisições. |
| Aplicação | Casos de uso, coordenação de transações, portas públicas e publicação/consumo de eventos internos. |
| Domínio | Entidades, objetos de valor, regras e serviços de domínio. |
| Infraestrutura | Implementações de repositórios, persistência, adaptadores externos e configuração técnica. |

## Regras de dependência

- Um módulo não acessa diretamente entidades ou repositórios internos de outro módulo.
- A comunicação ocorre por serviços públicos, interfaces ou eventos internos.
- Dependências circulares não são permitidas.
- O build executa `ApplicationModules.verify()` para validar o grafo e o encapsulamento dos módulos.
- Apresentação depende de Aplicação; Aplicação coordena o Domínio; Infraestrutura implementa portas definidas pelas camadas internas.
- O Domínio não depende das camadas de Apresentação ou Infraestrutura.
- Cada tabela possui um único módulo proprietário.
- O banco é compartilhado fisicamente, mas a propriedade e a manutenção das tabelas são modulares.
- O pipeline Python permanece fora do monólito e publica somente dados validados.
- O pipeline Python é planejado: não há container, código executável ou serviço configurado para ele no compose atual.
- A Aplicação Web não acessa diretamente o PostgreSQL nem o provedor externo.
- Os dashboards passam pelo BFF. O BFF não determina escopo nem acessa dados diretamente; encaminha o JWT para que a API aplique RBAC e isolamento multiempresa.
- O Gateway de IA é o único módulo autorizado a chamar o provedor de IA.
- AI Credits é um mecanismo de reconhecimento e não pode bloquear o acesso à IA.

## Dependências representadas

| Origem | Destino | Contrato permitido |
| --- | --- | --- |
| Aplicação Web | Identidade e Acesso | Autenticação e autorização por API REST. |
| Aplicação Web | Gateway de IA | Envio de solicitação de IA por API REST autenticada. |
| Aplicação Web | BFF de Dashboards | Consultas e relatórios por API REST autenticada. |
| BFF de Dashboards | Métricas e Maturidade | Consulta a API de métricas com JWT encaminhado; a API continua responsável por autorização e escopo. |
| Gateway de IA | Identidade e Acesso | Identidade, papéis e permissões do solicitante. |
| Gateway de IA | Organização | Contexto da empresa, área e usuário. |
| Gateway de IA | Governança e FinOps | Publicação de consumo, custo, latência e risco. |
| Ingestão de Dados | Organização | Validação e associação dos dados importados. |
| Métricas e Maturidade | Organização | Contextualização dos indicadores. |
| AI Credits | Métricas e Maturidade | Eventos ou indicadores aprovados para cálculo de reconhecimento. |
| Dashboards e Relatórios | Métricas e Maturidade | KPIs, ROI e scores. |
| Dashboards e Relatórios | Governança e FinOps | Consumo, custos, riscos e auditoria. |
| Dashboards e Relatórios | AI Credits | Evolução e ranking filtrados pelo perfil. |

As arestas tracejadas de Aprendizado representam integrações propostas no ADR-010. Os cards de implementação validam os contratos e registram as dependências efetivamente usadas na matriz do Spring Modulith.

| Integração planejada | Contrato a validar na implementação |
| --- | --- |
| BFF de Dashboards → Aprendizado | Jornada de microlearning. O BFF encaminha o JWT e o backend resolve o escopo. |
| Aprendizado → Identidade e Acesso | Escopo autenticado e vínculos autorizados pela interface pública. |
| Aprendizado → Métricas e Maturidade | Indicadores e estados no escopo do perfil. |
| Aprendizado → Governança e FinOps | Para `ML-I02`, leitura do alerta `ORCAMENTO` da própria empresa pelo `ConsultarAlertasFinOpsUseCase`. |
| Aprendizado → Gateway de IA | Para `ML-P01`, validar a leitura de ocorrências de segurança vinculadas à própria pessoa. `AlertasFinOpsUseCase` expõe `RISCO_BLOQUEADO`, e a origem deve sustentar a elegibilidade. O Gateway também atende à geração prévia sob o contexto técnico `MAESTRO`. |

## Decisões arquiteturais relacionadas

- [ADR-001 — Monólito modular](../adr/ADR-001-monolito-modular.md)
- [ADR-002 — Spring Boot no backend](../adr/ADR-002-spring-boot-backend.md)
- [ADR-003 — PostgreSQL](../adr/ADR-003-postgresql.md)
- [ADR-004 — Python para ETL e Analytics](../adr/ADR-004-python-etl-analytics.md)
- [ADR-005 — Autenticação JWT e RBAC](../adr/ADR-005-autenticacao-jwt-rbac.md)
- [ADR-006 — Integração com provedores de IA](../adr/ADR-006-integracao-provedores-ia.md)
- [ADR-007 — Privacidade dos dados de IA](../adr/ADR-007-privacidade-dados-ia.md)
- [ADR-008 — Comunicação REST/JSON sobre HTTPS](../adr/ADR-008-comunicacao-api-rest.md)
- [ADR-009 — React na Aplicação Web](../adr/ADR-009-react-frontend.md)
- [ADR-010 — Módulo de aprendizado e leitura de sinais persistidos](../adr/ADR-010-modulo-aprendizado.md)

O [índice de ADRs](../adr/README.md) mantém a matriz completa entre as decisões propostas e aceitas e os elementos destes diagramas.

## Histórico de revisão

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão |
| 31/08/2026 | 1.1 | Equipe Ananditos | A definir | Adicionados Spring Modulith 2.1.1 e regras das camadas internas |
| 21/10/2026 | 1.2 | Equipe Ananditos | A definir | Incluído BFF de dashboards e indicado o pipeline Python como planejado, sem serviço executável atual. |
| 19/11/2026 | 1.3 | Rodrigo Neiland | Pendente | Aprendizado representado como módulo planejado, conforme o ADR-010. |

## Critérios atendidos

- Limite interno do monólito modular representado.
- Oito módulos de negócio vigentes e a proposta de Aprendizado identificados.
- Gateway de IA explicitamente representado.
- BFF de dashboards e seu limite de responsabilidade representados.
- Pipeline analítico diferenciado de containers executáveis atuais.
- Dependências permitidas, camadas e regras de isolamento documentadas.
- Spring Modulith definido para verificar fronteiras e ciclos entre módulos.
- Banco físico compartilhado e propriedade lógica modular diferenciados.
- Fonte Mermaid renderizável e exportação SVG associada.
