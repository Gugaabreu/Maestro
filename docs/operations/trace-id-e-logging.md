# Trace ID e logging estruturado

## Contrato de correlação

- O frontend cria um `X-Trace-Id` por operação HTTP.
- O backend aceita valores seguros (`A-Z`, `a-z`, números, ponto, hífen e sublinhado, até 100 caracteres) ou gera um UUID.
- O mesmo identificador é devolvido no header `X-Trace-Id`, registrado no MDC e propagado ao adaptador HTTP do provedor de IA.
- Respostas `ProblemDetail` também expõem `traceId`, permitindo correlacionar o erro apresentado ao cliente.

## Evidência E2E

O teste automatizado `TraceIdLoggingIntegrationTests` executa o fluxo com
`X-Trace-Id: trace-e2e-modulos-001`, passando pelo filtro HTTP e pelo caso de
uso do Gateway. Os eventos capturados e validados possuem esta forma:

```json
{"@timestamp":"2026-09-23T12:00:00.000Z","level":"INFO","logger_name":"espm.qsoftaigovernance.gatewayia.application.internal.GerarRespostaIaService","module":"gatewayia","traceId":"trace-e2e-modulos-001","event":"ai_gateway_started"}
{"level":"INFO","module":"gatewayia","traceId":"trace-e2e-modulos-001","event":"ai_gateway_completed","result":"success"}
{"level":"INFO","module":"http","traceId":"trace-e2e-modulos-001","event":"http_request_completed","method":"POST","path":"/api/v1/gateway-ia/respostas","status":200,"result":"success"}
```

O teste também injeta sentinelas no header de autorização, chave de API,
senha, prompt e resposta e falha caso qualquer uma apareça na mensagem, no
MDC ou nos pares estruturados dos eventos.

Fluxo coberto:

1. `frontend/src/services/api.ts` envia o header.
2. `TraceIdFilter` mantém o valor durante controller, serviço e persistência.
3. O Gateway emite início e conclusão com `module=gatewayia`, e o filtro conclui com `module=http`.
4. Se houver chamada ao provedor de IA, `OpenAiResponsesAdapter` encaminha o mesmo header.
5. Em erro, o header e o `ProblemDetail.traceId` continuam com `trace-e2e-modulos-001`; nenhum stack trace é enviado ao cliente.

Para reproduzir a evidência:

```powershell
mvn -Dtest=TraceIdLoggingIntegrationTests,OpenAiResponsesAdapterTests test
```

Exemplo de busca no coletor: `traceId:"trace-e2e-modulos-001"`.

## Proteção de dados

Os logs seguem uma lista positiva de metadados permitidos e não registram query
string, headers ou corpo. Senhas, hashes, JWTs, refresh tokens, chaves de API,
cookies, prompts e respostas integrais nunca são passados ao logger. Exceções
HTTP inesperadas registram Trace ID, módulo, evento, operação, resultado e tipo
da exceção; detalhes internos e stack traces não são devolvidos ao cliente.
