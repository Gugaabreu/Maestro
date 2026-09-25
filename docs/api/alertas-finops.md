# APIs de alertas FinOps

O projeto mantém dois contratos complementares: alertas financeiros do tenant para
administradores e alertas de governança do uso de IA para administradores globais e gestores.

## Administração financeira do tenant — RF-049

## Objetivo e recorte da versão 1

Esta API permite que o administrador de uma empresa consulte alertas FinOps ativos,
acesse o histórico de alertas resolvidos, visualize suas evidências e marque um alerta
como resolvido.

A versão 1 cobre três categorias:

| Categoria | Significado |
| --- | --- |
| `ORCAMENTO` | O consumo se aproximou ou ultrapassou o orçamento definido. |
| `LICENCA` | Uma licença está próxima do vencimento ou já expirou. |
| `FATURA_AUSENTE` | A fatura esperada para o período não foi identificada. |

O motor avalia diariamente os dados já persistidos pela plataforma. Ele não recebe
arquivos nem depende de um fluxo de upload: orçamento, cobrança e licenças são lidos
diretamente do banco de dados. Este documento também fixa o contrato HTTP consumido
pelo frontend e as regras de isolamento aplicadas pela implementação.

## Regras de geração

| Categoria | Aviso | Crítico |
| --- | --- | --- |
| `ORCAMENTO` | Consumo a partir de 70% e abaixo de 90%. | Consumo a partir de 90%. |
| `LICENCA` | Vencimento entre 6 e 30 dias, inclusive. | Vencimento em até 5 dias ou licença já vencida ainda ativa. |
| `FATURA_AUSENTE` | Fornecedor esperado sem fatura no mês, após o quinto dia útil. | Não se aplica na versão 1. |

Para fatura ausente, são dias úteis de segunda a sexta-feira, sem calendário de
feriados. Um fornecedor é esperado quando teve cobrança na competência anterior ou
possui licença ativa. A verificação começa no dia seguinte ao quinto dia útil.

A avaliação é idempotente: executar o processo mais de uma vez não duplica o mesmo
alerta. Mudanças de severidade são registradas no histórico. Um alerta resolvido não é
reaberto automaticamente enquanto a mesma condição persistir; uma nova competência
gera uma nova referência de alerta.

Por padrão, a avaliação ocorre diariamente às `00:10 UTC`. O agendamento pode ser
configurado com `FINOPS_ALERTS_CRON` e `FINOPS_ALERTS_TIME_ZONE`, ou desabilitado com
`FINOPS_ALERTS_SCHEDULING_ENABLED=false`.

## Segurança e isolamento por empresa

Todas as operações exigem um access token JWT válido com papel `TENANT_ADMIN` e claim
`company_id` não vazio.

- A empresa é obtida exclusivamente do claim `company_id`.
- O cliente não envia `tenantId` nem `empresaId` em URL, query string ou corpo.
- Toda consulta e atualização inclui a empresa autenticada no critério de persistência.
- Um identificador pertencente a outra empresa é tratado como inexistente e retorna `404`,
  evitando revelar a existência do alerta.
- `PLATFORM_ADMIN`, `MANAGER`, `COLLABORATOR` e `TENANT_USER` não acessam esta versão.
- As respostas usam `Cache-Control: no-store`.

O frontend pode esconder a navegação de perfis sem acesso, mas isso não substitui a
autorização obrigatória no backend.

## Endpoints

| Método e rota | Finalidade |
| --- | --- |
| `GET /api/v1/finops/alertas` | Consultar alertas do tenant autenticado com filtros e paginação. |
| `GET /api/v1/finops/alertas/{alertaId}` | Consultar o detalhe de um alerta do tenant autenticado. |
| `PATCH /api/v1/finops/alertas/{alertaId}/resolucao` | Marcar um alerta como resolvido. |

Não há endpoint público para informar ou trocar a empresa usada pela consulta.

## Representação do alerta

```json
{
  "id": "76ce9f80-319a-4d55-8a42-5cb78a4adfd8",
  "periodo": "2026-09",
  "categoria": "ORCAMENTO",
  "severidade": "AVISO",
  "status": "ATIVO",
  "titulo": "Orçamento mensal próximo do limite",
  "causa": "O consumo acumulado atingiu 95% do orçamento mensal.",
  "evidencias": [
    {
      "chave": "valorConsumido",
      "rotulo": "Valor consumido",
      "valor": "9500.00",
      "unidade": "BRL"
    },
    {
      "chave": "limiteOrcamento",
      "rotulo": "Limite do orçamento",
      "valor": "10000.00",
      "unidade": "BRL"
    },
    {
      "chave": "percentualConsumido",
      "rotulo": "Percentual consumido",
      "valor": "95.00",
      "unidade": "%"
    }
  ],
  "acaoRecomendada": "Revisar o consumo previsto até o fechamento do período.",
  "referenciaOrigem": "budget:2026-09",
  "criadoEm": "2026-09-15T15:00:00Z",
  "atualizadoEm": "2026-09-15T15:00:00Z",
  "resolvidoEm": null
}
```

### Regras dos campos

| Campo | Tipo | Regra |
| --- | --- | --- |
| `id` | UUID | Identificador estável e opaco. |
| `periodo` | string | Competência no formato `AAAA-MM`. |
| `categoria` | enum | `ORCAMENTO`, `LICENCA` ou `FATURA_AUSENTE`. |
| `severidade` | enum | `AVISO` ou `CRITICO`. |
| `status` | enum | `ATIVO` ou `RESOLVIDO`. |
| `titulo` | string | Resumo curto, até 150 caracteres. |
| `causa` | string | Explicação da condição detectada, até 500 caracteres. |
| `evidencias` | array | Uma ou mais evidências, em ordem de apresentação. |
| `acaoRecomendada` | string ou `null` | Orientação opcional, até 1000 caracteres. Ausência não é convertida em texto fictício. |
| `referenciaOrigem` | string | Referência técnica segura, até 150 caracteres; não contém segredo nem dado pessoal. |
| `criadoEm` | instant | Primeira ocorrência do alerta, em ISO-8601 UTC. |
| `atualizadoEm` | instant | Última avaliação que modificou o alerta, em ISO-8601 UTC. |
| `resolvidoEm` | instant ou `null` | Obrigatório quando `status` for `RESOLVIDO`; `null` quando estiver `ATIVO`. |

Cada evidência contém `chave`, `rotulo`, `valor` e `unidade`. `unidade` pode ser `null`.
Valores são strings para preservar casas decimais, códigos e datas sem perda de precisão
no navegador. O frontend apresenta `rotulo`, `valor` e `unidade`; `chave` é estável e
pode ser usada em testes e acessibilidade.

O contrato nunca expõe a chave de deduplicação, o identificador interno do tenant,
entidades JPA ou detalhes de infraestrutura.

## GET — listagem e histórico

Exemplo:

```http
GET /api/v1/finops/alertas?status=ATIVO&categorias=ORCAMENTO,LICENCA&periodoInicio=2026-08&periodoFim=2026-09&pagina=0&tamanho=20
Authorization: Bearer <access-token>
Accept: application/json
```

| Parâmetro | Obrigatório | Regra |
| --- | --- | --- |
| `status` | Não | `ATIVO` ou `RESOLVIDO`. Omissão inclui ambos. |
| `categorias` | Não | Lista separada por vírgula, sem repetição, com até três categorias. |
| `severidades` | Não | Lista separada por vírgula, sem repetição, com até duas severidades. |
| `periodoInicio` | Não | Competência inicial inclusiva, no formato `AAAA-MM`. |
| `periodoFim` | Não | Competência final inclusiva, no formato `AAAA-MM`. |
| `pagina` | Não | Inteiro entre `0` e `1000000`; padrão `0`. |
| `tamanho` | Não | Inteiro entre `1` e `100`; padrão `20`. |

`periodoInicio` e `periodoFim` devem ser enviados juntos. O início não pode ser posterior
ao fim. O intervalo máximo é de 24 competências, inclusive. Categorias e severidades
desconhecidas ou listas vazias retornam `400`.

Os alertas são ordenados por `atualizadoEm` decrescente e, no empate, por `id` crescente.
A ordenação é fixa para manter paginação determinística.

Resposta:

```json
{
  "itens": [],
  "pagina": 0,
  "tamanho": 20,
  "totalElementos": 0,
  "totalPaginas": 0,
  "totaisPorStatus": {
    "ativos": 0,
    "resolvidos": 0
  }
}
```

`totalElementos` e `totalPaginas` consideram todos os filtros, inclusive `status`.
`totaisPorStatus` considera categoria, severidade e período, mas ignora somente o filtro
`status`. Assim, a interface consegue mostrar os totais das abas “Ativos” e “Resolvidos”
sem carregar todos os registros nem inferir totais a partir de uma página.

Página além da última e consulta sem resultados retornam `200` com `itens: []`.

## GET — detalhe

```http
GET /api/v1/finops/alertas/76ce9f80-319a-4d55-8a42-5cb78a4adfd8
Authorization: Bearer <access-token>
Accept: application/json
```

Retorna `200` com a representação completa do alerta. Identificador inválido retorna
`400 ALERTA_ID_INVALIDO`. Alerta ausente ou pertencente a outra empresa retorna o mesmo
`404 ALERTA_NAO_ENCONTRADO`.

## PATCH — resolução

```http
PATCH /api/v1/finops/alertas/76ce9f80-319a-4d55-8a42-5cb78a4adfd8/resolucao
Authorization: Bearer <access-token>
Accept: application/json
```

A requisição não possui corpo. O backend registra o instante da resolução usando seu
próprio relógio. A operação é idempotente:

- alerta ativo: muda para `RESOLVIDO`, define `resolvidoEm` e retorna `200`;
- alerta já resolvido: mantém o mesmo `resolvidoEm` e retorna `200`;
- alerta ausente ou de outro tenant: retorna `404` sem alterar dados.

O corpo de sucesso é a representação completa e atualizada do alerta.

Caso uma avaliação futura detecte novamente a mesma condição, o alerta permanece
resolvido. O motor não o reabre automaticamente. Uma condição de outra competência
possui nova referência e pode gerar um novo alerta. O endpoint de resolução não executa
a avaliação.

## Exemplos das três categorias

### Licença

```json
{
  "id": "ae317265-200c-45ae-9871-d12d086ff8db",
  "periodo": "2026-09",
  "categoria": "LICENCA",
  "severidade": "CRITICO",
  "status": "ATIVO",
  "titulo": "Licença expirada",
  "causa": "A licença venceu e permanece associada a um recurso ativo.",
  "evidencias": [
    {"chave": "dataExpiracao", "rotulo": "Data de expiração", "valor": "2026-09-14", "unidade": null},
    {"chave": "diasDesdeExpiracao", "rotulo": "Dias desde a expiração", "valor": "1", "unidade": "dias"}
  ],
  "acaoRecomendada": "Renovar ou desativar a licença após validar a necessidade de uso.",
  "referenciaOrigem": "license:LIC-001:2026-09",
  "criadoEm": "2026-09-15T15:00:00Z",
  "atualizadoEm": "2026-09-15T15:00:00Z",
  "resolvidoEm": null
}
```

### Fatura ausente

```json
{
  "id": "e0fd4e7f-d45a-4858-98a9-d71133226cbf",
  "periodo": "2026-09",
  "categoria": "FATURA_AUSENTE",
  "severidade": "AVISO",
  "status": "ATIVO",
  "titulo": "Fatura mensal não identificada",
  "causa": "Nenhuma fatura que cubra a data esperada foi encontrada.",
  "evidencias": [
    {"chave": "dataEsperada", "rotulo": "Data esperada", "valor": "2026-09-05", "unidade": null},
    {"chave": "ultimaFatura", "rotulo": "Última fatura identificada", "valor": "Não identificada", "unidade": null}
  ],
  "acaoRecomendada": "Confirmar o recebimento da fatura com o fornecedor.",
  "referenciaOrigem": "invoice:2026-09",
  "criadoEm": "2026-09-15T15:00:00Z",
  "atualizadoEm": "2026-09-15T15:00:00Z",
  "resolvidoEm": null
}
```

A ausência de fatura não implica custo zero. O frontend não deve exibir zero quando a
API informar que a fatura não foi identificada.

## Erros

Erros usam `application/problem+json` com os campos `type`, `title`, `status`, `detail`,
`instance` e `codigo`.

| HTTP | Código | Situação |
| --- | --- | --- |
| `400` | `CONSULTA_ALERTAS_INVALIDA` | Filtros, período ou paginação inválidos. |
| `400` | `ALERTA_ID_INVALIDO` | Identificador não é um UUID válido. |
| `401` | `NAO_AUTENTICADO` | Token ausente, expirado ou inválido. |
| `403` | `ACESSO_NEGADO` | Papel sem acesso ou token sem escopo empresarial válido. |
| `404` | `ALERTA_NAO_ENCONTRADO` | Alerta ausente ou pertencente a outro tenant. |
| `405` | `METODO_NAO_PERMITIDO` | Método HTTP não suportado. |
| `406` | `RESPOSTA_NAO_ACEITAVEL` | Cliente não aceita JSON. |
| `415` | `TIPO_MIDIA_NAO_SUPORTADO` | Corpo enviado onde não é aceito ou mídia incompatível. |
| `500` | `ERRO_INTERNO` | Falha inesperada, sem detalhes internos na resposta. |
| `503` | `SERVICO_INDISPONIVEL` | Dependência temporariamente indisponível. |

Exemplo:

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Alerta não encontrado no escopo autorizado.",
  "instance": "/api/v1/finops/alertas/76ce9f80-319a-4d55-8a42-5cb78a4adfd8",
  "codigo": "ALERTA_NAO_ENCONTRADO"
}
```

Respostas de erro não incluem SQL, stack trace, tenant interno, valores de token ou
indicação de que o recurso existe em outra empresa.

## Decisões adiadas

Ficam fora da versão 1 e exigem contrato próprio:

- acesso de gestores, que depende de alertas associados a departamento;
- acesso de colaboradores, que depende de alertas associados ao próprio usuário;
- seleção de tenant por administrador global;
- criação ou avaliação manual de alertas pelo frontend;
- reabertura manual;
- comentários, responsável pela resolução e trilha detalhada de mudanças;
- atualização em tempo real por WebSocket ou Server-Sent Events.

O contrato executável correspondente está em
[`alertas-finops.openapi.yaml`](alertas-finops.openapi.yaml).
---

## Alertas de governança de IA — SUI-347

## Autorização e isolamento

Base: `/api/v1/empresas/{empresaId}/alertas-finops`

- `PLATFORM_ADMIN`: consulta e altera alertas do tenant indicado na URL;
- `MANAGER`: consulta e altera somente alertas originados no departamento que gerencia;
- `COLLABORATOR` e demais perfis: acesso negado com HTTP 403.

O departamento é obtido do vínculo gerencial autenticado. Ele não é aceito como parâmetro do
cliente. O alerta mantém o departamento em que foi gerado, portanto uma transferência posterior
de funcionário ou gerente não muda o escopo do histórico.

## Endpoints

| Método | Caminho | Resultado |
|---|---|---|
| `GET` | `/` | Lista paginada e filtrada (`200`) |
| `GET` | `/{alertaId}` | Detalhe do alerta no escopo autorizado (`200`) |
| `PUT` | `/{alertaId}/resolucao` | Reconhece ou resolve o alerta (`200`) |

As respostas usam `Cache-Control: no-store`.

## Listagem e filtros

Parâmetros opcionais:

- `inicio` e `fim`: instantes ISO-8601 inclusivos aplicados a `ocorridoEm`;
- `categoria`: `MODELO_NAO_AUTORIZADO`, `LIMITE_TOKENS`, `LIMITE_CUSTO` ou `RISCO_BLOQUEADO`;
- `severidade`: `BAIXA`, `MEDIA`, `ALTA` ou `CRITICA`;
- `status`: `ABERTO`, `RECONHECIDO` ou `RESOLVIDO`;
- `page`: página baseada em zero, padrão `0`;
- `size`: quantidade entre 1 e 100, padrão `20`.

A ordenação é determinística por `ocorridoEm` decrescente e, em caso de empate, pelo identificador
do alerta em ordem crescente. A resposta contém `itens`, `pagina`, `tamanho`, `total` e
`totalPaginas`.

## Detalhe

O detalhe contém tenant, departamento, usuário, política, categoria, severidade, status, evidência
segura, ferramenta/modelo, instante da ocorrência, período de vigência da política e os timestamps
e responsáveis pelo reconhecimento e pela resolução. Alertas sem política associada podem não
possuir início e fim de vigência.

A evidência não contém prompt, resposta, JWT, token de autenticação ou chave de API.

## Reconhecimento e resolução

```json
{
  "status": "RESOLVIDO",
  "observacao": "Tratado com a equipe responsável"
}
```

São aceitos somente `RECONHECIDO` e `RESOLVIDO`. Um alerta pode passar diretamente de `ABERTO`
para `RESOLVIDO`; um alerta resolvido não pode voltar para um estado anterior. A operação preserva
`ocorridoEm`, `reconhecidoEm`, `reconhecidoPor`, `resolvidoEm` e `resolvidoPor`, sem apagar o
registro original. Repetir o mesmo estado é idempotente e não substitui seus timestamps.

## Erros

- `400 CONSULTA_ALERTA_INVALIDA`: período, paginação ou transição inválida;
- `403 ACESSO_NEGADO`: perfil ou tenant não autorizado;
- `404 ALERTA_FINOPS_NAO_ENCONTRADO`: alerta inexistente ou fora do departamento gerenciado.
