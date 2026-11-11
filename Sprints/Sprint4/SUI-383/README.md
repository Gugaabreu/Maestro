# SUI-383 — Composição e extensibilidade do gateway de IA

[Card SUI-383](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-383) · [Curadoria SUI-382](../SUI-382/README.md) · [Composição do gateway](../../../docs/api/gateway-ia.md#composição-do-provedor)

## Decisão

`OpenAiConfiguration` monta o `HttpClient` dedicado e o fornece ao construtor existente de `OpenAiResponsesAdapter`. A configuração mantém o timeout de conexão de `OpenAiProperties` e cria o mesmo `JsonMapper` dedicado. Os mapeadores continuam junto do protocolo Responses, e a política de resiliência guarda o estado do circuito na instância do adapter.

O bean declara `shutdown()` como método de destruição. Na configuração revisada, o Spring inferia `close()`, que podia segurar o fechamento do contexto enquanto aguardava uma chamada. A destruição agora inicia o encerramento do transporte e permite que as requisições já aceitas terminem.

O caso de uso depende da porta `ProvedorIa` (DIP). Outra implementação pode ser ligada pela composição sem alterar o caso de uso (OCP). A porta existente é suficiente para esse ponto de extensão.

## Evidência dos testes

Base Git `6efd0bd670a5b447d7d3761fc9cebaf59d6b6828`. Commit revisado `b1ecc5132cdb488b4ac2ee38df45be5234836a51`. Os cinco arquivos da implementação final são identificados por blob Git no pacote de evidências. Execução local em 11/11/2026, no Windows 11, com Java 25.0.4 e Maven 3.9.12. Os comandos abaixo partem do diretório `backend`.

```powershell
# Antes
mvn -B -ntp "-Dtest=*OpenAi*,TraceIdLoggingIntegrationTests,MetadadoUsoIaPersistenceTests,CatalogoModelosEndpointTests" test

# Refatoração inicial
mvn -B -ntp clean "-Dtest=*OpenAi*,TraceIdLoggingIntegrationTests,MetadadoUsoIaPersistenceTests,CatalogoModelosEndpointTests" test

# Revisão do encerramento, executada antes e depois da correção
mvn -B -ntp "-Dtest=OpenAiResponsesAdapterTests#deveFecharContextoSemEsperarRespostaEmAndamento" test

# Verificação completa após a correção
mvn -B -ntp clean verify
```

| Verificação | Antes | Depois |
| --- | --- | --- |
| Recorte de testes do gateway | 86 aprovados | 87 aprovados na suíte completa |
| Regressão de encerramento acrescentada na revisão | `TimeoutException` no commit revisado com o teste acrescentado | 1 aprovado |
| Maven completo | 946 aprovados na SUI-382 | 947 aprovados, zero falhas, erros ou ignorados |
| Linhas JaCoCo | 6.587/7.115 (92,58%) | 6.587/7.115 (92,58%) |
| Branches JaCoCo | 2.685/2.981 (90,07%) | 2.685/2.981 (90,07%) |
| Maior complexidade por método ou construtor | 10 | 10, nenhum acima de 10 |

A comparação reaproveita a medição completa da SUI-382. O backend, a configuração Maven e os arquivos de CI têm o mesmo conteúdo no SHA `8ce72fa2` e na base desta task. A suíte direcionada foi executada sobre a base da SUI-383 antes de aplicar a mudança.

`OpenAiResponsesAdapterTests` monta o cliente pela configuração e verifica o timeout de conexão e o comportamento contra um servidor HTTP local. Os casos existentes exercitam erros, retries, idempotência, circuito e limites. `TraceIdLoggingIntegrationTests` usa um substituto da porta e confere o provedor, o identificador da requisição, o resultado e o texto pelo contrato de domínio. O mesmo teste verifica que os valores sensíveis ficam fora dos logs. A chamada real com o provedor pertence à [SUI-386](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-386).

O teste de encerramento usa o contexto Spring e mantém uma resposta pendente no servidor local. Com o teste acrescentado ao commit revisado, o fechamento excedeu o limite de três segundos. Após a correção, o fechamento retornou antes de liberar a resposta e a chamada completou normalmente. O teste também verificou a terminação do cliente após a conclusão da chamada.

A primeira cópia de validação omitiu `.github/workflows/java-25-build.yml`. Um teste de qualidade reportou o arquivo ausente. O workflow foi extraído do mesmo SHA base, e a execução completa foi repetida com sucesso.

## Conferência do pacote

O [pacote de evidências](evidencias.zip) contém `jacoco.xml`, os trechos de log em `resultados.txt` e os IDs dos arquivos testados em `blobs-git.txt`. O XML distribuído preserva os contadores e remove o identificador de sessão. SHA-256 do XML extraído `841B3555FB32AD4EC1DD82CC5305013EF92E783D704794CB5A5F23FFACF6D4BA`.

Os limites absolutos do Maven passaram. O delta do Jenkins e a revisão humana devem ser registrados no PR da candidata.
