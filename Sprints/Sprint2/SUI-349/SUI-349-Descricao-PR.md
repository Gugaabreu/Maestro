## Task do Jira

[SUI-349](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-349)

## O que foi implementado?

Foi homologado o ciclo de importação dos 17 tipos de CSV previstos para o MVP, com evidências automatizadas e versionadas para reconhecimento dos contratos, validação estrutural, staging, preview, persistência de consumo de IA, idempotência, histórico, relatório reconciliado e isolamento entre tenants.

As principais entregas foram:

- cenário HTTP autenticado com amostras contratuais dos 17 tipos de CSV;
- preflight automatizado dos 17 arquivos oficiais, verificando nome, tamanho, quantidade de registros e compatibilidade com o esquema v1;
- rejeição explícita de arquivo acima do limite, esquema inválido e referência organizacional inexistente, sem carga parcial silenciosa;
- confirmação e persistência atômica de `ai_usage_logs.csv`;
- rejeição explícita da confirmação dos tipos que ainda não possuem persistência final;
- reprocessamento idempotente, sem duplicar carga final, linhas de staging, faturamentos ou eventos derivados;
- associação dos lotes, tentativas e relatórios ao tenant autenticado;
- bloqueio de consulta cross-tenant;
- consulta de histórico, relatório, lote e preview por `TENANT_ADMIN` do próprio tenant;
- manutenção das mutações de importação — upload, confirmação e cancelamento — exclusivamente para `TENANT_USER`;
- inclusão dos testes de importação no perfil PostgreSQL do CI;
- página administrativa `/admin/importacoes`, sem controle de upload, exibindo histórico, totais reconciliados, status, falhas e preview dos lotes processados;
- correção do estado visual para não informar reconciliação quando o relatório não estiver disponível;
- documentação das evidências, resultados dos arquivos oficiais e limitações contratuais atuais.

Cada CSV continua representando um lote independente. A persistência final disponível atualmente é a de `ai_usage_logs.csv`; os demais tipos ficam disponíveis no staging e têm confirmação rejeitada de maneira explícita.

## Como testar?

1. Com Java 25 e Maven 3.9 ou superior, execute a suíte completa do backend:

   ```powershell
   cd backend
   mvn test
   ```

2. Execute especificamente a homologação dos CSVs e o preflight dos arquivos oficiais:

   ```powershell
   cd backend
   mvn "-Dtest=CsvOficiaisPreflightTests,ImportacaoEndpointTests" test
   ```

3. Com uma base PostgreSQL descartável configurada pelas variáveis `SCHEMA_TEST_DB_URL`, `DB_USERNAME` e `DB_PASSWORD`, execute:

   ```powershell
   cd backend
   mvn -Ppostgres-integration verify
   ```

4. Execute os testes e o build do frontend:

   ```powershell
   cd frontend
   npm ci
   npm test -- --run
   npm run build
   ```

5. Inicie backend e frontend, autentique-se como administrador de tenant e acesse `/admin/importacoes`.

6. Verifique se a página apresenta somente os lotes do tenant autenticado, com histórico, status, contagens reconciliadas, códigos de falha, detalhe e preview.

7. Verifique os controles de acesso:

   - `TENANT_ADMIN` consegue consultar histórico, relatório, lote e preview do próprio tenant;
   - `TENANT_ADMIN` recebe HTTP 403 ao tentar realizar upload;
   - `TENANT_USER` continua autorizado a executar o fluxo de importação;
   - tentativa de consultar lote de outro tenant é negada;
   - a interface não apresenta controle de upload.

8. Confirme no pipeline do GitHub que o workflow PostgreSQL executou com sucesso. Localmente foram aprovados 370 testes do backend, 45 testes do frontend e o build de produção do frontend; a execução PostgreSQL ficou destinada ao CI porque o daemon do Docker não estava disponível durante a validação local.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação

> Observação: a aprovação definitiva deve considerar também o resultado verde do workflow `postgres-integration` no Pull Request.
