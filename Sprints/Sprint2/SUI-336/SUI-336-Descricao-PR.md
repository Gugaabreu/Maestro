## Task do Jira

[SUI-336](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-336)

## O que foi implementado?

Foi implementado o rastreamento ponta a ponta das requisições por meio do header `X-Trace-Id` e a emissão de logs estruturados em JSON, com proteção contra o registro de dados sensíveis.

As principais entregas foram:

- criação ou reaproveitamento seguro do Trace ID recebido pelo backend;
- inclusão do Trace ID no MDC e no header das respostas HTTP;
- geração do Trace ID pelo frontend e preservação do mesmo identificador durante o retry após renovação da autenticação;
- propagação do Trace ID do Gateway de IA para a chamada HTTP ao provedor externo;
- logs estruturados contendo timestamp, nível, logger, módulo, evento, resultado, duração e identificador de correlação;
- eventos de início e conclusão no Gateway e no adaptador do provedor, inclusive em falhas anteriores à chamada externa;
- inclusão do Trace ID nas respostas `ProblemDetail` e preservação da correlação em respostas HTTP 401, 403 e 500;
- tratamento de erros sem exposição de stack trace ou mensagem interna ao cliente;
- remoção de modelo, prompt, resposta, senha, JWT e chave de API dos campos registrados nos logs;
- validação defensiva dos identificadores de modelo utilizados pelo Gateway;
- testes automatizados com sentinelas para detectar vazamento de informações sensíveis;
- teste da saída JSON efetivamente serializada, verificando timestamp, nível, módulo, evento e Trace ID;
- documentação da evidência de uma requisição rastreada entre os módulos HTTP, Gateway e adaptador externo.

## Como testar?

1. Com Java 25 e Maven 3.9 ou superior, execute a suíte completa do backend:

   ```powershell
   cd backend
   mvn test
   ```

2. Execute especificamente os testes de correlação, logging estruturado, segurança e propagação ao provedor:

   ```powershell
   cd backend
   mvn "-Dtest=TraceIdLoggingIntegrationTests,OpenAiResponsesAdapterTests,TraceIdProblemDetailAdviceTests,TraceIdAcessoNegadoTests,StructuredLoggingOutputTests,AutenticacaoEndpointTests" test
   ```

3. Execute os testes do frontend:

   ```powershell
   cd frontend
   npm test -- --run
   ```

4. Inicie a aplicação e envie uma requisição com um identificador controlado:

   ```http
   X-Trace-Id: trace-validacao-sui-336
   ```

5. Verifique que:

   - a resposta contém `X-Trace-Id: trace-validacao-sui-336`;
   - os eventos dos módulos envolvidos podem ser encontrados pelo mesmo Trace ID;
   - cada linha de log é um objeto JSON com `@timestamp`, `level`, `logger_name`, `module` e `traceId`;
   - respostas de erro preservam a correlação e não retornam stack trace;
   - os logs não contêm Authorization, JWT completo, senha, chave de API, prompt ou resposta integral.

6. Consulte a evidência e o contrato operacional em `docs/operations/trace-id-e-logging.md`.

Durante a validação local, a suíte completa do backend aprovou 379 testes. Um teste antigo de timeout do adaptador apresentou comportamento intermitente em uma execução posterior, mas passou quando repetido isoladamente; recomenda-se acompanhar sua estabilidade no CI.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação

