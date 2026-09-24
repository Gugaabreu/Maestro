## Task do Jira

[SUI-337](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-337)

## O que foi implementado?

Foi implementada a instrumentação de métricas operacionais da plataforma com Spring Boot Actuator, Micrometer e exportação no formato Prometheus.

As principais entregas foram:

- disponibilização dos endpoints de saúde, métricas e Prometheus;
- manutenção do endpoint de saúde como público e restrição de `/actuator/metrics` e `/actuator/prometheus` ao perfil `PLATFORM_ADMIN`;
- métricas HTTP nativas para acompanhar disponibilidade, taxa de erros e latência das requisições;
- contador de chamadas do Gateway de IA, separado por resultado (`success`, `blocked` e `error`);
- agregação dos tokens de entrada, tokens de saída e custo em USD quando essas informações estão disponíveis;
- contador de tentativas de importação por resultado e indicador das importações atualmente em processamento;
- limpeza segura do indicador de importações ativas mesmo quando ocorre falha durante o processamento ou o registro do histórico;
- contador de alertas gerados, classificado por categorias controladas e de baixa cardinalidade;
- uso de enums para os valores de resultado e categoria, reduzindo divergências e cardinalidade indevida nas séries;
- integração com o `MeterRegistry` compartilhado da aplicação, evitando registros privados que não seriam publicados pelo Actuator;
- testes automatizados de autorização, instrumentação do Gateway, tokens, custo, importações, alertas e ausência de dados sensíveis na exportação;
- documentação dos endpoints, nomes das métricas, regras de acesso e exemplo de consulta em execução.

Nenhuma métrica inclui conteúdo de prompt, resposta, senha, JWT, chave de API ou outro segredo.

## Como testar?

1. Com Java 25 e Maven disponíveis, execute a suíte completa do backend:

   ```powershell
   cd backend
   mvn test
   ```

2. Para executar somente os testes diretamente relacionados à instrumentação, use:

   ```powershell
   cd backend
   mvn "-Dtest=MetricasOperacionaisTests,GatewayIaServiceTests,ImportacaoEndpointTests,AutenticacaoEndpointTests" test
   ```

3. Inicie a aplicação com o PostgreSQL e as variáveis de ambiente configuradas:

   ```powershell
   cd backend
   mvn spring-boot:run
   ```

4. Consulte a saúde da aplicação, que permanece pública:

   ```http
   GET http://localhost:8080/actuator/health
   ```

   O resultado esperado é HTTP `200` com o estado `UP`.

5. Autentique-se como `PLATFORM_ADMIN` e envie o JWT no header `Authorization: Bearer <token>` para consultar:

   ```http
   GET http://localhost:8080/actuator/metrics
   GET http://localhost:8080/actuator/prometheus
   ```

6. Confirme as regras de autorização:

   - requisição sem autenticação aos endpoints de métricas retorna HTTP `401`;
   - usuário autenticado sem o perfil `PLATFORM_ADMIN` recebe HTTP `403`;
   - `PLATFORM_ADMIN` recebe HTTP `200`.

7. Execute chamadas no Gateway, importações e fluxos que gerem alertas. Em seguida, consulte `/actuator/prometheus` e verifique séries como:

   ```text
   qsoft_gateway_chamadas_total
   qsoft_gateway_tokens_entrada
   qsoft_gateway_tokens_saida
   qsoft_gateway_custo_usd
   qsoft_importacoes_ativas
   qsoft_importacoes_tentativas_total
   qsoft_alertas_gerados_total
   http_server_requests_seconds
   ```

8. Verifique que a resposta Prometheus apresenta somente valores agregados e tags controladas, sem prompt, resposta, JWT, senha ou chave de API.

9. Consulte a documentação e a evidência operacional em `docs/operations/metricas-operacionais.md`.

Na validação local, a suíte completa do backend foi executada com sucesso: **382 testes, 0 falhas e 0 erros**.

## Checklist

- [x] O código compila/executa
- [x] Os testes foram executados
- [x] Não foram adicionadas credenciais ou dados sensíveis
- [x] A documentação foi atualizada, se necessário
- [x] A task atende aos critérios de aceitação
