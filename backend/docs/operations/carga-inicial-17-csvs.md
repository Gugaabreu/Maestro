# Carga inicial idempotente dos 17 CSVs tratados

## Finalidade e limites

Este processo carrega a base sintética tratada diretamente nas tabelas definitivas do MAESTRO. Ele é uma operação administrativa de implantação, não um endpoint público, e está restrito à empresa de demonstração `C01`, escolhida por concentrar o maior volume de registros de uso de IA. Empresas reais não são aceitas.

A execução exige um usuário ativo com papel `PLATFORM_ADMIN` e a confirmação literal `CARREGAR_DADOS_SINTETICOS_C01`. Os caminhos e identificadores são passados por configuração; credenciais de banco permanecem nas variáveis e perfis já adotados pelo ambiente.

## Mapeamento e ordem referencial

| Ordem | Arquivo | Tabela definitiva | Chave natural |
|---:|---|---|---|
| 1 | `companies.csv` | `companies` | `company_id` |
| 2 | `departments.csv` | `departments` | `department_id` |
| 3 | `employees.csv` | `employees` | `employee_id` |
| 4 | `projects.csv` | `projects` | `project_id` |
| 5 | `ai_tools.csv` | `ai_tools` | `ai_tool_id` |
| 6 | `ai_models.csv` | `ai_models` | `model_id` |
| 7 | `approved_ai_tools.csv` | `approved_ai_tools`, `approved_ai_tool_departments` | empresa + ferramenta |
| 8 | `ai_licenses.csv` | `ai_licenses` | empresa + colaborador + ferramenta + atribuição |
| 9 | `ai_budgets.csv` | `ai_budgets` | empresa + centro de custo + ano + mês |
| 10 | `ai_billing.csv` | `ai_billing` | `billing_id` |
| 11 | `training_records.csv` | `training_records` | `training_id` |
| 12 | `ai_usage_logs.csv` | `ai_usage_logs` | `usage_id` |
| 13 | `security_events.csv` | `security_events` | `event_id` |
| 14 | `issues.csv` | `issues` | `issue_id` |
| 15 | `pull_requests.csv` | `pull_requests` | `pull_request_id` |
| 16 | `builds.csv` | `builds` | `build_id` |
| 17 | `deployments.csv` | `deployments` | `deployment_id` |

Ferramentas e modelos são catálogos globais, mas a carga seleciona somente os identificadores referenciados por `C01`. Arquivos sem `company_id` têm o tenant derivado do projeto; issues e pull requests também validam o tenant do colaborador. Divergência ou referência ausente falha o arquivo.

## Idempotência, conflito e transação

- Cada arquivo recebe SHA-256 e o conjunto recebe um checksum de manifesto.
- Um SHA-256 já concluído para o mesmo tenant e tipo é registrado como `DUPLICATE` e não é reaplicado.
- A mesma chave natural com conteúdo idêntico é contabilizada como existente.
- A mesma chave natural com conteúdo diferente causa falha explícita; não há sobrescrita silenciosa.
- Cada arquivo é uma transação. Uma linha inválida reverte integralmente o arquivo e impede os dependentes; arquivos anteriores permanecem confirmados.
- A reexecução é segura: arquivos concluídos são reconhecidos pelo checksum e o processamento retoma no arquivo corrigido.
- O leitor usa UTF-8 estrito, streaming e lotes de 500 linhas. Assim, `ai_usage_logs.csv` não depende do limite multipart de 5 MB e não é carregado integralmente em memória.

As migrations mantêm `demo_tenants`, `initial_dataset_loads`, `initial_dataset_load_files` e `initial_dataset_file_idempotency`. O relatório JSON contém, por arquivo, linhas lidas, válidas, inseridas, existentes, rejeitadas, ignoradas por pertencerem a outros tenants e o checksum.

## Execução controlada

Pré-condições:

1. migrations aplicadas;
2. os 17 arquivos presentes no mesmo diretório;
3. usuário ativo `PLATFORM_ADMIN` previamente cadastrado;
4. backup ou snapshot do banco antes da primeira homologação;
5. nenhuma outra carga inicial concorrente.

Exemplo PowerShell, usando as configurações de banco do ambiente:

```powershell
./mvnw.cmd spring-boot:run `
  "-Dspring-boot.run.arguments=--spring.main.web-application-type=none --maestro.initial-load.enabled=true --maestro.initial-load.directory=C:\dados\R_Exportado --maestro.initial-load.report=build\initial-load-C01.json --maestro.initial-load.company-id=C01 --maestro.initial-load.actor-id=ID_DO_PLATFORM_ADMIN --maestro.initial-load.confirmation=CARREGAR_DADOS_SINTETICOS_C01"
```

O processo termina com código diferente de zero quando algum arquivo falha. O relatório não inclui credenciais nem conteúdo das linhas.

## Recuperação e rollback

Em caso de falha, consulte `initial_dataset_loads.failure_file`, o registro correspondente em `initial_dataset_load_files` e o relatório JSON. Corrija o CSV ou a referência, mantenha os arquivos já aceitos sem alteração e execute novamente. Não edite a tabela de idempotência manualmente.

O rollback automático cobre o arquivo atual. Para desfazer toda a carga após uma homologação concluída, restaure o snapshot do banco. Exclusão manual em cascata não é procedimento suportado, pois os catálogos de ferramenta e modelo são globais.

## Reconciliação e validação posterior

1. Confirme `status = 'SUCCESS'` em `initial_dataset_loads`.
2. Confirme 17 linhas em `initial_dataset_load_files` para o `load_id`; `SUCCESS` e `DUPLICATE` são conclusivos.
3. Compare as contagens do relatório com as tabelas filtradas por `company_id = 'C01'`.
4. Confirme que `rows_read = rows_valid + rows_rejected + rows_other_tenants` e que `rows_valid = rows_inserted + rows_updated + rows_existing`.
5. Consulte `/api/v1/empresas/C01/metricas` autenticado com os perfis permitidos.
6. Consulte `/api/v1/empresas/C01/ranking` como Administrador da Empresa ou gestor no departamento autorizado.
7. Repita as consultas usando outra empresa e confirme o bloqueio de RBAC/cross-tenant.
8. Reexecute exatamente o mesmo diretório e confirme que os 17 arquivos aparecem como `DUPLICATE`, sem alteração das contagens definitivas.

O fluxo incremental existente permanece separado e continua usando sua API, staging e auditoria próprios.
