# MAESTRO BFF

Back-for-Frontend separado da aplicação React e da API de negócio Spring Boot.
O serviço recebe requisições do frontend e encaminha consultas à API de métricas e
operações administrativas de empresas, pessoas e departamentos, preservando o token para
o backend aplicar RBAC.

## Estado desta entrega

Esta estrutura implementa o serviço HTTP, health check, encaminhamento do Bearer token,
proteção contra parâmetros que tentem trocar o colaborador ou o escopo organizacional e
rotas administrativas limitadas aos recursos organizacionais previstos. Há rotas separadas para colaborador,
gestor e admin da empresa. O contrato HTTP definitivo da API de métricas pertence à SUI-356
e ainda precisa ser publicado. Por isso, as integrações upstream são configuradas por
ambiente e retornam `503` quando a rota correspondente ainda não está configurada. O BFF
preserva a resposta da API sem afirmar se os dados são reais ou sintéticos. O mapeamento
final para o contrato de cada dashboard depende do formato que a SUI-356 publicar. O BFF não
calcula métricas nem acessa banco/CSV. A consulta privilegiada do Admin Geral depende do
fluxo auditado da SUI-357 e ainda não está exposta.

## Executar localmente

Requer Node.js 22 ou superior. A aplicação usa módulos nativos do Node, sem dependências
externas.

```powershell
cd bff
npm test
npm start
```

O health check fica em `http://localhost:3000/health`. Para encaminhar consultas, configure:

```dotenv
PORT=3000
BACKEND_API_BASE_URL=http://localhost:8080
METRICS_API_BASE_URL=http://localhost:8080
METRICS_API_COLLABORATOR_PATH=<rota publicada pela SUI-356>
METRICS_API_MANAGER_PATH=<rota publicada pela SUI-356>
METRICS_API_COMPANY_ADMIN_PATH=<rota publicada pela SUI-356>
```

Não configure uma rota aproximada: use o caminho e o formato confirmados pelo contrato da
SUI-356. A API de métricas valida o JWT e deriva a identidade do usuário autenticado.

## Endpoint inicial

`GET /api/bff/dashboards/collaborator?period=BIMONTHLY`

Rotas também reservadas para `GET /api/bff/dashboards/manager` e
`GET /api/bff/dashboards/company-admin`.

Períodos aceitos: `BIMONTHLY`, `QUARTERLY` e `SEMESTERLY`. A identidade do colaborador não
é aceita em query string; a requisição exige `Authorization: Bearer <token>` e encaminha
esse token à API. Até a configuração do endpoint da SUI-356, a resposta de consulta é `503`.

## Operações administrativas do moderador

O BFF encaminha, preservando o Bearer token, operações de empresas em
`/api/bff/admin/companies`, gestão de pessoas em `/api/bff/admin/people` e departamentos em
`/api/bff/admin/departments`. Ações de gerentes usam
`/api/bff/admin/companies/{companyId}/managers`. O backend continua responsável por aplicar
RBAC e isolamento. O BFF limita corpos JSON a 64 KiB, valida os filtros aceitos e usa uma
lista fechada de rotas; não é um proxy para caminhos arbitrários.

- `src/domain`: validações e regras simples do contrato de entrada.
- `src/application`: caso de uso e orquestração.
- `src/infrastructure`: adaptadores HTTP para as APIs de métricas e organizacional.
- `src/server.js`: rotas HTTP, limites de entrada e respostas do BFF.
- `test`: testes de contrato HTTP usando o test runner nativo do Node.
