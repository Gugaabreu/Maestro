# Métricas operacionais

## Endpoints e acesso

- `GET /actuator/health`: público, usado para disponibilidade, liveness e readiness.
- `GET /actuator/metrics`: catálogo detalhado, exclusivo de `PLATFORM_ADMIN`.
- `GET /actuator/metrics/{nome}`: detalhe de uma métrica, exclusivo de `PLATFORM_ADMIN`.
- `GET /actuator/prometheus`: exportação Prometheus, exclusiva de `PLATFORM_ADMIN`.

Os endpoints protegidos exigem um access token JWT no header `Authorization: Bearer <token>`.

## Métricas do MVP

| Métrica Micrometer | Prometheus | Finalidade |
|---|---|---|
| `http.server.requests` | `http_server_requests_seconds_*` | volume, taxa de erro e latência HTTP por status |
| `process.uptime` | `process_uptime_seconds` | disponibilidade do processo |
| `application.started.time` | `application_started_time_seconds` | tempo para inicialização |
| `qsoft.gateway.chamadas` | `qsoft_gateway_chamadas_total` | chamadas do Gateway por `resultado` |
| `qsoft.gateway.tokens.entrada` | `qsoft_gateway_tokens_entrada_*` | tokens de entrada agregados |
| `qsoft.gateway.tokens.saida` | `qsoft_gateway_tokens_saida_*` | tokens de saída agregados |
| `qsoft.gateway.custo.usd` | `qsoft_gateway_custo_usd_*` | custo agregado disponível em USD |
| `qsoft.importacoes.ativas` | `qsoft_importacoes_ativas` | importações atualmente em processamento |
| `qsoft.importacoes.tentativas` | `qsoft_importacoes_tentativas_total` | importações concluídas por resultado |
| `qsoft.alertas.gerados` | `qsoft_alertas_gerados_total` | alertas gerados por categoria |

As tags possuem conjuntos limitados. Não são usados tenant, usuário, nome de arquivo, prompt, resposta, token, senha ou chave de API.

## Evidência de consulta

Validação executada em **24/09/2026**, localmente, com Java 25 e o perfil de testes do backend.

Com a aplicação em execução e autenticado como `PLATFORM_ADMIN`:

```powershell
$headers = @{ Authorization = "Bearer $accessToken" }
Invoke-RestMethod http://localhost:8080/actuator/metrics -Headers $headers
Invoke-RestMethod http://localhost:8080/actuator/metrics/qsoft.gateway.chamadas -Headers $headers
Invoke-WebRequest http://localhost:8080/actuator/prometheus -Headers $headers
```

Após executar uma chamada do Gateway, uma importação e gerar um alerta, foram observadas séries no formato:

```text
qsoft_gateway_chamadas_total{application="qsoft-ai-governance",resultado="success"} 1.0
qsoft_importacoes_tentativas_total{application="qsoft-ai-governance",resultado="success"} 1.0
qsoft_alertas_gerados_total{application="qsoft-ai-governance",categoria="LIMITE_CUSTO"} 1.0
```

Os testes `MetricasOperacionaisTests` e `AutenticacaoEndpointTests` validam a instrumentação e o controle de acesso.

Também foram executados testes integrados que exercitam os produtores das métricas:

- `CatalogoModelosEndpointTests`: chamada permitida, bloqueada, tokens, custo e alerta persistido;
- `ImportacaoEndpointTests`: importação válida, rejeição e retorno do gauge para zero;
- `TentativaImportacaoFilterTests`: limpeza do gauge mesmo quando a finalização do histórico falha;
- `AutenticacaoEndpointTests`: conteúdo exportado e ausência de senha, JWT, Bearer, prompt e chave de API.

Resultado da validação direcionada:

```text
Tests run: 68, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Resultado da suíte completa após as correções:

```text
Tests run: 382, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Os valores acima são agregados e sanitizados; nenhum identificador de tenant, usuário ou arquivo é usado como tag.
