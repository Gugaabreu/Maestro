# MAESTRO BFF

O BFF atende os dashboards e as telas administrativas sem acessar banco de dados ou CSV. Ele encaminha o bearer token às APIs Spring Boot, monta os intervalos selecionados e mantém o backend como autoridade de RBAC e isolamento multiempresa.

## Contrato dos dashboards

As rotas são:

- `GET /api/bff/dashboards/collaborator`;
- `GET /api/bff/dashboards/manager`;
- `GET /api/bff/dashboards/company-admin`;
- `GET /api/bff/dashboards/platform-admin`.

Cada rota também expõe suas opções autorizadas em `GET /api/bff/dashboards/{perfil}/filters`. A rota de plataforma exige `companyId`; as demais derivam a empresa do token. O BFF consulta o catálogo da empresa e devolve somente identificador, nome e provedor das ferramentas, sem preços ou outros campos do catálogo.

Parâmetros aceitos:

- `period`: `BIMONTHLY` (2 meses completos), `QUARTERLY` (3 meses completos) ou `SEMESTERLY` (6 meses completos). O padrão é `BIMONTHLY`.
- `departmentId` e `toolId`: opcionais; a API de métricas valida se o usuário pode usar o filtro.
- `companyId`: aceito somente na rota `platform-admin`, na qual é obrigatório.

O BFF consulta `GET /api/v1/empresas/{empresaId}/metricas` para o período atual e para o período anterior de mesma duração. Nas rotas de colaborador, gestor e administrador da empresa, a empresa é obtida do token. Na rota da plataforma, utiliza-se a empresa selecionada no fluxo administrativo protegido.

A resposta contém as versões das fórmulas, os dois intervalos e MET-01 a MET-10. Cada item preserva valor, unidade, estado e cobertura do período atual e anterior. O BFF permite apenas campos do contrato; prompts, respostas e campos desconhecidos não são repassados.

Zero válido permanece `0` e valor indisponível permanece `null`. Os estados `CONCLUSIVO` e `INCONCLUSIVO` são preservados sem criar classificações adicionais.

## Operações administrativas

O BFF encaminha operações protegidas de:

- empresas em `/api/bff/admin/companies`;
- pessoas em `/api/bff/admin/people`;
- departamentos em `/api/bff/admin/departments`;
- gerentes em `/api/bff/admin/companies/{companyId}/managers`.

As rotas usam lista fechada, preservam o bearer token e limitam corpos JSON a 64 KiB. O backend continua responsável por autorização, validação de vínculo e isolamento.

## Ranking por departamento

- `GET /api/bff/ranking/manager?period=BIMONTHLY|QUARTERLY|SEMESTERLY` consulta o ranking do departamento do gestor; o navegador não escolhe o departamento.
- `GET /api/bff/ranking/company-admin?period=...&departmentId=...` consulta o departamento selecionado pelo Admin da Empresa.
- `GET /api/bff/ranking/company-admin/weights` consulta a configuração vigente.
- `PUT /api/bff/ranking/company-admin/weights` salva os pesos `met03`, `met04` e `met09`, cada um entre 1 e 5.

O BFF deriva o período atual completo usando a mesma regra dos dashboards e encaminha o bearer token à API. O cálculo, a validação de perfil e o isolamento de empresa/departamento continuam no backend. O Admin Geral não recebe ranking nem nomes de colaboradores.

## Segurança

O navegador não escolhe empresa nas rotas de colaborador, gestor ou administrador da empresa. Somente a rota `platform-admin` aceita `companyId`. Respostas `401` e `403` são preservadas sem detalhes internos e todas as respostas usam `Cache-Control: no-store`.

Quando `toolId` é enviado, o BFF confirma que a ferramenta pertence ao catálogo autorizado da empresa antes de consultar os indicadores. Departamentos fora do escopo são recusados pelo backend. O MVP não oferece filtro arbitrário de colaborador, pois nenhum perfil possui autorização para consultar o painel individual de outra pessoa. Também não oferece filtro de modelo: MET-10 não possui essa dimensão no contrato atual, portanto um filtro global por modelo produziria recortes inconsistentes entre indicadores.

A exportação CSV é montada no navegador somente a partir da resposta já autorizada do BFF. O arquivo identifica empresa, escopo, período, departamento e ferramenta aplicados, preserva estados inconclusivos e protege células que poderiam ser interpretadas como fórmulas pela planilha.

## Executar localmente

Requer Node.js 22 ou superior.

```powershell
cd bff
npm test
npm start
```

Variáveis de ambiente:

```dotenv
PORT=3000
BACKEND_API_BASE_URL=http://localhost:8080
METRICS_API_BASE_URL=http://localhost:8080
```

No Docker Compose, as duas APIs apontam para `http://backend:8080`. O health check fica em `http://localhost:3000/health`.

Organização:

- `src/domain`: validações do contrato de entrada;
- `src/application`: casos de uso e orquestração;
- `src/infrastructure`: adaptadores HTTP;
- `src/server.js`: rotas, limites e respostas HTTP;
- `test`: testes de contrato com o test runner nativo do Node.
