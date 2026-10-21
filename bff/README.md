# MAESTRO BFF

O BFF atende as telas de dashboards e consulta a API de métricas do backend. Ele encaminha o bearer token, monta os intervalos do período selecionado e combina os resultados do intervalo atual e do imediatamente anterior. Não calcula fórmulas de negócio e não acessa banco de dados ou CSV.

## Contrato do dashboard

As rotas são `GET /api/bff/dashboards/collaborator`, `GET /api/bff/dashboards/manager`, `GET /api/bff/dashboards/company-admin` e `GET /api/bff/dashboards/platform-admin`.

Parâmetros aceitos:

- `period`: `BIMONTHLY` (2 meses completos), `QUARTERLY` (3 meses completos) ou `SEMESTERLY` (6 meses completos). O padrão é `BIMONTHLY`.
- `departmentId` e `toolId`: opcionais; a API de métricas valida se o usuário tem acesso ao filtro.
- `companyId`: aceito somente na rota `platform-admin`, obrigatório e escolhido a partir do catálogo administrativo protegido.

O BFF consulta a API oficial `GET /api/v1/empresas/{empresaId}/metricas` duas vezes, com `inicio`, `fim`, `departamentoId` e `ferramentaId`. Nas rotas de colaborador, gestor e administrador da empresa, o identificador é lido do token. Na rota de plataforma, é usado o `companyId` escolhido. Em ambos os casos o bearer original é encaminhado e o backend valida assinatura e escopo; para `PLATFORM_ADMIN`, confirma a empresa e registra a consulta privilegiada.

A resposta contém a versão da fórmula, os dois intervalos e a lista de métricas MET-01 a MET-10 que a API retornou. Cada métrica mantém valor, unidade, estado e cobertura para os dois períodos. O BFF só copia os campos previstos no contrato; prompts, respostas e campos desconhecidos do backend não são repassados.

Zero válido continua sendo `0`; valor indisponível continua `null`. A API atual representa os estados como `CONCLUSIVO` e `INCONCLUSIVO` e informa cobertura. Ela ainda não tem um estado separado de N/A; por isso o BFF preserva os estados disponíveis sem inventar uma classificação.

## Executar localmente

Requer Node.js 22 ou superior.

```powershell
cd bff
npm test
npm start
```

Configure `METRICS_API_BASE_URL` (por exemplo, `http://localhost:8080`). No Docker Compose ela aponta para `http://backend:8080`. O health check fica em `http://localhost:3000/health`.

## Segurança e escopos

O navegador não pode escolher empresa nas rotas de colaborador, gestor ou administrador da empresa. Somente a rota de plataforma aceita `companyId`, após seleção no catálogo protegido para esse perfil. Filtros de departamento e ferramenta também são validados pelo backend, que continua sendo a autoridade de autorização e isolamento multiempresa. Respostas 401 e 403 são preservadas sem detalhes internos e todas as respostas do BFF usam `Cache-Control: no-store`.
