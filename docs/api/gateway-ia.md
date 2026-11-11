# Contrato do Gateway de IA

## Objetivo e limite desta entrega

O módulo `gatewayia` oferece uma porta independente de fornecedor e uma implementação
real da [Responses API da OpenAI](https://developers.openai.com/api/reference/resources/responses/methods/create).
A ferramenta `OpenAI API` e o modelo `gpt-4o-mini` constam na base sintética do projeto.
Antes de qualquer chamada externa, o Gateway consulta o catálogo persistido da empresa.
Somente uma combinação provedor/modelo com status `AUTORIZADO` prossegue; modelo
`BLOQUEADO` ou `INATIVO` é negado, e modelo inexistente é informado separadamente.

Esta entrega implementa o adapter de saída e a persistência segura dos metadados de uso.
O endpoint público de geração e o motor de avaliação prévia de risco pertencem a tarefas
posteriores do gateway.

## Catálogo autorizado por empresa

O catálogo usa a rota base `/api/v1/empresas/{empresaId}/catalogo-modelos`:

| Método e rota | Perfis | Resultado |
| --- | --- | --- |
| `GET /` | `PLATFORM_ADMIN`, `MANAGER`, `COLLABORATOR` | Lista do tenant autorizado. |
| `GET /{ferramentaId}/{modeloId}` | `PLATFORM_ADMIN`, `MANAGER`, `COLLABORATOR` | Item do tenant autorizado. |
| `POST /` | `PLATFORM_ADMIN` | Inclui ferramenta/modelo e status. |
| `PUT /{ferramentaId}/{modeloId}` | `PLATFORM_ADMIN` | Altera o status imediatamente. |

`MANAGER` e `COLLABORATOR` consultam exclusivamente o próprio tenant. O catálogo é uma
política da empresa inteira, portanto a consulta do gerente não é limitada ao seu
departamento. `TENANT_ADMIN` e `TENANT_USER` não recebem acesso a essas rotas.

O corpo do `POST` contém `ferramentaId`, `modeloId` e `status`; o `PUT` contém `status`.
Os estados aceitos são `AUTORIZADO`, `BLOQUEADO` e `INATIVO`. A resposta informa
provedor, identificadores, nome/família do modelo, preços de entrada e saída e a unidade
`USD_POR_MIL_TOKENS`. Os indicadores `precoEntradaDisponivel`,
`precoSaidaDisponivel` e `orientacaoCustoDisponivel` tornam explícita a ausência de preço;
valor ausente permanece `null` e nunca é apresentado como zero.

Não há cache: cada geração consulta `authorized_ai_models`, então um `PUT` passa a valer
na chamada seguinte. Modelo conhecido porém não autorizado produz negativa; modelo que
não pertence ao catálogo produz não encontrado. Ambos são interrompidos antes de
`ProvedorIa.gerar` e registrados como metadado `BLOQUEADA`.

A V20 converte as aprovações históricas de `approved_ai_tools` em autorizações iniciais
para os modelos conhecidos da ferramenta. A partir dessa migração,
`authorized_ai_models` é a fonte operacional do Gateway; as tabelas anteriores permanecem
como contrato do conjunto de dados legado. A validação recebe `ferramentaId`, `modeloId`,
provedor e identificador externo do modelo, evitando que modelos homônimos de ferramentas
diferentes compartilhem autorização. Políticas adicionais de tokens, custo estimado e
risco estão documentadas em [Políticas e alertas de uso de IA](politicas-ia.md).

## Contrato interno

O caso de uso `GerarRespostaIaUseCase` depende da porta `ProvedorIa`. O domínio não
recebe objetos, exceções ou SDKs da OpenAI. Toda execução também recebe um
`ContextoUsoIa` com `tenantId`, `usuarioId` e categoria de risco opcional.

Entrada (`SolicitacaoIa`):

| Campo | Tipo/unidade | Regra |
| --- | --- | --- |
| `modelo` | texto | Opcional; ausente usa o modelo configurado. |
| `ferramentaId` | identificador interno | Obrigatório nas chamadas autorizadas pelo catálogo. |
| `modeloId` | identificador interno | Obrigatório nas chamadas autorizadas pelo catálogo. |
| `entrada` | texto | Obrigatória, não vazia e limitada por configuração (50.000 caracteres por padrão). |
| `maximoTokensSaida` | tokens | Inteiro positivo, limitado a 4.096 por padrão. |

Saída (`RespostaIa`):

| Campo | Tipo/unidade | Origem/regra |
| --- | --- | --- |
| `provedor` | texto | Valor interno `openai`. |
| `requisicaoId` | texto | `id`. |
| `modelo` | texto | `model`. |
| `resultado` | enum | `CONCLUIDA`, `RECUSADA` ou `INCOMPLETA`. |
| `texto` | texto opcional | Itens `output_text`; pode ser parcial na resposta incompleta. |
| `motivoTermino` | enum | Motivo interno, sem expor texto de recusa do fornecedor. |
| `usoTokens.entrada` | tokens | `usage.input_tokens`. |
| `usoTokens.saida` | tokens | `usage.output_tokens`. |
| `usoTokens.total` | tokens | `usage.total_tokens`. |
| `custoUsd` | USD | Opcional; somente uma fonte explícita pode informá-lo. |
| `latencia` | duração | Tempo medido pelo adapter. |

`usoTokens` é opcional em qualquer resultado, pois o provedor pode não devolver a seção
`usage`; seus contadores também permanecem individualmente ausentes quando não forem
informados. Os
motivos externos `max_output_tokens` e `content_filter` são convertidos respectivamente
para `LIMITE_TOKENS_SAIDA` e `FILTRO_DE_CONTEUDO`; outros motivos viram `OUTRO`.

O adapter envia `store=false`. O código não registra prompt, resposta, token completo ou
credencial. As tentativas de uma mesma chamada reutilizam uma chave de idempotência,
reduzindo o risco de processamento e cobrança duplicados pelo provedor.

## Metadados persistidos

A tabela `ai_gateway_usage_metadata` é uma trilha específica do Gateway e não substitui
`ai_usage_logs`, que representa o consumo consolidado da base analítica. O esquema
permitido contém somente:

| Campo | Regra |
| --- | --- |
| `usage_metadata_id`, `occurred_at` | Identificação e timestamp do evento. |
| `company_id`, `user_id` | Tenant e usuário responsáveis pela chamada. |
| `provider`, `model` | Provedor e modelo efetivamente selecionados. |
| `input_tokens`, `output_tokens` | Contadores independentes e opcionais retornados pelo provedor. |
| `cost_usd` | Custo opcional; permanece `NULL` enquanto não houver valor calculado por fonte explícita. |
| `latency_ms` | Latência retornada pelo adapter ou medida localmente nas falhas. |
| `status` | `CONCLUIDA`, `RECUSADA`, `INCOMPLETA`, `BLOQUEADA` ou `ERRO`. |
| `error_type`, `error_code` | Classificação técnica segura, sem mensagem externa. |
| `risk_category` | `BAIXO`, `MEDIO`, `ALTO` ou `CRITICO`, quando aplicável. |
| `external_request_id` | Identificador técnico opcional para rastreamento. |

Não existem campos de prompt, resposta ou corpo HTTP. Códigos e identificadores externos
fora do formato técnico permitido são descartados. O custo não é inferido a partir de uma
tabela desatualizada nem preenchido com zero: quando indisponível, permanece ausente.
Chamadas concluídas e falhas normalizadas são registradas automaticamente pelo caso de
uso. `RegistrarBloqueioIaUseCase` registra a decisão de risco por uma operação que sequer
recebe o conteúdo bloqueado.

## Composição do provedor

`OpenAiConfiguration` cria o cliente HTTP dedicado `openAiHttpClient` com o timeout
de conexão de `OpenAiProperties` e o fornece pelo construtor de `OpenAiResponsesAdapter`.
O adapter continua responsável pelo protocolo Responses e mantém o mapeamento de
resposta e erros e a política de resiliência no seu escopo. A política conserva o estado
do circuito entre as chamadas da mesma instância.

Ao fechar o contexto, o Spring chama `shutdown()` no cliente HTTP. As requisições
já aceitas podem concluir enquanto o contexto termina de fechar.

O caso de uso recebe `ProvedorIa` e usa os tipos do domínio. A troca do adapter ocorre
na composição, sem uma nova interface de transporte ou alterações no caso de uso.
`OpenAiResponsesAdapterTests` usa a montagem da configuração com servidor HTTP local.
O teste de encerramento fecha o contexto Spring com uma requisição em andamento
e confirma que ela ainda recebe a resposta.
`TraceIdLoggingIntegrationTests` exercita o mesmo caso de uso com um provedor controlado
e verifica a resposta do substituto e o sigilo dos logs. A evidência da chamada real
à OpenAI pertence à SUI-386.

## Configuração

| Variável | Obrigatória | Padrão |
| --- | --- | --- |
| `OPENAI_API_KEY` | Somente para chamada real | Vazia |
| `OPENAI_BASE_URL` | Não | `https://api.openai.com/v1` |
| `OPENAI_MODEL` | Não | `gpt-4o-mini` |
| `OPENAI_TIMEOUT` | Não | `PT30S` |
| `OPENAI_MAX_INPUT_CHARACTERS` | Não | `50000` |
| `OPENAI_MAX_OUTPUT_TOKENS` | Não | `4096` |
| `OPENAI_MAX_ATTEMPTS` | Não | `3` |
| `OPENAI_INITIAL_BACKOFF` | Não | `PT0.2S` |
| `OPENAI_CIRCUIT_FAILURE_THRESHOLD` | Não | `5` |
| `OPENAI_CIRCUIT_OPEN_DURATION` | Não | `PT30S` |

A chave deve ser fornecida pelo ambiente ou por um gerenciador de segredos e nunca
versionada. Conforme a [documentação de autenticação da OpenAI](https://platform.openai.com/docs/api-reference/authentication),
ela é enviada como Bearer token. HTTP sem TLS é aceito somente para `localhost` e
`127.0.0.1`, permitindo o teste controlado.

Se a chave estiver ausente, a aplicação inicia normalmente, mas uma chamada ao adapter
retorna `CONFIGURACAO`. Isso mantém módulos que ainda não usam o gateway executáveis.

## Política de resiliência

Cada tentativa HTTP possui o timeout configurado em `OPENAI_TIMEOUT`. Uma chamada
ultrapassando esse tempo é interrompida pelo cliente HTTP e convertida em
`TEMPO_ESGOTADO`, sem propagar corpo, credencial ou mensagem externa.

O retry é limitado por `OPENAI_MAX_ATTEMPTS`, incluindo a primeira tentativa. Somente
falhas temporárias classificadas como `LIMITE`, `INDISPONIVEL` ou `TEMPO_ESGOTADO` são
elegíveis. Autenticação, autorização, saldo/cota financeira, requisição inválida,
cancelamento e resposta inválida não são repetidos. Entre as tentativas é aplicado
backoff exponencial com fator 2, iniciado pelo valor de `OPENAI_INITIAL_BACKOFF` — nos
padrões do MVP, as esperas são de 200 ms e 400 ms.

Cada falha elegível de uma tentativa incrementa o circuit breaker. Ao atingir
`OPENAI_CIRCUIT_FAILURE_THRESHOLD` falhas consecutivas, o circuito abre e novas chamadas
são rejeitadas localmente como `CIRCUITO_ABERTO`. Depois de
`OPENAI_CIRCUIT_OPEN_DURATION`, uma única chamada de recuperação é permitida. O sucesso
fecha o circuito; uma nova falha reabre a proteção pelo mesmo período.

## Erros normalizados

| Tipo interno | Situação principal | Temporário |
| --- | --- | --- |
| `CONFIGURACAO` | Chave ausente | Não |
| `AUTENTICACAO` | HTTP 401 | Não |
| `ACESSO_NEGADO` | HTTP 403 | Não |
| `REQUISICAO_INVALIDA` | Limite local ou HTTP 4xx não temporário | Não |
| `LIMITE` | HTTP 429 de taxa/velocidade | Sim |
| `LIMITE` | HTTP 429 de crédito, orçamento ou cota mensal | Não |
| `TEMPO_ESGOTADO` | Timeout/HTTP 408 | Sim |
| `CIRCUITO_ABERTO` | Proteção local após falhas consecutivas | Sim |
| `INDISPONIVEL` | Falha de rede ou serviço | Conforme a causa |
| `PROCESSAMENTO_FALHOU` | Resposta com status `failed` | Conforme o código |
| `PROCESSAMENTO_CANCELADO` | Resposta com status `cancelled` | Não |
| `RESPOSTA_INVALIDA` | JSON ou contrato inesperado | Não |

Mensagens externas não são propagadas. Apenas um código externo com caracteres seguros
pode ser preservado para diagnóstico. Em erros HTTP, o header `x-request-id` também é
preservado como `requisicaoExternaId`, sem armazenar prompt, resposta ou credencial.

## Teste de integração controlado

`OpenAiResponsesAdapterTests` inicia um servidor HTTP local efêmero e exercita o fluxo
caso de uso → porta → adapter. A suíte valida sucesso textual, recusa, resposta incompleta,
falha de processamento, limites locais, timeout, retry elegível, ausência de retry em
falha definitiva e abertura/recuperação do circuito com um provedor local instável.
`MetadadoUsoIaPersistenceTests` inspeciona a tabela após chamada concluída, bloqueada e
com erro, além de verificar que conteúdo integral não aparece nos registros nem nos logs
capturados. Os testes não consomem créditos nem dependem da disponibilidade do provedor.

Para executar:

```powershell
cd backend
./mvnw.cmd -Dtest=OpenAiResponsesAdapterTests test
```
