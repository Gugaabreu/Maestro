# Smoke test integrado do MVP (T2.3)

> Atualização de controle: a execução autenticada requer duas empresas carregadas, um departamento externo ao gestor e a variável `MVP_SMOKE_OTHER_DEPARTMENT_ID`. O script valida esses dados pelo fluxo privilegiado e gera evidência JSON tanto em sucesso quanto em falha, sem dados sensíveis.

## Objetivo

Validar rapidamente o caminho integrado do MVP depois da carga inicial controlada: frontend, proxy Nginx, BFF, backend, PostgreSQL, autenticação, dashboards de métricas e bloqueio cross-tenant.

O teste não substitui a suíte de unidade, integração, segurança ou a revisão visual manual. Ele impede uma aprovação de Review ou homologação quando o cenário principal não estiver disponível de ponta a ponta.

## Pré-requisitos

1. A implementação da SUI-372 deve ter concluído a carga idempotente dos 17 CSVs em um tenant de demonstração.
2. Deve existir também uma segunda empresa de demonstração; seu identificador será usado somente para confirmar a negação cross-tenant.
3. O tenant de demonstração deve ter contas ativas e autorizadas para `TENANT_ADMIN`, `MANAGER` e `COLLABORATOR`; o ambiente também deve possuir um `PLATFORM_ADMIN` de demonstração.
4. As credenciais abaixo devem existir apenas no ambiente local ou no cofre do ambiente compartilhado. Nunca as versione em `.env.example`, documentação, logs ou evidências.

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
$env:MVP_SMOKE_OTHER_COMPANY_ID = '...'
$env:MVP_SMOKE_OTHER_DEPARTMENT_ID = '...'
```

O arquivo `backend/.env` continua responsável somente pela infraestrutura local (banco, JWT e portas). As variáveis acima são lidas do processo que executa o smoke e não são repassadas ao relatório JSON.

## Execução

Na raiz do repositório:

```powershell
pwsh ./scripts/environment/Test-MvpIntegratedSmoke.ps1 `
  -EnvironmentFile backend/.env `
  -EvidencePath artifacts/smoke/mvp-integrated-YYYYMMDD.json
```

Se for necessário iniciar em banco descartável, execute primeiro o smoke base com `-ResetData`, depois a carga SUI-372 e somente então este smoke autenticado. O smoke integrado não aceita `-ResetData`, pois destruiria os dados de demonstração de que ele depende.

```powershell
pwsh ./scripts/environment/Test-Sprint2Environment.ps1 `
  -EnvironmentFile backend/.env `
  -ResetData

# Execute a carga SUI-372 no tenant de demonstração aqui.

pwsh ./scripts/environment/Test-MvpIntegratedSmoke.ps1 `
  -EnvironmentFile backend/.env
```

## Cenários verificados

| Cenário | Resultado esperado |
| --- | --- |
| Infraestrutura | PostgreSQL, backend, BFF e frontend ativos; health checks e migrations consistentes. |
| Frontend | A página inicial é entregue pelo Nginx e possui o elemento raiz React. |
| Autenticação | Login pela rota exposta pelo frontend retorna sessão Bearer válida para os quatro perfis do MVP. |
| Admin da empresa | `GET /api/bff/dashboards/company-admin?period=BIMONTHLY` retorna contrato com MET-01 a MET-10. |
| Admin da plataforma | `GET /api/bff/dashboards/platform-admin?period=BIMONTHLY&companyId=...` consulta a empresa de demonstração pelo fluxo privilegiado. |
| Gestor | `GET /api/bff/dashboards/manager?period=BIMONTHLY` retorna contrato no escopo do departamento atribuído. |
| Colaborador | `GET /api/bff/dashboards/collaborator?period=BIMONTHLY` retorna contrato no escopo do próprio colaborador. |
| Isolamento multiempresa | Admin de tenant recebe `403` ao consultar métricas da outra empresa e a resposta não contém indicadores. |

O script aceita estados conclusivos e inconclusivos nas métricas: ausência de dado não é convertida em zero. A carga da SUI-372 é o passo que torna os dados demonstráveis; o smoke verifica a disponibilidade e o contrato já integrado.

## Evidência e bloqueio

Em sucesso, o script devolve JSON contendo horário UTC, branch, revisão Git, ambiente, migrations e cenários aprovados. O artefato não contém e-mail, senha, token, resposta de IA, prompt nem valores de métricas.

Uma falha em inicialização, login, dashboard ou bloqueio cross-tenant é impeditiva. Registre no Jira um bug com:

- revisão/branch e arquivo de evidência;
- comando utilizado, sem credenciais;
- cenário, resultado esperado e resultado observado;
- logs sanitizados dos serviços envolvidos;
- severidade e passos reproduzíveis.

Após a correção, reexecute todo o smoke — não apenas o cenário que falhou — e anexe a nova evidência à task T2.3.

## Relação com CI

O workflow `Docker environment smoke` continua executando o smoke de infraestrutura em pull requests e na `main`. O fluxo autenticado depende de dados de demonstração e credenciais não versionadas; portanto, deve ser executado em ambiente confiável após a carga SUI-372, ou em um workflow futuro que receba esses valores via secrets e prepare o dataset de demonstração de forma controlada.
