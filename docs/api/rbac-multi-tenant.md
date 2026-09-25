# RBAC e isolamento multi-tenant — SUI-279

## Escopo

Este contrato documenta as regras de autorização implementadas no backend para os
papéis `PLATFORM_ADMIN`, `COLLABORATOR` e `MANAGER`. `TENANT_USER` é aceito apenas
como compatibilidade temporária para tokens emitidos antes da migration V18. Todas as rotas não listadas pela
configuração de segurança são negadas por padrão. Login, refresh, logout e health são
as exceções públicas já documentadas.

## Matriz de autorização

| Operação | `PLATFORM_ADMIN` | `COLLABORATOR` | `MANAGER` |
| --- | --- | --- | --- |
| Manter empresas, departamentos, cargos e usuários | Permitido | Negado | Negado |
| Promover, consultar, listar e transferir gerentes | Permitido | Negado | Negado |
| Importação e consumo geral do próprio tenant | Negado | Permitido | Negado |
| Listar e consultar funcionários do departamento gerenciado | Negado | Negado | Permitido |
| Consultar consumo de funcionário do departamento gerenciado | Negado | Negado | Permitido |

Token ausente ou inválido retorna `401`. Papel sem permissão retorna `403` antes da
execução do caso de uso. Uma empresa diferente do claim `company_id` também retorna
`403`. Para um `MANAGER`, departamento ou funcionário fora de seu escopo retorna `404`,
evitando revelar a existência de recursos de outra área. Leituras retornam
`Cache-Control: no-store`.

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
automática de principal, listagem e detalhe, acesso de três perfis, negação de mutações,
tentativas cross-tenant/cross-department, token emitido antes da promoção, revogação de
refresh, desativação administrativa, auditoria, transferência e leitura de consumo.
`RbacMultiTenantPostgreSqlIT` valida a migration V12, as restrições de gerente
principal e um fluxo HTTP cross-tenant no PostgreSQL usado pelo pipeline.
