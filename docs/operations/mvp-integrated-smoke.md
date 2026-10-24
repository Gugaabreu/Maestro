# Smoke test integrado do MVP (T2.3)

> A execução autenticada requer empresas com massa completa, incompleta e externa ao tenant, além de um departamento externo ao gestor. O script gera evidência JSON tanto em sucesso quanto em falha, sem dados sensíveis.

## Objetivo

Validar o caminho integrado do MVP depois da carga controlada: frontend, proxy Nginx, BFF, backend, PostgreSQL, autenticação, dashboards de métricas e bloqueios de escopo.

O teste não substitui as suítes de unidade, integração e segurança. Ele impede a aprovação quando o cenário principal não estiver disponível de ponta a ponta.

## Pré-requisitos

1. Banco descartável com a fixture de homologação preparada por `Prepare-MvpMetricsE2eFixture.ps1` ou massa equivalente.
2. Contas ativas para `TENANT_ADMIN`, `MANAGER`, `COLLABORATOR` e `PLATFORM_ADMIN`.
3. Baseline sanitizado contendo período, filtros, esperado e MET-01 a MET-10 para os cinco cenários reconciliados.
4. Credenciais somente no ambiente local ou cofre do ambiente compartilhado; nunca em arquivos versionados ou evidências.

```powershell
$env:MVP_SMOKE_TENANT_ADMIN_EMAIL = '...'
$env:MVP_SMOKE_TENANT_ADMIN_PASSWORD = '...'
$env:MVP_SMOKE_PLATFORM_ADMIN_EMAIL = '...'
$env:MVP_SMOKE_PLATFORM_ADMIN_PASSWORD = '...'
$env:MVP_SMOKE_MANAGER_EMAIL = '...'
$env:MVP_SMOKE_MANAGER_PASSWORD = '...'
$env:MVP_SMOKE_COLLABORATOR_EMAIL = '...'
$env:MVP_SMOKE_COLLABORATOR_PASSWORD = '...'
$env:MVP_SMOKE_DEMO_COMPANY_ID = '...'
$env:MVP_SMOKE_INCOMPLETE_COMPANY_ID = '...'
$env:MVP_SMOKE_OTHER_COMPANY_ID = '...'
$env:MVP_SMOKE_OTHER_DEPARTMENT_ID = '...'
$env:MVP_SMOKE_OTHER_EMPLOYEE_ID = '...'
```

Para reproduzir julho/2026 da S3.8, configure `BFF_DASHBOARD_REFERENCE_DATE=2026-08-01` em `backend/.env` e utilize `MONTHLY`. A consulta resultante cobre exatamente `2026-07-01` até `2026-08-01`. Quando a variável estiver ausente, o BFF usa a data corrente.

## Preparação e execução

Na raiz do repositório:

```powershell
pwsh ./scripts/environment/Test-Sprint2Environment.ps1 `
  -EnvironmentFile backend/.env `
  -ResetData

pwsh ./scripts/environment/Prepare-MvpMetricsE2eFixture.ps1 `
  -EnvironmentFile backend/.env

pwsh ./scripts/environment/New-MvpMetricsE2eBaseline.ps1

pwsh ./scripts/environment/Test-MvpIntegratedSmoke.ps1 `
  -EnvironmentFile backend/.env `
  -DashboardPeriod MONTHLY `
  -ReconciliationBaselinePath artifacts/smoke/mvp-metrics-e2e-baseline.json `
  -EvidencePath artifacts/smoke/mvp-integrated-YYYYMMDD.json
```

O smoke integrado não aceita `-ResetData`, pois destruiria a massa que ele precisa validar.

## Cenários verificados

| Cenário | Resultado esperado |
| --- | --- |
| Infraestrutura | PostgreSQL, backend, BFF e frontend ativos; health checks e migrations consistentes. |
| Frontend | Página React entregue pelo Nginx. |
| Autenticação | Sessão Bearer válida para os quatro perfis. |
| Admin da empresa | MET-01 a MET-10 apenas no tenant autenticado. |
| Admin da plataforma | Consulta explícita e auditada da empresa de demonstração. |
| Gestor | Métricas limitadas ao departamento atribuído. |
| Colaborador | Métricas limitadas ao próprio colaborador. |
| Ausência versus zero | Massa incompleta contém `INCONCLUSIVO`/`AUSENTE` com valor nulo e `CONCLUSIVO` com valor zero. |
| Isolamento | Tentativas cross-tenant, cross-department e cross-user retornam HTTP 403 sem métricas. |

Nos cenários completos, o script exige MET-01 a MET-10. No cenário incompleto, uma métrica `INCONCLUSIVO` mantém valor nulo; se for omitida, é normalizada como `AUSENTE`. Ausência nunca é convertida em zero.

## Evidência e bloqueio

A evidência contém horário UTC, branch, revisão, infraestrutura, alias não pessoal, perfil, período, filtros, esperado, obtido, fórmula e comparações. Não contém e-mail, senha, JWT, chave de API, prompt ou resposta de IA.

Sem `-ReconciliationBaselinePath`, o modo padrão grava `BLOCKED` e termina com código `2`. Com baseline, compara período, filtros, valor, unidade, estado e tolerância. `-ReconciliationMode ContractOnly` serve somente para diagnóstico e não conclui a SUI-360.

Valide os contratos e o artefato com:

```powershell
pwsh ./scripts/environment/Test-MvpReconciliationContract.ps1
pwsh ./scripts/environment/Test-MvpSmokeEvidenceContract.ps1
pwsh ./scripts/environment/Test-MvpSmokeEvidence.ps1 `
  -EvidencePath artifacts/smoke/mvp-integrated-YYYYMMDD.json
```

Qualquer falha de inicialização, autenticação, reconciliação ou isolamento é impeditiva. Registre no Jira revisão, evidência sanitizada, cenário, esperado, obtido, severidade e passos reproduzíveis; depois reexecute o fluxo completo.

## Relação com CI

O workflow de infraestrutura pode rodar em pull requests. A homologação autenticada depende de massa e credenciais não versionadas, devendo ocorrer em ambiente confiável ou workflow com secrets e preparação descartável controlada.
