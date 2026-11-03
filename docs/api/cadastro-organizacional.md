# Cadastro de empresas e estrutura organizacional

## Objetivo e acesso

Esta API administra empresas, departamentos, cargos e usuários corporativos. As
rotas exigem um access token com o papel `PLATFORM_ADMIN`, com uma exceção: um
`TENANT_ADMIN` pode cadastrar, consultar e atualizar cargos exclusivamente na empresa
indicada pelo claim `company_id` do próprio token:

```http
Authorization: Bearer <access-token>
```

Uma requisição sem token recebe HTTP 401. Um usuário autenticado sem o papel exigido
recebe HTTP 403. O `TENANT_ADMIN` também recebe HTTP 403 ao tentar acessar cargos de
outra empresa. As respostas de sucesso usam JSON e `Cache-Control: no-store`.

## Endpoints

| Recurso | Cadastro | Consulta | Atualização |
| --- | --- | --- | --- |
| Empresa | `POST /api/v1/empresas` | `GET /api/v1/empresas/{empresaId}` | `PUT /api/v1/empresas/{empresaId}` |
| Departamento | `POST /api/v1/empresas/{empresaId}/departamentos` | `GET /api/v1/empresas/{empresaId}/departamentos/{departamentoId}` | `PUT /api/v1/empresas/{empresaId}/departamentos/{departamentoId}` |
| Cargo¹ | `POST /api/v1/empresas/{empresaId}/cargos` | `GET /api/v1/empresas/{empresaId}/cargos/{cargoId}` | `PUT /api/v1/empresas/{empresaId}/cargos/{cargoId}` |
| Usuário | `POST /api/v1/empresas/{empresaId}/usuarios` | `GET /api/v1/empresas/{empresaId}/usuarios/{usuarioId}` | `PUT /api/v1/empresas/{empresaId}/usuarios/{usuarioId}` |

¹ As rotas de cargo aceitam `PLATFORM_ADMIN` em qualquer empresa e `TENANT_ADMIN`
somente na empresa autenticada. As demais rotas desta tabela exigem `PLATFORM_ADMIN`.

Os cadastros retornam HTTP 201. Consultas e atualizações retornam HTTP 200.
As operações `POST` são estritamente de criação: um identificador já existente
retorna HTTP 409 e não altera o registro original. Alterações devem utilizar `PUT`.

### Rotas de apoio do BFF

O frontend administrativo encaminha a criação e a edição de cargos pelas seguintes
rotas do BFF:

| Operação | Rota do BFF | Destino no backend |
| --- | --- | --- |
| Cadastrar cargo | `POST /api/bff/admin/companies/{empresaId}/job-roles` | `POST /api/v1/empresas/{empresaId}/cargos` |
| Atualizar cargo | `PUT /api/bff/admin/companies/{empresaId}/job-roles/{cargoId}` | `PUT /api/v1/empresas/{empresaId}/cargos/{cargoId}` |

O BFF encaminha o Bearer token e preserva o status HTTP devolvido pelo backend. Ele não
substitui a validação de autorização: o backend continua responsável por conferir o
papel e o `company_id` do token.

## Empresa

Corpo do cadastro:

```json
{
  "id": "EMP-001",
  "nome": "Empresa Exemplo",
  "setor": "Tecnologia",
  "porte": "Média",
  "quantidadeColaboradores": 120
}
```

O identificador é imutável. No `PUT`, envie os demais campos sem `id`:

```json
{
  "nome": "Empresa Exemplo Atualizada",
  "setor": "Serviços de Tecnologia",
  "porte": "Grande",
  "quantidadeColaboradores": 180
}
```

## Departamento e cargo

Departamento e cargo possuem o mesmo formato de cadastro:

```json
{
  "id": "DEP-ENG",
  "nome": "Engenharia"
}
```

No `PUT`, somente o nome é alterável:

```json
{
  "nome": "Garantia de Qualidade"
}
```

Cada departamento e cargo é validado dentro da empresa presente na URL. Um
identificador pertencente a outra empresa não é aceito como referência de usuário.

## Regras de integridade e unicidade

| Regra | Escopo | Resultado em caso de violação |
| --- | --- | --- |
| Identificador de empresa | Global | HTTP 409, sem sobrescrever o cadastro existente. |
| Identificador de departamento | Global, com vínculo composto também protegido por empresa | HTTP 409, sem registro adicional. |
| Nome de departamento | Dentro da empresa, sem diferenciar maiúsculas e minúsculas | HTTP 409 na mesma empresa; o mesmo nome é permitido em outra empresa. |
| Identificador de cargo | Global, com vínculo composto também protegido por empresa | HTTP 409, sem registro adicional. |
| Nome de cargo | Dentro da empresa, sem diferenciar maiúsculas e minúsculas | HTTP 409 na mesma empresa; o mesmo nome é permitido em outra empresa. |
| Identificador de usuário | Global, com vínculo composto também protegido por empresa | HTTP 409, sem registro adicional. |
| E-mail de usuário normalizado | Global | HTTP 409 mesmo quando a diferença está apenas em maiúsculas e minúsculas. |

O cadastro de usuário exige que empresa, departamento e cargo existam e pertençam ao
mesmo escopo organizacional. Uma referência inexistente recebe HTTP 404. A operação é
transacional: se qualquer vínculo ou o e-mail for rejeitado, não permanece um registro
parcial nas tabelas `employees` ou `auth_users`.

## Usuário

Antes do usuário, a empresa, o departamento e o cargo referenciados precisam existir.
O cadastro recebe:

```json
{
  "id": "USR-001",
  "departamentoId": "DEP-ENG",
  "cargoId": "CAR-DEV",
  "senioridade": "Pleno",
  "dataContratacao": "2026-09-01",
  "centroCusto": "CC-ENG",
  "email": "pessoa@example.com",
  "senha": "senha-usuario-segura",
  "perfil": "COLLABORATOR",
  "ativo": true
}
```

O e-mail é normalizado para minúsculas e deve ser único. A senha precisa ter entre
12 e 72 bytes UTF-8 e é armazenada somente como hash BCrypt. A API administrativa
aceita `COLLABORATOR`; `TENANT_USER` é normalizado para `COLLABORATOR` durante a
transição e não é persistido em novos cadastros. Contas `PLATFORM_ADMIN` são provisionadas exclusivamente pelo
bootstrap seguro.

No `PUT`, o `id` não é informado. A senha é opcional: quando ausente ou vazia, o hash
atual é preservado.

```json
{
  "departamentoId": "DEP-QA",
  "cargoId": "CAR-QA",
  "senioridade": "Sênior",
  "dataContratacao": "2026-09-01",
  "centroCusto": "CC-QA",
  "email": "pessoa.qa@example.com",
  "perfil": "COLLABORATOR",
  "ativo": true
}
```

A representação de resposta expõe as relações necessárias para validar a estrutura:

```json
{
  "id": "USR-001",
  "email": "pessoa.qa@example.com",
  "empresa": {
    "id": "EMP-001",
    "nome": "Empresa Exemplo Atualizada",
    "setor": "Serviços de Tecnologia",
    "porte": "Grande",
    "quantidadeColaboradores": 180
  },
  "departamento": {
    "id": "DEP-QA",
    "nome": "Garantia de Qualidade",
    "empresa": { "id": "EMP-001" }
  },
  "cargo": {
    "id": "CAR-QA",
    "nome": "Analista de QA",
    "empresa": { "id": "EMP-001" }
  },
  "senioridade": "Sênior",
  "dataContratacao": "2026-09-01",
  "centroCusto": "CC-QA",
  "perfil": "COLLABORATOR",
  "ativo": true
}
```

Os objetos `empresa` aninhados em `departamento` e `cargo` são retornados completos;
o exemplo os abrevia apenas para destacar o vínculo.

## Erros tratados

Os erros usam `application/problem+json` e uma propriedade `codigo`.

| HTTP | Situação |
| --- | --- |
| 400 | Campo obrigatório ausente, formato inválido ou limite excedido. |
| 401 | Token ausente, expirado ou inválido. |
| 403 | Papel sem permissão ou `TENANT_ADMIN` tentando acessar cargos de outra empresa. |
| 404 | Empresa, departamento, cargo ou usuário não encontrado no escopo informado. |
| 409 | Identificador, nome de departamento/cargo na empresa ou e-mail de usuário duplicado. |

## Persistência e compatibilidade

A migration `V10__create_job_roles.sql` cria a tabela normalizada `job_roles` e o vínculo
inicialmente opcional `employees.job_role_id`.

A migration `V11__enforce_case_insensitive_organizational_names.sql` adiciona as colunas
técnicas `department_name_normalized` e `job_role_name_normalized`. Elas preservam os
nomes originais apresentados pela API, mas garantem no banco que variações como
`Engenharia` e `engenharia` sejam tratadas como duplicadas dentro da mesma empresa.
Constraints `CHECK` exigem que cada valor normalizado corresponda a
`LOWER(BTRIM(nome_original, espacos_de_borda))`, impedindo que uma carga SQL direta contorne a unicidade
gravando um valor normalizado incorreto. No PostgreSQL, a migration usa a collation
Unicode neutra `und-x-icu` por meio de um placeholder Flyway; no perfil de teste H2,
o placeholder é vazio. A lista de espaços de borda é explícita e corresponde à regra
da aplicação, inclusive para espaços Unicode; isso evita depender da versão Unicode
do Java para o recorte das bordas. Cargas SQL diretas devem preencher ambas as colunas
de nome de maneira consistente com a expressão da respectiva base.
As colunas técnicas normalizadas comportam até 600 caracteres, pois a conversão
Unicode pode expandir um nome original válido de até 150 caracteres.

A migration Java `V29__vincular_cargos_existentes` cria ou reutiliza os cargos de cada
empresa e vincula todos os colaboradores que ainda possuem apenas o texto legado. A
`V30__permitir_transicao_cargos.sql` permite que novos fluxos deixem de escrever o campo
textual durante a transição.

Por fim, `V31__normalizar_cargos_colaboradores.sql` torna `employees.job_role_id`
obrigatório e remove `employees.job_role`. A restrição é aplicada antes da remoção da
coluna; portanto, a migration falha e preserva a estrutura anterior se existir algum
colaborador sem cargo vinculado. No estado atual do schema, consultas e cargas devem usar
o relacionamento com `job_roles`, e não o antigo texto armazenado em `employees`.

## Teste automatizado

`CadastroOrganizacionalEndpointTests` executa o fluxo HTTP completo com H2 em modo de
compatibilidade PostgreSQL. O teste autentica o administrador, cadastra e consulta todos
os recursos, atualiza a estrutura, valida o escopo das relações diretamente no banco e
confirma que a senha foi persistida como hash BCrypt. Ao final, autentica o usuário
corporativo criado e confirma que ele recebe HTTP 403 ao tentar acessar a administração.
Um segundo cenário repete os IDs de empresa, departamento, cargo e usuário, confirma
HTTP 409 em todos os casos e verifica que os registros originais permanecem inalterados.

`CadastroOrganizacionalIntegridadeTests` complementa esse fluxo com os critérios da
SUI-329. A classe cobre cadastro válido, referências de empresa, departamento e cargo
inexistentes ou pertencentes a outra empresa, e-mail duplicado normalizado, nomes
duplicados com variações de maiúsculas e minúsculas dentro da empresa, nomes iguais em
empresas diferentes, rollback de registros parciais e tabela e colunas de cada constraint
nomeada de unicidade no schema criado pelo Flyway.
Também valida `PUT` com nome duplicado sem alteração do registro original, IDs globais
reutilizados em outra empresa e rejeição de nomes inconsistentes ou duplicados por SQL
direto. Os testes `PostgreSqlSchemaIT`, executados com o perfil `postgresql-schema`,
validam essas regras no PostgreSQL real, inclusive a correspondência entre a
normalização Java e ICU para uma letra Unicode com conversão especial e nomes no
limite de 150 caracteres que expandem ao serem normalizados.
Também aplicam a V11 sobre dados legados criados no esquema V10 e confirmam que uma
duplicidade legada impede a migration sem alterar os registros. No perfil
`postgres-integration`, `CadastroOrganizacionalPostgreSqlIT` repete os cenários HTTP
e de persistência da SUI-329 na base PostgreSQL descartável do CI.

No diretório `backend`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
& 'C:\apache-maven-3.9.12\bin\mvn.cmd' -Dtest=CadastroOrganizacionalEndpointTests test
```

Para executar somente os testes de integridade da SUI-329:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.2'
& 'C:\apache-maven-3.9.12\bin\mvn.cmd' -Dtest=CadastroOrganizacionalIntegridadeTests test
```
