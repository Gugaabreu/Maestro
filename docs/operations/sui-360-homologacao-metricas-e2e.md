# SUI-360 — Homologação E2E de métricas, ausências e perfis

## Objetivo

Homologar MET-01 a MET-10 entre dados tratados, backend, BFF e interface para Colaborador, Executivo (papel técnico `MANAGER`), Admin da Empresa (`TENANT_ADMIN`) e Admin Geral (`PLATFORM_ADMIN`).

## Fontes de referência

- SUI-359/S3.8: pacote `SUI359_pacote_reconciliacao_10_metricas_17_CSVs_v0.4.4-rc8.zip` e relatório RC8 anexados no Jira.
- `backend/R_Exportado`: conjunto versionado dos 17 CSVs tratados.
- `scripts/environment/Test-MvpIntegratedSmoke.ps1`: smoke autenticado entre frontend, BFF, backend e PostgreSQL.

## Matriz de homologação

| Cenário | Perfil | Escopo esperado | Período e filtros | Esperado | Evidência automatizada |
| --- | --- | --- | --- | --- | --- |
| Painel individual | `COLLABORATOR` | Somente o próprio colaborador | Período selecionado; ferramenta opcional | API determina `funcionarioId`; nenhuma identidade é aceita do navegador | `AutenticacaoEndpointTests`, `dashboard.test.js`, `CollaboratorDashboard.test.tsx` |
| Painel executivo | `MANAGER` | Único departamento gerenciado | Período selecionado; ferramenta opcional | Outro departamento retorna HTTP 403 sem métricas | `AutenticacaoEndpointTests`, `dashboard.test.js`, `ManagerDashboard.test.tsx` |
| Administração da empresa | `TENANT_ADMIN` | Todos os departamentos do próprio tenant | Período, departamento e ferramenta | Outra empresa retorna HTTP 403 | `AutenticacaoEndpointTests`, `dashboard.test.js`, `AdminDashboard.test.tsx` |
| Administração geral | `PLATFORM_ADMIN` | Empresa explicitamente selecionada e existente | Período, empresa, departamento e ferramenta | Consulta privilegiada é autorizada pelo backend e auditada | `AutenticacaoEndpointTests`, `dashboard.test.js`, `AdminDashboard.test.tsx` |
| Dez métricas | Todos | Escopo derivado da sessão | Julho/2026, janela mensal controlada | MET-01 a MET-10, versão, período, valor, unidade e cobertura atravessam o BFF sem alteração | `bff/test/dashboard.test.js` |
| Zero válido | Todos | Escopo autorizado | Recorte com valor calculável igual a zero | Estado `CONCLUSIVO`, valor `0` e unidade exibida | `DashboardMetricGrid.test.tsx` |
| Ausência/inconclusivo | Todos | Escopo autorizado | Fonte ausente ou denominador zero | Métrica omitida pela API aparece como `Não retornado`; métrica inconclusiva preserva valor nulo e motivo; nenhuma delas é substituída por zero | `DashboardMetricGrid.test.tsx` e `ConsultarMetricasMvpServiceTests` |

## Execução automatizada

```powershell
Set-Location backend
./mvnw.cmd clean verify

Set-Location ../bff
npm test

Set-Location ../frontend
npm test -- --run
npm run build
npm run test:e2e -- metrics-profiles.spec.ts
```

Para o fluxo integrado em execução, configure as credenciais exclusivamente como variáveis do processo e siga `docs/operations/mvp-integrated-smoke.md`. A evidência JSON deve ser gravada em `artifacts/smoke/` e anexada à SUI-360.

A evidência gerada contém, para cada perfil, alias não pessoal do usuário, período, filtros, MET-01 a MET-10 obtidas, unidade, estado, cobertura e versão da fórmula. As negações cross-tenant, cross-department e cross-user registram HTTP esperado e obtido. Enquanto a comparação numérica estiver pendente, cada cenário fica marcado como `PENDING_SUI_372_AND_S3_8_COMPARISON`, impedindo aceite silencioso.

## Reconciliação e bloqueios objetivos

A homologação automatizada usa uma massa mínima e determinística, derivada dos casos reconciliados, em banco PostgreSQL descartável. A fixture `scripts/environment/mvp-metrics-e2e-fixture.sql` separa tenant completo, tenant incompleto e tenant externo, além dos quatro perfis e dos recortes de departamento/usuário. O baseline `artifacts/smoke/mvp-metrics-e2e-baseline.json` registra os valores esperados independentemente da resposta da API.

Essa abordagem permite executar a validação sem depender da carga operacional da SUI-372 e sem modificar uma base preservada. Qualquer divergência de período, filtros, valor, unidade ou estado impede `SUCCESS`. A validação em ambiente publicado continua sendo uma etapa operacional distinta quando esse ambiente existir.

O smoke usa `ReconciliationMode=Required` por padrão. Sem `-ReconciliationBaselinePath`, grava `BLOCKED` e retorna código `2`. Com o baseline sanitizado, compara período, filtros, valor, unidade e estado das dez métricas, respeita a tolerância de cada item e somente grava `SUCCESS` quando todas as comparações coincidirem. O modo `ContractOnly` existe somente para diagnósticos de contrato e não vale como aceite desta task.

Como a S3.8 referencia julho/2026 e MET-05 a MET-08 exigem janela mensal, a homologação deve definir `BFF_DASHBOARD_REFERENCE_DATE=2026-08-01` no arquivo de ambiente e executar `Test-MvpIntegratedSmoke.ps1 -DashboardPeriod MONTHLY`. A configuração é interna ao BFF, não pode ser manipulada pelo navegador e não altera produção quando estiver ausente.

Cada cenário do baseline deve conter `period`, `filters` e dez itens em `metrics`. Cada item utiliza o formato `{ "metricId": "MET-01", "value": 10, "unit": "CHAMADAS", "status": "CONCLUSIVO", "tolerance": 0 }`. Para resultado `INCONCLUSIVO`, `value` deve ser `null`; para `AUSENTE`, `value` e `unit` devem ser `null`. O arquivo deve possuir `platformAdminDemo`, `tenantAdminDashboard`, `managerDashboard`, `collaboratorDashboard` e `incompleteDataDashboard`. O último cenário utiliza uma empresa separada, preparada para comprovar simultaneamente zero válido e ausência real.

O teste Playwright em `frontend/e2e/metrics-profiles.spec.ts` autentica os quatro perfis em navegador real. Ele usa as mesmas variáveis `MVP_SMOKE_*`, além de `E2E_BASE_URL`, `MVP_SMOKE_INCOMPLETE_COMPANY_ID`, `MVP_SMOKE_ZERO_METRIC_ID` e `MVP_SMOKE_ABSENT_METRIC_ID`, e grava o relatório JSON em `artifacts/playwright/`. A empresa incompleta não pode ser a mesma usada nos cenários que exigem as dez métricas. Os dois identificadores de métrica apontam, nessa massa controlada, respectivamente para uma métrica conclusiva igual a zero e uma métrica deliberadamente ausente. Instale o navegador uma vez com `npx playwright install chromium`. Traces, vídeos e screenshots ficam desativados para impedir captura de tokens ou dados pessoais; anexe somente o JSON revisado à task.

## Resultado executado em 23/10/2026

- smoke integrado autenticado: `SUCCESS`, sem reconciliações pendentes;
- cinco cenários reconciliados, cada um com MET-01 a MET-10;
- negações cross-tenant, cross-department e cross-user: HTTP 403;
- Playwright: 5 de 5 cenários aprovados;
- frontend: 25 arquivos e 129 testes aprovados;
- build de produção do frontend: aprovado;
- evidência sanitizada: `artifacts/smoke/sui-360-local-e2e.json`.

## Segurança da evidência

Não registrar senha, JWT, chave de API, prompt, resposta de IA nem identificadores pessoais desnecessários. Respostas HTTP 403 não podem conter métricas do escopo negado.
