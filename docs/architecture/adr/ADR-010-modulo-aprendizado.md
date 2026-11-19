# ADR-010 — Módulo de aprendizado e leitura de sinais persistidos

| Campo | Valor |
| --- | --- |
| Status | Proposto |
| Data da decisão | 19/11/2026 |
| Última atualização | 19/11/2026 |
| Responsáveis | Rodrigo Neiland |
| Escopo | Catálogo, oferta, progresso, avaliação e geração prévia de microlearning |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

A [SUI-389](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-389) define lições curtas que o mascote oferece quando encontra um sinal do Maestro ou quando a pessoa pede ajuda. Alertas, métricas e informações de identidade já têm módulos responsáveis. A aprendizagem precisa combinar esses sinais com conteúdo curado e aplicar os limites de acesso de cada perfil.

## Direcionadores da decisão

- Preservar as fronteiras do [monólito modular](ADR-001-monolito-modular.md), a [autorização vigente](ADR-005-autenticacao-jwt-rbac.md) e o isolamento multiempresa.
- Reutilizar o [gateway de IA](ADR-006-integracao-provedores-ia.md) e aplicar a [minimização de dados](ADR-007-privacidade-dados-ia.md).
- Demonstrar a jornada com conteúdo publicado, sinais rastreáveis e avaliação determinística.

## Decisão

O módulo proposto `aprendizado` será o dono do catálogo, da curadoria, das lições publicadas, das ofertas, do progresso e da avaliação. O domínio concentra as regras de aprendizagem. Os casos de uso resolvem o escopo autenticado pela interface pública de identidade e consultam métricas e ocorrências pelos contratos públicos dos respectivos módulos. As interfaces e os adaptadores seguem as camadas do Maestro.

O backend lê sinais persistidos sob demanda. Para `ML-I02`, a origem é o alerta `ORCAMENTO` da Governança e FinOps, lido pelo `ConsultarAlertasFinOpsUseCase` no escopo da própria empresa. A leitura consulta elegibilidade. Um comando autorizado e idempotente efetiva a oferta considerando empresa, pessoa, lição e competência. O gateway permanece responsável por autorização do modelo, políticas e metadados de consumo da geração prévia. A SUI-391 valida o tenant técnico `MAESTRO` e um ator autorizado, com atribuição de consumo ao contexto da plataforma.

## Alternativas consideradas

### Colocar aprendizagem no módulo de créditos

O módulo de créditos atende reconhecimento e visibilidade. A aprendizagem tem regras próprias de curadoria, progresso e avaliação. Ela precisa de uma fronteira que permita evoluir essas regras e testar seus acessos de forma independente.

### Disparar a oferta por novos eventos de domínio

Os alertas existentes já persistem os sinais necessários à primeira entrega. A leitura durante a jornada permite usar esses registros e deixa o produtor livre de dependência do catálogo de aprendizagem.

### Hospedar a geração pedagógica no gateway

A rubrica, o enunciado e a procedência são regras de aprendizagem. O gateway continua sendo a integração autorizada com o provedor e a fonte dos metadados de consumo.

## Justificativa técnica e de negócio

A decisão concentra na aprendizagem a jornada dos quatro passos e permite demonstrar as cinco lições com regras reproduzíveis. A geração prévia usa a curadoria revisada. Se a geração e a revisão das lições do roteiro ainda estiverem pendentes em 21/11/2026, a apresentação usa os materiais curados e revisados.

## Consequências

### Positivas

- A regra de oferta aponta para o sinal observado e pode ser validada no escopo do usuário.
- A equipe pode versionar lições e rubricas e comparar os resultados por versão.
- A avaliação determinística mantém a execução do desafio independente do provedor.

### Negativas e trade-offs

- Gatilhos individuais que dependem de sinais sem leitura pública adequada precisam de um contrato interno revisado no card de implementação.
- A implementação da geração prévia depende de provisionamento e validação do ator, das permissões e do modelo de `MAESTRO`.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Oferta criada para outra pessoa ou empresa | Alto | Resolver escopo pelo JWT e pelos vínculos persistidos. Cobrir acesso cruzado e idempotência em testes. |
| Incluir texto submetido na persistência ou na observabilidade | Alto | Avaliar em memória. Registrar somente resultado estruturado. Verificar entidade, logs, auditoria e mensagens de erro. |
| Inferir risco a partir de um alerta genérico | Alto | Confirmar o vínculo com a pessoa e o tipo de ocorrência autorizado antes de oferecer P01. |
| Associar o custo da geração a uma empresa cliente | Alto | Validar a execução via gateway no tenant `MAESTRO` e conferir a atribuição dos metadados. |
| Identificar uma pessoa a partir de agregado pequeno | Alto | Aplicar a supressão ao denominador de cada estatística publicada, conforme os critérios de conformidade. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto](../c4/01-contexto.md) | Colaborador, gestor e administrador usam o microlearning no Maestro. |
| [Contêineres](../c4/02-container.md) | A jornada passa pela Aplicação Web e pelo BFF e pertence à API de Negócio. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Aprendizado consta como planejado com as integrações propostas. A SUI-392 valida as arestas e registra as dependências implementadas na [matriz de dependências](../backend-structure.md). |

## Critérios de conformidade

- O módulo e suas dependências públicas passam por `ApplicationModules.verify()` e pelos testes de camadas com ArchUnit.
- O colaborador vê a própria prática. O gestor vê agregados do departamento autorizado. O admin vê catálogo e resultados agregados da própria empresa.
- O resultado persistido do desafio contém apenas dados estruturados. A nota de utilidade da lição fica separada da MET-11.
- A publicação do agregado departamental do gestor exige cinco concluintes. A nota média exige cinco respondentes. A taxa de aprovação exige cinco tentativas avaliadas. A supressão é aplicada ao denominador de cada estatística publicada.
- O acesso cruzado, a supressão e os estados sem evidência são cobertos pelo card de implementação.
- A geração prévia usa apenas corpus revisado. A evidência identifica a versão publicada e o contexto técnico aprovado para a geração.
- Endpoints, OpenAPI, DTOs, persistência e códigos de erro são revisados no card responsável pela implementação.

## Histórico de revisão

| Data | Versão | Responsável | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 19/11/2026 | 1.0 | Rodrigo Neiland com apoio de IA | Pendente | Proposto para revisão em PR |
