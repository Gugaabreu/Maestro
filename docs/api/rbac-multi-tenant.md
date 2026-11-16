# RBAC e isolamento multi-tenant — SUI-279

## Escopo

Este contrato documenta as regras de autorização implementadas no backend para os
papéis `PLATFORM_ADMIN`, `TENANT_ADMIN`, `COLLABORATOR` e `MANAGER`. `TENANT_USER` é aceito apenas
como compatibilidade temporária para tokens emitidos antes da migration V18. Todas as rotas não listadas pela
configuração de segurança são negadas por padrão. Login, refresh, logout e health são
as exceções públicas já documentadas.

## Matriz de autorização

| Operação | `PLATFORM_ADMIN` | `TENANT_ADMIN` | `COLLABORATOR` | `MANAGER` |
| --- | --- | --- | --- | --- |
| Manter empresas | Permitido | Negado | Negado | Negado |
| Manter departamentos, cargos e usuários | Permitido | Permitido, somente na empresa autenticada | Negado | Negado |
| Promover, consultar, listar e transferir gerentes | Permitido | Negado | Negado | Negado |
| Importação e consumo geral do próprio tenant | Negado | Negado | Permitido | Negado |
| Listar e consultar funcionários do departamento gerenciado | Negado | Negado | Negado | Permitido |
| Consultar consumo de funcionário do departamento gerenciado | Negado | Negado | Negado | Permitido |
| Consultar métricas | Permitido, por empresa alvo existente e com auditoria | Permitido, somente na empresa autenticada | Permitido, somente os próprios indicadores | Permitido, somente o departamento gerenciado |
| Consultar o próprio uso individual | Negado | Negado | Permitido | Permitido |

Token ausente ou inválido retorna `401`. Papel sem permissão retorna `403` antes da
execução do caso de uso. Uma empresa diferente do claim `company_id` também retorna
`403`. Para um `MANAGER`, departamento ou funcionário fora de seu escopo retorna `404`,
evitando revelar a existência de recursos de outra área. Leituras retornam
`Cache-Control: no-store`.

## Uso individual do gestor e do colaborador

As rotas abaixo usam a identidade autenticada como funcionário. O cliente não envia nem
escolhe um `funcionarioId`; para gestores, o backend resolve o vínculo de funcionário
do próprio gestor, sem alterar o escopo departamental usado nas consultas da equipe.

- `GET /api/v1/empresas/{empresaId}/metricas/meu-uso?inicio=...&fim=...`: indicadores do próprio uso.
- `GET /api/v1/empresas/{empresaId}/meu-uso/tokens-por-hora?inicio=YYYY-MM&fim=YYYY-MM`.
- `GET /api/v1/empresas/{empresaId}/meu-uso/ferramentas-modelos?inicio=YYYY-MM&fim=YYYY-MM`.
- `GET /api/v1/empresas/{empresaId}/meu-uso/chamadas-mensais?inicio=YYYY-MM&fim=YYYY-MM`.

Em `ferramentas-modelos`, cada par ferramenta/modelo retorna `chamadas`, `tokens`
(soma de entrada e saída) e `chamadasComTokens`. `tokens` é `null` quando ao menos
um registro do grupo não tem os dois valores de tokens; `chamadasComTokens`
permite mostrar a cobertura sem apresentar uma soma parcial como total.

Essas rotas são permitidas para `MANAGER` e `COLLABORATOR`, sempre com filtro pelo
funcionário autenticado. Os endpoints de detalhes do departamento continuam exclusivos
do gestor e derivados do departamento vinculado a ele.

`GET /api/v1/empresas/{empresaId}/gerencia/detalhes-uso?inicio=YYYY-MM&fim=YYYY-MM`
agrega tokens por hora, uso por ferramenta/modelo, chamadas por mês e tokens fora da
política para o departamento gerenciado. Aceita até seis meses inclusivos e não aceita
um departamento escolhido pelo cliente.

Nas rotas administrativas, `PLATFORM_ADMIN` possui escopo global. `TENANT_ADMIN` pode
manter pessoas, departamentos e cargos somente na empresa do claim `company_id`. A API
revalida esse escopo no backend e não confia no identificador de empresa enviado pelo
navegador. Cadastro e alteração de empresas continuam exclusivos de `PLATFORM_ADMIN`.

## Consulta de métricas

`GET /api/v1/empresas/{empresaId}/metricas` exige JWT e aceita os filtros opcionais
`inicio`, `fim`, `ferramentaId` e `departamentoId`. A API nunca confia no escopo
enviado pelo cliente: resolve-o novamente a partir do token e dos vínculos persistidos.

- `COLLABORATOR`: o backend impõe o próprio `funcionarioId`; um departamento enviado
  só é aceito se corresponder ao departamento do colaborador.
- `MANAGER`: o backend impõe o único departamento gerenciado; outro departamento
  informado retorna `403`.
- `TENANT_ADMIN`: pode consultar a empresa autenticada e um departamento que pertença
  a ela; outra empresa ou departamento retorna `403`.
- `PLATFORM_ADMIN`: pode informar uma empresa alvo existente. Toda consulta permitida
  é auditada como `AUTHORIZATION/SUCCESS` com origem
  `metrics-platform-admin-scope`; uma empresa inexistente ou fora do fluxo retorna
  `403` e é auditada como negação.

Os filtros de empresa, funcionário e departamento efetivos são aplicados nas consultas
de agregação. A resposta não expõe prompts, respostas de IA, tokens de autenticação,
chaves ou evidências sensíveis.

## Regras de gerência

- O usuário precisa existir, estar ativo e possuir perfil `COLLABORATOR` antes da promoção.
- A promoção reutiliza o mesmo funcionário, ID e e-mail; não cria uma segunda pessoa.
- Um gerente pertence a exatamente um departamento por vez.
- Um departamento pode ter vários gerentes, no máximo um principal e pode ficar sem principal.
- Ao definir um novo gerente principal, o anterior perde automaticamente essa condição.
- Ao desativar um gerente principal, sua condição de principal é removida na mesma transação;
  o vínculo gerencial é preservado para permitir uma eventual reativação administrativa.
- A transferência atualiza a lotação do funcionário e do gerente na mesma transação.
- Após a transferência, inclusive com token emitido anteriormente, o gerente perde acesso total ao departamento anterior.
- O papel e a situação atuais são conferidos no banco; um token emitido antes da promoção não conserva permissões de `COLLABORATOR`.
- Promoção e atualização administrativa revogam os refresh tokens existentes do usuário.
- Gerentes não podem cadastrar nem atualizar funcionários.
- Respostas gerenciais nunca expõem senha, hash, refresh token ou access token.

## Endpoints administrativos de gerente

Base: `/api/v1/empresas/{empresaId}/gerentes`. Todos exigem `PLATFORM_ADMIN`.

| Método e rota | Finalidade | Sucesso |
| --- | --- | --- |
| `POST /api/v1/empresas/{empresaId}/gerentes` | Promover funcionário existente. | `201 Created` |
| `GET /api/v1/empresas/{empresaId}/gerentes` | Listar gerentes, com filtro opcional de departamento. | `200 OK` |
| `GET /api/v1/empresas/{empresaId}/gerentes/{gerenteId}` | Consultar um gerente. | `200 OK` |
| `PUT /api/v1/empresas/{empresaId}/gerentes/{gerenteId}` | Transferir gerente ou alterar condição de principal. | `200 OK` |

Promoção:

```json
{
  "funcionarioId": "EMP-001",
  "principal": true
}
```

`principal` é obrigatório nos dois comandos; sua omissão retorna `400` em vez de
assumir silenciosamente `false`.

Atualização:

```json
{
  "departamentoId": "DEP-002",
  "principal": false
}
```

A listagem aceita `departamentoId`, `pagina` (padrão `0`) e `tamanho` (padrão `20`,
máximo `100`). A resposta detalhada contém ID, e-mail, empresa, departamento, cargo,
senioridade, data de contratação, centro de custo, situação ativa, indicador de gerente
principal e perfil. A criação comum de usuário persiste `COLLABORATOR`; `MANAGER`
é obtido exclusivamente pela promoção. Depois da promoção, o `PUT` administrativo de
usuário pode corrigir e-mail, senha, cargo, senioridade, centro de custo e situação
ativa, desde que preserve `perfil: MANAGER` e o departamento atual. Transferências
continuam exclusivas do endpoint de gerente.

## Endpoints de leitura do gerente

Todos exigem `MANAGER` e validam o vínculo persistido atual:

- `GET /api/v1/empresas/{empresaId}/departamentos/{departamentoId}/funcionarios`
- `GET /api/v1/empresas/{empresaId}/departamentos/{departamentoId}/funcionarios/{funcionarioId}`
- `GET /api/v1/empresas/{empresaId}/departamentos/{departamentoId}/funcionarios/{funcionarioId}/consumos-ia?inicio=...&fim=...&pagina=0&tamanho=20`

A lista e o detalhe do funcionário incluem os dados organizacionais, cargo,
senioridade, centro de custo, situação ativa, e-mail e perfil. O consumo usa o mesmo
contrato de paginação de `consumos-ia`, com período máximo de 31 dias, mas a consulta
SQL inclui simultaneamente empresa, departamento e funcionário.

## Erros esperados

| HTTP | Situação | Persistência |
| --- | --- | --- |
| `400` | Identificador, paginação, período ou comando inválido. | Nenhuma alteração. |
| `401` | Token ausente, expirado ou inválido. | Nenhuma alteração. |
| `403` | Papel sem permissão ou empresa de outro tenant. | Nenhuma alteração. |
| `404` | Gerente, departamento ou funcionário ausente ou fora do escopo gerencial. | Nenhuma alteração. |
| `409` | Usuário já gerente ou conflito de integridade. | Transação revertida. |

## Testes automatizados

A partir de `backend`:

```powershell
.\mvnw.cmd test
.\mvnw.cmd -Ppostgres-integration verify
```

`RbacMultiTenantEndpointTests` cobre promoção, campo principal obrigatório, troca
automática de principal, listagem e detalhe, acesso dos diferentes perfis, negação de
mutações, administração de cargos pelo `TENANT_ADMIN` apenas no próprio tenant,
tentativas cross-tenant/cross-department, token emitido antes da promoção, revogação de
refresh, desativação administrativa, auditoria, transferência e leitura de consumo.
`RbacMultiTenantPostgreSqlIT` valida a migration V12, as restrições de gerente
principal e um fluxo HTTP cross-tenant no PostgreSQL usado pelo pipeline.
