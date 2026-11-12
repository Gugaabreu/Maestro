# SUI-386 — Chamada real ao gateway com rastreabilidade

[Card SUI-386](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-386) · [Composição SUI-383](../SUI-383/README.md) · [Contrato do gateway](../../../docs/api/gateway-ia.md)

## Tentativa real de 11/11/2026

Baseline `54758ab4929bd80609cee8910a3a9e81f8792609`. Windows, Java 25, Maven 3.9.12 e PostgreSQL 16 temporário em loopback, com o perfil `dev`, Flyway e uma empresa e um usuário sintéticos. O [registro de evidência](tentativa-openai.json) identifica também o blob Git do executor de teste.

O caso de uso fez **uma tentativa real** à OpenAI às **16:17:52, horário de Brasília**. O provedor rejeitou a autenticação com `invalid_api_key`. O Maestro gravou a falha normalizada e incrementou a métrica operacional.

| Evidência | Resultado observado |
| --- | --- |
| Empresa e usuário | `SUI386-C01` e `SUI386-E01`, fixture sintética |
| Modelo solicitado | `gpt-4o-mini` |
| Limites aplicados | 30 s de timeout, uma tentativa, até 16 tokens de saída |
| Resultado persistido | `ERRO`, tipo `AUTENTICACAO`, código `invalid_api_key` |
| Identificador da interação | `e652b384-5d22-4675-8ceb-4b37b90a156d`, mesmo `traceId` nos eventos do gateway e do adapter |
| Registro no PostgreSQL | `aecc45d7-163b-48ff-a86c-f6d9dbae1527` em `ai_gateway_usage_metadata` |
| Identificador retornado pelo provedor | `req_ad941f6b0c554427bc78707a7aaa7d26`, persistido em `external_request_id` |
| Tokens de entrada, saída e custo | Ausentes. O banco preservou `NULL` para os três campos |
| Latência registrada | 1.234,174 ms no metadado, medida pelo caso de uso no caminho de falha |
| Efeito operacional | `qsoft.gateway.chamadas{resultado=error}` aumentou em 1 |
| Histórico consolidado da empresa sintética | 0 registros em `ai_usage_logs` após a tentativa |

A evidência contém identificadores técnicos, estados e metadados selecionados. O conteúdo enviado, o corpo retornado e a credencial ficam fora do relatório. O executor retornou falha de teste porque a OpenAI recusou a geração.

## Nova tentativa real de 12/11/2026

Às **13:54:07, horário de Brasília**, a chamada com a chave atualizada recebeu `credit_balance_exhausted` da OpenAI. O gateway persistiu `ERRO / LIMITE` para a empresa e o usuário sintéticos e incrementou o contador operacional de erros em 1. Os tokens e o custo ficaram ausentes. O histórico consolidado da empresa permaneceu com zero registros.

- Trace do gateway e do adapter `3e1760a6-8937-4f71-89fe-b20fd1da96e5`.
- Registro de metadados no PostgreSQL `fba0099d-b566-40ad-9f4f-37e7535127e8`.
- Identificador técnico do provedor `req_9ae6be83bb964098bd7679e7dbcba79b`. [Evidência da nova tentativa](tentativa-openai-saldo.json)

Cada execução fez uma única tentativa e conferiu o registro persistido. O adapter classifica o código de saldo esgotado como limite sem retry. **O aceite de geração bem-sucedida segue pendente por falta de saldo no projeto da OpenAI API.**

## Fluxo conferido

1. O executor chama o caso de uso interno `GerarRespostaIaUseCase` com um `ContextoUsoIa` sintético e um `traceId` local. O catálogo confere empresa, ferramenta, modelo e status `AUTORIZADO` em `authorized_ai_models`. A avaliação de políticas usa as regras do mesmo tenant.
2. O adapter envia `POST https://api.openai.com/v1/responses` com Bearer fornecido por `OPENAI_API_KEY`, `store=false` e o limite de saída. O projeto usa 50.000 caracteres e 4.096 tokens de saída como tetos padrão. O teste solicita 16 e reduz as tentativas a uma pela configuração existente.
3. O adapter converte o retorno em `RespostaIa` ou `FalhaProvedorIaException`. Na falha registrada, `external_request_id` vem do cabeçalho `x-request-id`. No caminho de sucesso, vem do `id` da resposta. O `traceId` fica nos logs. O executor correlaciona a mesma chamada com a linha selecionada pela empresa e usuário sintéticos.
4. O caso de uso grava a linha por meio de `MetadadoUsoIaRepositoryJpa` e atualiza `MetricasOperacionais`. A V6 associa a linha a `(company_id, user_id)` de `auth_users`. A V7 permite que cada contador de tokens fique ausente de forma independente.

## Origem dos indicadores

| Visão | Fonte, fórmula e período | Relação com a tentativa |
| --- | --- | --- |
| Chamadas operacionais | `qsoft.gateway.chamadas` soma uma operação lógica por resultado `success`, `blocked` ou `error`. O contador acumula no processo. O monitoramento escolhe a janela de observação no Prometheus. | A mesma tentativa incrementou `error` em 1. |
| Tokens e custo operacionais | `qsoft.gateway.tokens.entrada` e `qsoft.gateway.tokens.saida` registram os contadores individuais quando informados. `qsoft.gateway.custo.usd` registra uma amostra quando o custo em USD é fornecido. | Tokens e custo permaneceram ausentes. |
| Uso no dashboard de negócio | MET-01 soma `request_count`. MET-03 divide a soma dos tokens de entrada e saída pelo total de chamadas, com cobertura completa de tokens e denominador positivo. MET-04 multiplica por 100 a razão de chamadas bem-sucedidas sobre o total, com cobertura completa de status e denominador positivo. A versão `1.0-rc7` usa `ai_usage_logs` no intervalo selecionado. A API de métricas usa o último mês completo quando início e fim estão ausentes. | A tabela operacional do gateway e a base consolidada são fontes distintas. A tentativa observada gerou zero linhas consolidadas. |
| Custo e orçamento no dashboard | MET-05 soma o custo em USD de `ai_billing`. MET-06 divide esse custo pelo total de chamadas quando o denominador é positivo. MET-07 divide custo pelo orçamento de `ai_budgets` e multiplica por 100, quando o orçamento está disponível e é positivo. As três métricas usam as condições de cobertura e recortes vigentes. | A tentativa não gerou fatura ou custo disponível. |
| Recorrência e perfis | Recorrência lê `ai_usage_logs` e aplica a política da MET-09. Perfis ML dependem dos snapshots publicados pelo pipeline. | A atualização das visões exige ingestão de um registro válido pelo fluxo consolidado e, para perfis, uma nova publicação do lote. O diagnóstico sintético de processos usa sua própria base. |

O executor verificou o contador no registro Micrometer do processo. As rotas existentes de métricas e Prometheus do Actuator exigem `PLATFORM_ADMIN`. [Código de métricas operacionais](../../../backend/src/main/java/espm/qsoftaigovernance/governanca/application/MetricasOperacionais.java) · [API de métricas do dashboard](../../../backend/src/main/resources/static/openapi/metricas-v1.yaml)

## Revisão do executor

As duas evidências reais preservam o hash do executor no commit `5a8c74e25b675a9c6cbf5387a737c43052ccc353`. A revisão posterior confere a URL de conexão e eventuais URLs do Hikari e do Flyway antes de iniciar o contexto. Na saída de sucesso, o executor confere a persistência e os contadores antes de emitir o registro e só aprova o teste com status `CONCLUIDA`. Na revisão, `mvn clean verify` passou com 957 testes, incluindo três cenários do inicializador de isolamento. Os gates JaCoCo passaram com 93,22% de linhas, 90,50% de branches e complexidade máxima 10. Uma execução explícita do executor, sem credencial e com `-Dspring.datasource.url=jdbc:postgresql://127.0.0.1:1/outra_base`, foi rejeitada antes de iniciar o pool ou o provedor.

## Verificação e reprodução

A suíte controlada do gateway passou com 97 testes no SHA base. Ela usou servidor HTTP local ou dublês para respostas, timeout, quota, retry, persistência e rastreabilidade. A regressão acrescentada à mesma suíte verifica `CONFIGURACAO` e zero envios ao servidor local na ausência de credencial. Esses cenários são distintos da tentativa real rejeitada.

| Verificação | Resultado |
| --- | --- |
| `mvn -B -ntp clean verify` | 948 testes aprovados. Gates JaCoCo atendidos. |
| Execução complementar | Seis testes aprovados em `TokensForaPoliticaRepositoryJdbcTests`, `UsoCustoModelosControllerTests` e `UsoHorarioColaboradorControllerTests`, classes ausentes do log da execução completa. |
| ArchUnit e Spring Modulith | 10/10 e 4/4, incluídos no Maven completo. |
| JaCoCo da suíte completa | 6.788/7.282 linhas (93,22%), 2.745/3.033 branches (90,50%) e complexidade máxima 10 por método ou construtor. |

A primeira execução completa foi interrompida por falta de memória nativa. A redução do cache de contextos expôs uma falha de constraint em um teste de ranking na tentativa seguinte. A execução aprovada manteve o cache padrão e usou `JAVA_TOOL_OPTIONS=-Xmx1152m -XX:ActiveProcessorCount=4` e `MAVEN_OPTS=-Xmx384m` apenas no processo local. O executor de chamada real permaneceu desativado nas verificações locais.

Para repetir a chamada real, prepare um PostgreSQL descartável vazio em loopback com banco `maestro_sui386`, configure as variáveis de conexão já usadas pelo perfil `dev` e forneça `OPENAI_API_KEY` no ambiente ou no arquivo local de configuração do backend. Execute a partir da pasta do backend:

```powershell
$env:SUI386_DEMONSTRAR_OPENAI = 'true'
try {
    mvn -B -ntp '-Dtest=Sui386OpenAiDemonstracaoIT' test
} finally {
    Remove-Item Env:SUI386_DEMONSTRAR_OPENAI
}
```

O executor é selecionado por nome e pela variável de demonstração. Emite um registro `SUI386_EVIDENCIA` com os campos permitidos. A execução padrão do Maven permanece local. [Executor](../../../backend/src/test/java/espm/qsoftaigovernance/gatewayia/Sui386OpenAiDemonstracaoIT.java)
