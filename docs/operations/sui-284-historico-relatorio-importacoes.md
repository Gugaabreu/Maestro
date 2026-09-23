# SUI-284 — Histórico e relatório de importações

## Objetivo e estado

Persistir a rastreabilidade das tentativas de importação de CSV, inclusive das que falham antes da criação de um lote, e oferecer um relatório reconciliável por empresa e período. A implementação complementa o fluxo de ingestão e reprocessamento da SUI-281.

- Branch: `SUI29-SUI284`.
- Commit da implementação: `88bf089` (`SUI29-SUI284`).
- Contrato HTTP: [`docs/api/importacoes.openapi.yaml`](../api/importacoes.openapi.yaml).

## O que foi implementado

### Registro das tentativas

- O filtro [`TentativaImportacaoFilter`](../../backend/src/main/java/espm/qsoftaigovernance/ingestao/interfaces/TentativaImportacaoFilter.java) inicia uma tentativa para `POST /api/v1/importacoes` depois da autorização HTTP e antes da interpretação do multipart. Por isso, erros como arquivo ausente, tamanho excedido ou formulário inválido podem ficar registrados mesmo sem lote.
- Cada tentativa recebe um UUID, que também é devolvido no cabeçalho `X-Import-Attempt-Id`. O registro identifica empresa, usuário, nome declarado ou lido do arquivo, início, última atividade, término, status e eventual código de falha. O campo `nomeArquivoVerificado` distingue um nome realmente lido do multipart de um nome apenas declarado no cabeçalho `X-Import-Source-Name`.
- O [`HistoricoImportacaoJdbcService`](../../backend/src/main/java/espm/qsoftaigovernance/ingestao/infrastructure/HistoricoImportacaoJdbcService.java) inicia e registra falhas em transações independentes. Assim, uma falha de validação ou rollback da carga não apaga a tentativa. O serviço também mantém atividade periódica durante o upload e evita que um heartbeat em andamento concorra com o bloqueio transacional da tentativa.
- O [`RegistrarTentativaImportacaoService`](../../backend/src/main/java/espm/qsoftaigovernance/ingestao/application/internal/RegistrarTentativaImportacaoService.java) grava o lote e conclui seu histórico na mesma transação. Se a conclusão do histórico falhar, a persistência do lote é revertida.
- Confirmação e cancelamento de um lote atualizam o status e os contadores de sua tentativa original. Tentativas interrompidas sem lote são marcadas como `FALHOU` depois de 15 minutos sem atividade **quando o histórico ou relatório daquele tenant é consultado**.

### Contadores e correções

- O relatório apresenta `total`, `aceitos`, `rejeitados`, `corrigidos`, `pendentes` e `cancelados`, além da quantidade de tentativas. Os grupos são mutuamente exclusivos: `total = aceitos + rejeitados + corrigidos + pendentes + cancelados`.
- `corrigidos` conta uma linha agora válida cuja chave de negócio corresponde a uma linha rejeitada no lote anterior. A comparação usa a chave, não a posição da linha no CSV, e só entra nessa categoria depois da confirmação.
- O parser e o repositório de staging passaram a preservar a chave recuperável de linhas inválidas. Em lotes legados nos quais ela não foi guardada, `contagemCorrigidosCompleta` sinaliza que a contagem pode ser incompleta; o relatório agrega quantas tentativas têm essa limitação.
- As consultas que calculam correções conferem a empresa do lote atual e do anterior, além das restrições de banco.

### API e isolamento

| Operação | Resultado |
| --- | --- |
| `POST /api/v1/importacoes?empresaId=...` | Upload multipart; retorna `X-Import-Attempt-Id` também nas falhas tratadas após o filtro. |
| `GET /api/v1/importacoes/tentativas?empresaId=...&pagina=0&tamanho=20` | Lista paginada das tentativas do tenant. |
| `GET /api/v1/importacoes/relatorio?empresaId=...&inicio=...&fim=...` | Totais das tentativas iniciadas no intervalo informado. `inicio` é inclusivo; `fim`, exclusivo. |

Os dois novos GETs validam `empresaId`, exigem acesso ao tenant autenticado, consultam o banco com `company_id` e retornam resposta sem cache. Uma tentativa de consulta por usuário de outra empresa recebe HTTP 403.

### Banco de dados e operação

- A [`V18`](../../backend/src/main/resources/db/migration/V18__create_import_attempt_history.sql) cria `import_attempt_history`, índices, restrições de status, datas e reconciliação dos contadores, além de chaves estrangeiras compostas para usuário e lote. Ela preserva os lotes antigos por meio de backfill e acrescenta `record_key` às linhas do staging.
- A [`V19`](../../backend/src/main/resources/db/migration/V19__scope_import_batch_lineage_to_company.sql) exige que `previous_batch_id` e `duplicate_of_batch_id` pertençam à mesma empresa do lote. Dados legados com vínculo entre tenants fazem a migração falhar; não são alterados automaticamente.
- A [consulta de preflight](../../backend/src/main/resources/db/preflight/V18__check_import_history.sql) e a [orientação operacional](import-history-v18.md) devem ser usadas antes das migrações em uma base PostgreSQL preservada. O resultado esperado do preflight é zero linhas. Faça backup e investigue qualquer vínculo apontado antes de aplicar a próxima migração.

## Critérios de aceite

| Critério | Evidência e limite |
| --- | --- |
| Cada tentativa gera histórico, inclusive falha antes da carga final | O filtro registra a tentativa antes do parsing; testes cobrem arquivo ausente, arquivo grande, esquema inválido e tipo desconhecido. Requisições barradas pela autenticação/autorização **antes** do filtro não são registros de tentativa de upload neste histórico. |
| Arquivo/lote, versão, usuário, tenant, timestamps e status | Esses dados são persistidos quando conhecidos. Em falha antes da leitura ou criação do lote, `loteId`, hash, tipo ou versão podem ser nulos; o contrato OpenAPI explicita isso. Interrupções por queda só recebem status final na próxima consulta ao histórico/relatório. |
| Totais reconciliáveis | Há restrição no banco e testes verificando a soma das cinco categorias, incluindo `cancelados`. O relatório agrega tentativas, não registros únicos entre versões. |
| Isolamento entre tenants | Autorização no controller, consultas filtradas por empresa e FKs compostas; testes HTTP cobrem acesso negado e testes de banco cobrem associações inválidas. |
| Sucesso, rejeição parcial e falha testados | Cobertos por [`ImportacaoEndpointTests`](../../backend/src/test/java/espm/qsoftaigovernance/ingestao/ImportacaoEndpointTests.java), além dos testes de migração, heartbeat e esquema PostgreSQL. |

## Como testar

1. Com JDK 25 e Maven disponíveis, execute `mvn test` dentro de `backend`. O último resultado local desta branch foi **358 testes, 0 falhas, 0 erros e 0 ignorados**.
2. Para verificar o PostgreSQL em uma base **descartável**, execute `./mvnw -Ppostgres-integration verify` dentro de `backend`, com as variáveis de conexão de teste configuradas. O workflow [Database integration](../../.github/workflows/database-integration.yml) já inclui `PostgreSqlSchemaIT` nesse perfil. Esses testes foram compilados, mas **não foram executados localmente** por falta de um PostgreSQL descartável disponível; confirme o resultado do CI antes do merge.
3. Para validação manual, autentique-se como `TENANT_USER` e envie um CSV válido em multipart para `POST /api/v1/importacoes?empresaId=<sua-empresa>`. Guarde `X-Import-Attempt-Id`; consulte `/tentativas` e confira lote, usuário, versão, status e contadores. Se o lote estiver `PRONTO`, confirme-o e verifique a atualização para `CONFIRMADO`.
4. Repita com uma linha inválida e depois com esquema inválido ou sem arquivo. Confira, respectivamente, `COM_ERROS` com aceitos pendentes e rejeitados, ou `FALHOU` sem lote. Em cada resposta, confirme que os contadores somam `total`.
5. Consulte `/relatorio` com um intervalo que inclua as tentativas anteriores. Tente consultar as mesmas URLs usando token de outro tenant e `empresaId` da primeira empresa; o esperado é HTTP 403, sem dados dela.

## Testes automatizados adicionados ou ampliados

- `ImportacaoEndpointTests`: sucesso e confirmação, rejeição parcial, falhas precoces, reenvio idempotente, correção por chave de negócio, cancelamento, reconciliação e isolamento entre empresas.
- [`HistoricoImportacaoMigrationTests`](../../backend/src/test/java/espm/qsoftaigovernance/ingestao/HistoricoImportacaoMigrationTests.java): backfill de lotes legados, contagem incompleta e preflight de usuário legado fora do tenant.
- [`HistoricoImportacaoHeartbeatTests`](../../backend/src/test/java/espm/qsoftaigovernance/ingestao/HistoricoImportacaoHeartbeatTests.java): sincronização do heartbeat e distinção de nome de arquivo não verificado.
- [`PostgreSqlSchemaIT`](../../backend/src/test/java/espm/qsoftaigovernance/database/PostgreSqlSchemaIT.java): V18/V19 sobre dados V17, rejeição de lote anterior ou duplicado de outro tenant sem aplicação parcial e concorrência com recuperação de tentativa.

## Pontos de atenção para análise final

- Confirmar o job PostgreSQL do PR e executar o preflight antes de migrar qualquer base preservada.
- Confirmar que a recuperação de tentativas interrompidas sob demanda atende à interpretação de “status final” do DoD; até uma consulta, o registro pode permanecer `EM_PROCESSAMENTO`.
- A tabela de idempotência anterior à SUI-284 ainda referencia seu lote canônico apenas por `batch_id`. Um vínculo legado incorreto entre tenants não é coberto pela V19; trata-se de uma lacuna adjacente a avaliar separadamente.
- Não foram adicionadas credenciais ou valores sensíveis ao código ou à documentação desta task.
