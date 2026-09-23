# Pré-migração do histórico de importações (V18/V19)

Antes de aplicar a V18 ou a V19 em uma base PostgreSQL preservada, faça um backup e execute a consulta somente-leitura em `backend/src/main/resources/db/preflight/V18__check_import_history.sql`. Por exemplo, na raiz do repositório:

```powershell
psql -h localhost -U seu_usuario -d seu_banco -f backend/src/main/resources/db/preflight/V18__check_import_history.sql
```

O resultado deve ter **zero linhas**. Cada linha encontrada identifica um lote cujo usuário, lote anterior ou lote original duplicado pertence a outra empresa. Nesse caso, não aplique a próxima migração ainda: investigue a origem, corrija o vínculo com aprovação do responsável pelos dados e execute a consulta novamente. Não há correção automática, pois trocar um vínculo pode alterar a trilha de auditoria.

A V18 cria chaves estrangeiras compostas para o histórico. Assim, um vínculo antigo incorreto de usuário pode interromper o backfill. A V19 substitui as chaves estrangeiras simples de `previous_batch_id` e `duplicate_of_batch_id` por chaves compostas com `company_id`: vínculos legados entre tenants fazem a migração falhar, sem correção automática. O teste de integração PostgreSQL deve ser executado no CI após a migração.
