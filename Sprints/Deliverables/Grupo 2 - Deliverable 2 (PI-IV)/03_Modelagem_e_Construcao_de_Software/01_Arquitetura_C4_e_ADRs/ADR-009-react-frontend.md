# ADR-009 — React como tecnologia da Aplicação Web

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 31/08/2026 |
| Última atualização | 31/08/2026 |
| Responsáveis | Equipe Ananditos |
| Escopo | Container Aplicação Web do MVP |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

O MVP precisa oferecer uma aplicação web responsiva para colaborador, gestor e diretor/administrador. A interface apresentará dashboards, indicadores, alertas, recomendações, AI Credits, controles de acesso e interação com o Gateway de IA.

O frontend será separado da API Spring Boot e consumirá contratos REST/JSON. A tecnologia escolhida deve suportar interfaces orientadas a componentes, atualização dinâmica de dados e organização por funcionalidades, sem ampliar excessivamente a curva de aprendizado e a complexidade operacional.

## Direcionadores da decisão

- Construção de interfaces responsivas e interativas.
- Organização por componentes reutilizáveis.
- Ecossistema amplo para gráficos, formulários, testes e acessibilidade.
- Integração simples com APIs REST/JSON e JWT.
- Disponibilidade de documentação e profissionais.
- Separação clara entre apresentação e regras de negócio.

## Decisão

A Aplicação Web do MVP será implementada com **React**.

O frontend será organizado por funcionalidades alinhadas aos perfis e capacidades da plataforma. Ele será responsável por:

- renderizar telas, dashboards e componentes de interação;
- consumir a API de Negócio por REST/JSON sobre HTTPS;
- enviar o JWT nas requisições autenticadas;
- aplicar controles de experiência de acordo com o perfil, sem substituir a autorização do backend;
- apresentar erros e alertas sem expor detalhes internos;
- manter estado exclusivamente necessário à experiência do usuário;
- não acessar diretamente PostgreSQL ou o provedor externo de IA.

A versão exata do React, o gerenciador de pacotes, a ferramenta de build e a eventual adoção de TypeScript serão fixados na task de setup do frontend e registrados nos arquivos de dependência.

## Alternativas consideradas

### Angular

Oferece estrutura completa e padrões integrados, mas possui maior curva de aprendizado e quantidade de conceitos para o tamanho e prazo do MVP.

### Vue

É simples e produtivo, mas React foi preferido pelo ecossistema, disponibilidade de bibliotecas e alinhamento da equipe.

### Templates server-side com Spring MVC/Thymeleaf

Reduziriam o número de aplicações, mas dificultariam a separação do frontend, a interatividade dos dashboards e a evolução independente da experiência.

### HTML e JavaScript sem biblioteca de componentes

Diminuiriam dependências iniciais, mas aumentariam o esforço de organização, reutilização e manutenção das telas interativas.

## Justificativa técnica e de negócio

React oferece o equilíbrio esperado entre produtividade, ecossistema, componentes reutilizáveis e integração com a API REST. A separação permite que o backend permaneça responsável por segurança e regras de negócio, enquanto a equipe evolui dashboards e jornadas por perfil de forma independente.

Para o negócio, a abordagem facilita a criação de experiências específicas para colaborador, gestor e diretor, fundamentais para apresentar indicadores e recomendações com clareza.

## Consequências

### Positivas

- Componentes reutilizáveis entre dashboards e perfis.
- Ecossistema amplo para visualização de dados e testes.
- Atualização dinâmica das informações sem recarregar páginas completas.
- Separação clara entre interface React e API Spring Boot.
- Possibilidade de evolução independente do frontend.

### Negativas e trade-offs

- A equipe manterá aplicações e pipelines de build separados.
- Gerenciamento de estado pode tornar-se complexo sem padrões claros.
- Dependências do ecossistema exigem atualização e avaliação de segurança.
- Controles visuais de perfil podem criar falsa sensação de segurança se o backend não validar a autorização.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Crescimento desorganizado de componentes e estado | Médio | Organizar por funcionalidades, definir convenções e revisar componentes compartilhados. |
| Dependências vulneráveis ou abandonadas | Alto | Fixar versões, executar análise de dependências e evitar bibliotecas sem manutenção. |
| Token exposto por armazenamento ou logs inseguros | Alto | Definir estratégia segura de autenticação, nunca registrar tokens e aplicar políticas de segurança no navegador. |
| Regra de autorização implementada somente na interface | Alto | Manter toda autorização obrigatória na API conforme ADR-005. |
| Baixa acessibilidade dos dashboards | Médio | Adotar componentes semânticos e incluir verificações de acessibilidade nos testes. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | React fornece a interface pela qual os três perfis utilizam a plataforma. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Define a tecnologia do container Aplicação Web e sua relação REST/JSON + JWT com a API. |
| [Módulos do backend](../c4/03-modulos-backend.md) | A Aplicação Web aparece fora do monólito e acessa os módulos somente por contratos públicos da API. |

## Critérios de conformidade

- O frontend utiliza React e possui dependências versionadas.
- A interface consome somente contratos públicos da API.
- Nenhuma autorização depende exclusivamente de ocultar elementos no frontend.
- O frontend não acessa diretamente PostgreSQL ou provedor de IA.
- Tokens e credenciais não aparecem em logs ou no repositório.
- Componentes essenciais possuem testes e critérios de acessibilidade.
- A versão e as ferramentas definitivas são registradas na task de setup.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Aguardando revisão no Pull Request |

