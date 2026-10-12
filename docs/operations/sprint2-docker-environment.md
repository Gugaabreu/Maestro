# Ambiente Docker reproduzível da Sprint 2

## Objetivo e escopo

Este procedimento levanta a fundação técnica da Sprint 2 sem depender de PostgreSQL,
Java, Maven ou Node instalados na máquina. O ambiente contém:

- PostgreSQL 17 com volume persistente e health check;
- backend Java 25, com Flyway e health check do banco;
- BFF Node.js 22 separado, com health check próprio;
- frontend React servido pelo Nginx, com proxy de `/api` para o backend e `/api/bff` para o BFF;
- smoke test que verifica os quatro serviços e todas as migrations versionadas.

Este ambiente é exclusivo para desenvolvimento, demonstração e homologação local. As
portas são publicadas apenas em `127.0.0.1`.

## Pré-requisitos

- Docker com o comando `docker compose` disponível;
- Docker Engine ou Docker Desktop em execução;
- PowerShell 7 (`pwsh`) para executar o smoke test automatizado;
- portas locais configuradas livres.

Confirme a instalação:

```powershell
docker version
docker compose version
```

## Configuração segura

Na raiz do repositório, crie o arquivo local somente quando ele ainda não existir:

```powershell
if (-not (Test-Path -LiteralPath backend/.env)) {
    Copy-Item backend/.env.example backend/.env
}
```

O exemplo possui credenciais conhecidas e identificadas como exclusivas para execução
local. Elas permitem levantar o ambiente sem uma etapa oculta, mas devem ser substituídas
em qualquer ambiente compartilhado. `OPENAI_API_KEY` permanece vazia e o adapter real não
é chamado pelo smoke test. O arquivo `backend/.env` é ignorado pelo Git.

Um banco limpo não cria contas corporativas nem dados de negócio fictícios. O administrador
global é provisionado somente quando `AUTH_BOOTSTRAP_ADMIN_EMAIL` e
`AUTH_BOOTSTRAP_ADMIN_PASSWORD` são preenchidos. A criação de empresas e usuários tenant
permanece no fluxo administrativo correspondente; o smoke desta task valida a fundação
técnica sem enfraquecer a autorização entre empresas.

Variáveis relevantes do Compose:

| Variável | Obrigatória | Exemplo local | Finalidade |
| --- | --- | --- | --- |
| `DB_NAME` | Sim | `qsoft_ai_governance` | Banco criado pelo PostgreSQL |
| `DB_USERNAME` | Sim | `qsoft_app` | Usuário local do banco |
| `DB_PASSWORD` | Sim | valor conhecido no exemplo | Senha exclusiva do ambiente local |
| `AUTH_JWT_SECRET` | Sim | valor conhecido no exemplo | Assinatura JWT exclusiva do ambiente local |
| `POSTGRES_PORT` | Não | `5432` | Porta PostgreSQL publicada no host |
| `BACKEND_PORT` | Não | `8080` | Porta HTTP do backend no host |
| `BFF_PORT` | Não | `3001` | Porta local do BFF |
| `FRONTEND_PORT` | Não | `5173` | Porta HTTP do frontend no host |
| `VITE_API_URL` | Não | vazio | Mantém `/api` na mesma origem do frontend |
| `VITE_EMPRESA_ID` | Não | vazio | Empresa exibida pela tela; o backend valida o mesmo tenant no JWT |
| `METRICS_API_COLLABORATOR_PATH` | Não, até a SUI-356 publicar a rota | vazio | Caminho da API de métricas usado pelo BFF para colaborador |
| `METRICS_API_MANAGER_PATH` | Não, até a SUI-356 publicar a rota | vazio | Caminho da API de métricas usado pelo BFF para gestor |
| `METRICS_API_COMPANY_ADMIN_PATH` | Não, até a SUI-356 publicar a rota | vazio | Caminho da API de métricas usado pelo BFF para admin da empresa |
| `OPENAI_API_KEY` | Não | vazio | Somente para chamada real ao provedor |

As demais variáveis e valores seguros estão documentados em `backend/.env.example`.

## Inicialização completa

```powershell
docker compose --env-file backend/.env up --build --detach
docker compose --env-file backend/.env ps
```

O PostgreSQL fica disponível primeiro. Quando ele estiver saudável, o backend inicia,
conecta-se ao banco e aplica automaticamente as migrations Flyway. O BFF inicia depois do
backend e o frontend inicia quando backend e BFF estiverem saudáveis.

Endereços padrão:

- frontend: `http://127.0.0.1:5173`;
- frontend health: `http://127.0.0.1:5173/health`;
- backend health: `http://127.0.0.1:8080/actuator/health`;
- BFF health: `http://127.0.0.1:3001/health`;
- PostgreSQL: `127.0.0.1:5432`.

## Smoke test reproduzível

O comando abaixo valida o Compose, constrói e inicia os serviços, aguarda os health checks,
confirma que `/api` atravessa o Nginx e recebe `401` do backend e que `/api/bff` recebe `401`
do BFF sem autenticação, e compara a quantidade aplicada pelo Flyway com as migrations:

```powershell
pwsh ./scripts/environment/Test-Sprint2Environment.ps1
```

Para comprovar a inicialização em banco completamente limpo, use `-ResetData`. Essa opção
remove somente os containers e o volume PostgreSQL deste projeto Docker, apagando os dados
locais existentes:

```powershell
pwsh ./scripts/environment/Test-Sprint2Environment.ps1 -ResetData
```

O resultado esperado possui `status: SUCCESS`, os serviços `postgres`, `backend`, `bff` e
`frontend`, os três health checks ativos, `apiProxyStatus: 401`, `bffProxyStatus: 401` e o
mesmo número de migrations aplicadas e versionadas.

Os caminhos upstream dos dashboards permanecem vazios no exemplo até a SUI-356 publicar
as rotas oficiais. BFF e frontend ficam saudáveis, mas a consulta de cada visão responde
`503` enquanto sua variável `METRICS_API_*_PATH` não estiver configurada.

O mesmo smoke é executado em ambiente Linux limpo pelo workflow
`.github/workflows/docker-environment.yml`. A validação manual local continua útil para
diagnosticar particularidades do Docker Desktop e conflitos de porta.

## Encerramento

Preserve o banco local:

```powershell
docker compose --env-file backend/.env down
```

Remova também o volume descartável, somente quando a perda dos dados locais for aceitável:

```powershell
docker compose --env-file backend/.env down --volumes
```

## Diagnóstico de portas e configuração

### Porta ocupada

Confira os containers e processos que já utilizam as portas:

```powershell
docker compose --env-file backend/.env ps
Get-NetTCPConnection -State Listen | Where-Object LocalPort -In 5432, 8080, 3001, 5173
```

Altere somente as portas publicadas em `backend/.env`, por exemplo:

```dotenv
POSTGRES_PORT=5433
BACKEND_PORT=8081
BFF_PORT=3002
FRONTEND_PORT=5174
```

Não altere `DB_HOST=postgres` nem a porta interna `5432` configurada no Compose. O proxy
do frontend usa a rede interna e continua apontando para `backend:8080`.

### Docker não está disponível

Se aparecer erro relacionado a `docker_engine`, abra o Docker Desktop ou inicie o Docker
Engine e aguarde `docker version` apresentar as seções Client e Server.

### Variável obrigatória ausente

Recrie o arquivo local a partir do exemplo e confira a configuração interpolada:

```powershell
docker compose --env-file backend/.env config --quiet
```

Esse comando valida a configuração sem iniciar serviços. Não publique a saída completa
de `docker compose config`, pois ela pode conter os valores das variáveis secretas.

### Credencial do banco não confere

O PostgreSQL aplica usuário e senha somente quando cria um volume novo. Se as credenciais
forem alteradas depois, restaure os valores anteriores ou, em ambiente descartável, execute
o smoke test com `-ResetData`.

### Serviço não fica saudável

Consulte o estado e os logs sem imprimir o arquivo de ambiente:

```powershell
docker compose --env-file backend/.env ps
docker compose --env-file backend/.env logs --tail 100 postgres backend frontend
```

Para descartar cache de construção como causa:

```powershell
docker compose --env-file backend/.env build --no-cache
```

## Rastreabilidade

Este procedimento é o enabler técnico do ambiente reproduzível da Sprint 2. Uma execução
bem-sucedida do workflow `Docker environment smoke` constitui evidência técnica de
reprodução em um runner limpo e independente. A validação de outro integrante e a
aprovação da equipe continuam sendo registradas no Jira/PR.
