# ADR-008 — REST/JSON sobre HTTPS para comunicação com a API

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 31/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Equipe Ananditos |
| Escopo | Comunicação entre a Aplicação Web e a API de Negócio |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

A Aplicação Web em React será executada separadamente da API de Negócio em Spring Boot. Os perfis de colaborador, gestor e diretor/administrador precisam autenticar-se, executar operações e consultar dashboards com regras de autorização aplicadas no backend.

A comunicação deve utilizar padrões amplamente suportados pelo navegador, ser simples de testar, permitir evolução do contrato e não expor diretamente o banco de dados ou os serviços externos.

## Direcionadores da decisão

- Compatibilidade nativa com aplicações web.
- Baixa complexidade de implementação e operação para uma equipe pequena.
- Integração direta com Spring Web e ferramentas de teste HTTP.
- Contratos legíveis e independentes das entidades de persistência.
- Segurança por HTTPS e JWT.
- Possibilidade de documentar, versionar e testar os endpoints.

## Decisão

A Aplicação Web consumirá a API de Negócio por **REST/JSON sobre HTTPS**.

As seguintes regras serão aplicadas:

- endpoints serão orientados a recursos e casos de uso;
- requisições e respostas utilizarão JSON;
- endpoints protegidos exigirão JWT no cabeçalho `Authorization`;
- controllers receberão e devolverão DTOs, sem expor entidades JPA;
- códigos de status HTTP representarão o resultado das operações;
- erros possuirão formato consistente, com código, mensagem segura e identificador de rastreio quando aplicável;
- mudanças incompatíveis exigirão versionamento explícito do contrato;
- operações de importação e outros comandos sensíveis a repetição deverão possuir estratégia de idempotência;
- o frontend não acessará diretamente PostgreSQL, pipeline Python ou provedor de IA;
- documentação do contrato deverá ser mantida junto à implementação da API.

A comunicação com o provedor externo de IA também ocorrerá por HTTPS/API, mas será encapsulada pelo Gateway de IA conforme o ADR-006.

## Alternativas consideradas

### GraphQL

Ofereceria consultas flexíveis, mas adicionaria complexidade de schema, autorização por campo, cache e observabilidade sem necessidade comprovada para o MVP.

### gRPC

É eficiente para comunicação entre serviços, mas possui integração menos direta com navegadores e exigiria infraestrutura ou gateway adicional.

### Acesso direto do frontend ao banco de dados

Foi rejeitado porque exporia persistência, regras de negócio e dados corporativos, além de impedir a aplicação centralizada de autorização e auditoria.

### Renderização integral no backend

Um frontend servido por templates do backend reduziria a separação inicial, mas dificultaria a evolução da experiência interativa e não corresponde ao container React definido no C4.

## Justificativa técnica e de negócio

REST/JSON utiliza conhecimentos e ferramentas já previstos pela equipe, integra-se naturalmente ao React e ao Spring Boot e reduz o risco de entrega do MVP. A separação mantém regras de negócio e segurança no backend e permite que as interfaces evoluam sem acesso direto aos dados.

Para o negócio, o padrão favorece uma experiência web responsiva e cria um contrato reutilizável por futuras integrações, sem introduzir a complexidade de protocolos distribuídos mais avançados.

## Consequências

### Positivas

- Integração simples entre React e Spring Boot.
- Contratos HTTP fáceis de testar e observar.
- Separação clara entre interface, regras de negócio e persistência.
- Compatibilidade com JWT, proxies, gateways e ferramentas de documentação.
- Possibilidade de evolução independente do frontend e do backend.

### Negativas e trade-offs

- Endpoints mal definidos podem gerar excesso de chamadas.
- Mudanças de contrato exigem coordenação entre frontend e backend.
- JSON pode transportar dados desnecessários se os DTOs não forem bem projetados.
- Versionamento e padronização de erros exigem disciplina da equipe.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Quebra de compatibilidade entre frontend e API | Alto | Versionar mudanças incompatíveis e adicionar testes de contrato e integração. |
| Exposição de dados em respostas excessivas | Alto | Utilizar DTOs específicos por caso de uso e revisar campos por perfil. |
| Chamadas repetidas gerarem duplicidade | Médio | Implementar idempotência em importações e operações críticas. |
| API excessivamente conversacional | Médio | Projetar endpoints por recurso/caso de uso e monitorar quantidade de chamadas. |
| Mensagens de erro vazarem detalhes internos | Alto | Padronizar respostas seguras e manter detalhes somente em logs protegidos. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | As pessoas utilizam a plataforma por HTTPS. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Define a relação Aplicação Web–API de Negócio como REST/JSON sobre HTTPS com JWT. |
| [Módulos do backend](../c4/03-modulos-backend.md) | A Aplicação Web acessa Identidade e Acesso, Gateway de IA e Dashboards e Relatórios somente por contratos da API. |

## Critérios de conformidade

- O frontend não acessa diretamente o banco de dados.
- Endpoints protegidos exigem autenticação no backend.
- Controllers utilizam DTOs e não expõem entidades JPA.
- Respostas usam códigos HTTP coerentes e formato de erro padronizado.
- Operações críticas possuem tratamento de repetição ou idempotência.
- Alterações incompatíveis de contrato são versionadas e testadas.
- O contrato da API possui documentação mantida junto à implementação.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão no Pull Request |

