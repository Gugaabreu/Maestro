# SUI-349 — Homologar Ciclo E2E dos 17 CSVs

## Objetivo

Homologar a entrega vertical do EP-02, da autenticação e análise do CSV até staging, preview, confirmação, persistência, idempotência, histórico, relatório e visualização no frontend.

O frontend desta task é exclusivamente de consulta. O envio de arquivos permanece disponível pelo contrato HTTP já documentado e não foi exposto na interface, conforme decisão de escopo.

## Fontes avaliadas

Os 17 arquivos de referência estão versionados em `Sprints/Sprint1/SUI-141/R_Exportado/`:

| Arquivo | Reconhecimento | Resultado contratual atual |
|---|---|---|
| `companies.csv` | `COMPANIES` | staging validado; confirmação rejeitada explicitamente |
| `departments.csv` | `DEPARTMENTS` | staging validado; confirmação rejeitada explicitamente |
| `employees.csv` | `EMPLOYEES` | staging validado; confirmação rejeitada explicitamente |
| `ai_tools.csv` | `AI_TOOLS` | staging validado; confirmação rejeitada explicitamente |
| `ai_models.csv` | `AI_MODELS` | staging validado; confirmação rejeitada explicitamente |
| `ai_usage_logs.csv` | `AI_USAGE_LOGS` | staging, confirmação e persistência atômica |
| `ai_billing.csv` | `AI_BILLING` | staging validado; confirmação rejeitada explicitamente |
| `ai_budgets.csv` | `AI_BUDGETS` | staging validado; confirmação rejeitada explicitamente |
| `ai_licenses.csv` | `AI_LICENSES` | staging validado; confirmação rejeitada explicitamente |
| `training_records.csv` | `TRAINING_RECORDS` | staging validado; confirmação rejeitada explicitamente |
| `approved_ai_tools.csv` | `APPROVED_AI_TOOLS` | staging validado; confirmação rejeitada explicitamente |
| `security_events.csv` | `SECURITY_EVENTS` | staging validado; confirmação rejeitada explicitamente |
| `projects.csv` | `PROJECTS` | staging validado; confirmação rejeitada explicitamente |
| `pull_requests.csv` | `PULL_REQUESTS` | staging validado; confirmação rejeitada explicitamente |
| `issues.csv` | `ISSUES` | staging validado; confirmação rejeitada explicitamente |
| `builds.csv` | `BUILDS` | staging validado; confirmação rejeitada explicitamente |
| `deployments.csv` | `DEPLOYMENTS` | staging validado; confirmação rejeitada explicitamente |

Os arquivos oficiais podem exceder o limite operacional de 5 MB ou 10.000 linhas. O teste HTTP integrado usa uma amostra representativa de uma linha derivada do contrato de cada arquivo, preservando cabeçalhos, tipos e relacionamentos. O teste `CsvOficiaisPreflightTests` lê os 17 arquivos oficiais sem modificá-los e comprova automaticamente sua classificação por nome, tamanho, quantidade de registros e esquema v1.

### Preflight automatizado dos arquivos oficiais

A inspeção dos arquivos existentes encontrou divergências que devem ser rejeitadas explicitamente, sem carga parcial:

- `ai_usage_logs.csv`: 31.251.746 bytes e 269.515 registros; excede os limites de 5 MB e 10.000 linhas.
- `builds.csv`: 12.414 registros; excede o limite de 10.000 linhas.
- `ai_billing.csv`: possui a coluna adicional `amount_normalized`, ausente no contrato v1.
- `ai_models.csv`: possui a coluna adicional `tipo_cobranca`, ausente no contrato v1.
- `ai_tools.csv`: possui a coluna adicional `is_subscription`, ausente no contrato v1.
- `employees.csv`: possui a coluna adicional `usa_ia`, ausente no contrato v1.

Essas rejeições são comportamento esperado do contrato estrito atual. Os arquivos não foram modificados silenciosamente para fazê-los passar. Os outros onze arquivos possuem cabeçalho estrutural compatível; a aceitação de suas linhas ainda depende do tenant autenticado e dos tipos de cada campo. A classificação acima é validada por teste, enquanto o comportamento HTTP de cada categoria de rejeição é validado em `ImportacaoEndpointTests`.

## Evidências automatizadas

O cenário `homologaCicloE2EDosDezesseteCsvsComTenantIdempotenciaErrosERelatorio`, em `ImportacaoEndpointTests`, comprova em uma execução HTTP autenticada:

1. reconhecimento e staging dos 17 tipos;
2. associação dos 17 lotes ao tenant autenticado;
3. preview válido de cada tipo;
4. confirmação e persistência atômica de `ai_usage_logs.csv`;
5. rejeição explícita da confirmação dos tipos cuja persistência final não pertence ao fluxo atual;
6. reenvio idêntico sem duplicação da carga final;
7. referência organizacional inexistente com motivo verificável;
8. esquema inválido sem carga parcial;
9. bloqueio cross-tenant tanto para token incorreto quanto para tenant diferente;
10. reconciliação do relatório: `total = aceitos + rejeitados + corrigidos + pendentes + cancelados`.

No frontend, `ImportsPageTests` e os testes do serviço comprovam:

- consulta do histórico e relatório usando o tenant da sessão;
- exibição das contagens reais e indicador de reconciliação;
- consulta de detalhe e preview;
- ausência de controles de upload;
- rota exclusiva para administrador.

O contrato de autorização permite que `TENANT_ADMIN` consulte histórico, relatório, lote e preview do próprio tenant. Upload, confirmação e cancelamento permanecem exclusivos de `TENANT_USER`; acesso cross-tenant continua negado. O mesmo conjunto de cenários HTTP é incluído no perfil Maven `postgres-integration` por `ImportacaoPostgreSqlIT`.

## Como executar

### Backend

Requer Java 25 e Maven 3.9 ou superior:

```powershell
cd backend
mvn -Dtest=ImportacaoEndpointTests test
```

Para executar também a evidência sobre os arquivos oficiais:

```powershell
cd backend
mvn -Dtest=CsvOficiaisPreflightTests,ImportacaoEndpointTests test
```

Para executar toda a suíte:

```powershell
cd backend
mvn test
```

### Frontend

```powershell
cd frontend
npm ci
npm test
npm run build
```

Após autenticar como administrador, acesse `/admin/importacoes`. A página consulta o tenant da sessão e exibe histórico, totais reconciliados, status e preview dos lotes reais já processados.

## Rastreabilidade do DoD

| Critério | Evidência |
|---|---|
| 17 tipos reconhecidos ou rejeitados explicitamente | preflight dos arquivos oficiais, matriz acima e cenário HTTP com amostras contratuais |
| lote associado ao tenant correto | asserções de `empresaId` nos 17 lotes |
| reprocessamento idempotente | reenvio retorna `DUPLICADO`, mantém uma linha final, não cria novas linhas de staging nem custos/eventos derivados |
| arquivo inválido sem carga parcial silenciosa | esquema inválido e lote `COM_ERROS` preservam a contagem final |
| relacionamento inválido verificável | `employee_id` inexistente aparece no preview |
| relatório reconciliável | asserção dos cinco totais contra `total` |
| frontend com resultado real | página conectada a tentativas, relatório, lote e preview |
| cross-tenant bloqueado | HTTP 403 para token fora do escopo e 404 para recurso de outro tenant |
| evidências versionadas | este documento e testes automatizados da branch |

## Limites da homologação

Cada arquivo corresponde a um lote independente associado ao mesmo tenant; não existe atualmente uma entidade agregadora para representar os 17 arquivos como um único lote. A persistência final implementada no fluxo atual é exclusiva de `ai_usage_logs.csv`; os outros dezesseis tipos permanecem disponíveis no staging e têm confirmação rejeitada explicitamente. Custos, créditos e eventos derivados não são produzidos pela confirmação de `ai_usage_logs.csv` nesta versão, e a idempotência comprova que essas tabelas permanecem inalteradas.
