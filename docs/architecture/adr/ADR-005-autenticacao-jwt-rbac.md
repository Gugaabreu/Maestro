# ADR-005 — Autenticação com JWT e autorização baseada em papéis

| Campo | Valor |
| --- | --- |
| Status | Aceito |
| Data da decisão | 26/08/2026 |
| Última atualização | 16/09/2026 |
| Responsáveis | Rodrigo Neiland e Equipe Ananditos |
| Escopo | Autenticação e autorização da Aplicação Web e da API |
| Substitui | Não se aplica |
| Substituído por | Não se aplica |

## Contexto

A plataforma possuirá diferentes perfis de usuário, com limites distintos de visualização:

* o colaborador visualiza seus próprios dados;
* o gestor visualiza dados autorizados de sua equipe ou departamento;
* o diretor ou administrador visualiza informações corporativas;
* informações de uma empresa não podem ser acessadas por outra.

A aplicação terá um frontend React separado consumindo uma API REST. Portanto, será necessário autenticar cada requisição e aplicar autorização tanto pelo perfil quanto pelo escopo organizacional.

## Direcionadores da decisão

* Perfis com diferentes níveis de visualização e administração.
* Isolamento obrigatório dos dados entre empresas, áreas e pessoas.
* Frontend React separado da API Spring Boot.
* API sem necessidade de sessão de servidor no primeiro MVP.
* Auditoria de autenticação, acesso negado e operações críticas.

## Decisão

A autenticação será implementada com Spring Security e JWT.

Após fornecer credenciais válidas, o usuário receberá um token assinado. O token será enviado nas requisições à API pelo cabeçalho `Authorization`.

A autorização utilizará RBAC, inicialmente com os papéis:

* `COLLABORATOR`;
* `MANAGER`;
* `DIRECTOR`;
* `ADMIN`.

No incremento SUI-279, os nomes técnicos iniciais eram `PLATFORM_ADMIN`,
`TENANT_USER` e `MANAGER`. A partir da migration V18, `COLLABORATOR` substitui
`TENANT_USER` como nome canônico do usuário corporativo comum. Tokens antigos com
`TENANT_USER` continuam aceitos somente durante a transição. `PLATFORM_ADMIN`
administra o cadastro organizacional; `COLLABORATOR` opera os fluxos corporativos
publicados; e `MANAGER` possui leitura restrita aos funcionários e consumos de IA
do seu departamento. O perfil de diretor continua como evolução posterior do produto.

O vínculo gerencial não é confiado somente ao JWT. Empresa, departamento atual e
situação ativa são consultados no banco em cada operação gerencial, de modo que uma
transferência revoga imediatamente o acesso ao departamento anterior.

O papel do usuário não será suficiente isoladamente. A aplicação também verificará:

* empresa à qual o usuário pertence;
* departamento autorizado;
* propriedade do recurso solicitado;
* situação ativa ou bloqueada da conta.

O JWT conterá somente as informações mínimas necessárias, como identificador do usuário, empresa, papéis e datas de emissão e expiração. Senhas serão armazenadas com hash seguro.

O sistema também registrará tentativas de login e aplicará bloqueio temporário após repetidas falhas.

## Alternativas consideradas

### Sessões armazenadas no servidor

Facilitariam a revogação imediata, mas exigiriam armazenamento e sincronização das sessões.

### Autenticação externa com OAuth2 ou OpenID Connect

Seria adequada para integração corporativa, mas adicionaria dependência de um provedor externo e maior complexidade para o MVP.

### API Key por usuário

Não escolhida porque é mais adequada à comunicação entre sistemas do que ao login de pessoas.

### Verificação de perfil somente no frontend

Não escolhida porque o usuário poderia chamar diretamente os endpoints da API.

## Justificativa técnica e de negócio

Spring Security e JWT integram-se à stack do backend e permitem autenticar cada requisição REST sem manter sessão no servidor. RBAC oferece uma base simples para os perfis do MVP, complementada por validações de empresa, departamento e propriedade.

Para o negócio, a decisão protege informações corporativas e individuais e materializa as diferentes visões de colaborador, gestor e diretor sem confiar em controles apenas visuais.

## Consequências

### Positivas

* API sem estado de sessão;
* integração simples com frontend;
* suporte do Spring Security;
* papéis e escopos claramente definidos;
* facilidade de testar endpoints protegidos.

### Negativas e trade-offs

* tokens válidos são difíceis de revogar imediatamente;
* tokens com duração excessiva aumentam o risco;
* configurações incorretas podem expor endpoints;
* todas as consultas ainda precisam aplicar o isolamento por empresa;
* armazenamento inseguro no frontend pode permitir roubo do token.

## Riscos e mitigações

| Risco | Impacto | Mitigação |
| --- | --- | --- |
| Token roubado permanecer válido até expirar | Alto | Utilizar expiração curta, transporte HTTPS e estratégia de revogação/renovação quando necessária. |
| Endpoint protegido somente no frontend | Alto | Exigir autorização no backend e manter política de negação por padrão. |
| Consulta sem filtro expor outra empresa | Alto | Aplicar escopo organizacional em todos os casos de uso e testes de isolamento. |
| Segredo de assinatura exposto | Alto | Manter segredo fora do Git e utilizar configuração segura por ambiente. |
| Excesso de informação no JWT | Médio | Incluir apenas identificadores, papéis e datas mínimos. |

## Relação com a arquitetura C4

| Diagrama | Elementos ou relacionamentos afetados |
| --- | --- |
| [Contexto — C4 Nível 1](../c4/01-contexto.md) | Sustenta as permissões distintas de colaborador, gestor e diretor/administrador. |
| [Containers — C4 Nível 2](../c4/02-container.md) | Define JWT na relação REST/JSON entre Aplicação Web React e API Spring Boot. |
| [Módulos do backend](../c4/03-modulos-backend.md) | Define as responsabilidades do módulo Identidade e Acesso e sua consulta pelo Gateway de IA. |

## Critérios de conformidade

* Nenhum endpoint protegido dependerá apenas de validação do frontend.
* O token deverá possuir expiração.
* O segredo ou chave de assinatura não poderá estar no Git.
* Senhas deverão utilizar algoritmo de hash seguro.
* Usuários não poderão consultar outra empresa.
* Gestores não poderão consultar departamentos não autorizados.
* Colaboradores somente poderão consultar os próprios dados.
* Tentativas de acesso negado deverão ser registradas para auditoria.

## Histórico de revisão

| Data | Versão | Autor da alteração | Revisor | Resultado |
| --- | --- | --- | --- | --- |
| 26/08/2026 | 0.1 | Rodrigo Neiland | Não registrado | Registro inicial |
| 31/08/2026 | 1.0 | Equipe Ananditos | A definir | Documento padronizado e frontend React explicitado |
| 16/09/2026 | 1.1 | Equipe Ananditos | A definir | Papéis técnicos e escopo gerencial da SUI-279 registrados |
