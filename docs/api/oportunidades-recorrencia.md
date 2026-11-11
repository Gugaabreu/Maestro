# API de oportunidades por recorrência de contexto

O administrador da empresa consulta padrões de recorrência no histórico consolidado. A proposta pede avaliação humana de uma possível Skill corporativa. O diagnóstico de etapas da SUI-379 continua em seu contrato próprio. [OpenAPI de recorrência](../../backend/src/main/resources/static/openapi/oportunidades-recorrencia-v1.yaml) · [OpenAPI da SUI-379](../../backend/src/main/resources/static/openapi/diagnostico-processos-v1.yaml)

## Operações

| Operação | Backend | BFF |
| --- | --- | --- |
| Lista | `GET /api/v1/empresas/{empresaId}/oportunidades-recorrencia` | `GET /api/bff/dashboards/company-admin/recurrence-opportunities` |
| Detalhe | `GET /api/v1/empresas/{empresaId}/oportunidades-recorrencia/{contextoId}` | `GET /api/bff/dashboards/company-admin/recurrence-opportunities/{contextoId}` |

As duas operações exigem Bearer JWT de `TENANT_ADMIN` da própria empresa. O BFF resolve o identificador de destino a partir da sessão e encaminha o Bearer. A API valida o papel, a identidade ativa e a empresa antes da consulta. Para abrir o detalhe, use o `contextoId` retornado pela lista e o mesmo mês. As respostas de sucesso usam `Cache-Control: no-store`.

`period=YYYY-MM-01` é o único parâmetro aceito. A consulta padrão usa o mês em curso. Cada consulta cobre um mês calendário, com início inclusivo e fim exclusivo. O fim é o primeiro instante do mês seguinte para meses completos e o instante da consulta para o mês atual. As fronteiras são calculadas em UTC e aplicadas aos timestamps locais do histórico nessa convenção. Meses futuros, ano zero e parâmetros extras ou repetidos são inválidos. A resposta é um agregado do mês.

## Fonte e fórmula

A regra `recorrencia-contexto-v1` lê `ai_usage_logs` da empresa autenticada. A unidade é **chamadas de IA**, calculada pela soma de `request_count` dos registros bem-sucedidos com contagem positiva e classificados como `PERMITIDO` pela regra da MET-09. A classificação considera o registro de aprovação da ferramenta, a data de aprovação e os departamentos autorizados da empresa. [Regra de métricas de segurança](metricas-seguranca.md)

O contexto é a combinação de projeto cadastrado e aplicação, com os espaços de borda removidos pela normalização canônica do Maestro e caixa convertida com `Locale.ROOT`. O agrupamento final independe da collation do banco para essas variantes. Registros elegíveis sem projeto ou aplicação utilizável entram apenas em `chamadasElegiveis`. Um contexto é publicado quando a soma chega a **10 chamadas**. A ordem da lista segue o identificador opaco e serve à apresentação. Um registro histórico pode agregar várias chamadas, por isso o detalhe informa separadamente a quantidade de registros consolidados.

## Campos retornados

| Campo | Origem e significado |
| --- | --- |
| `empresaId` | Empresa conferida pelo backend para o administrador da sessão. |
| `periodo.inicioInclusivo`, `periodo.fimExclusivo` | Limites da leitura em ISO 8601 UTC. |
| `fonte`, `versaoRegra`, `minimoChamadas` | Origem `AI_USAGE_LOGS`, versão `recorrencia-contexto-v1` e limiar 10. |
| `cobertura.chamadasElegiveis` | Soma das chamadas bem-sucedidas e permitidas no período, com ou sem contexto. |
| `cobertura.chamadasContextualizadas` | Parcela das chamadas elegíveis com projeto e aplicação utilizáveis. |
| `estado`, `oportunidades` | Estado da lista e resumos de contextos que atingiram o limiar. |
| `contextoId`, `titulo`, `chamadas` | Identificador HMAC por empresa, versão, projeto e aplicação, título controlado e soma de chamadas do grupo. |
| `oportunidade` | Detalhe de um contexto que atingiu o limiar no período autorizado. |
| `oportunidade.evidencias.registrosConsolidados` | Contagem de registros históricos elegíveis que compõem a soma do contexto. |
| `oportunidade.proposta.tipo`, `oportunidade.proposta.acao` | Tipo `SKILL_CORPORATIVA` e convite para avaliar a necessidade com a equipe. |
| `oportunidade.justificativa`, `oportunidade.limitacoes` | Evidência da contagem e limites de interpretação. O contexto descreve uso associado a projeto e aplicação. A tarefa executada e a viabilidade exigem confirmação humana. |

Projeto, aplicação, dados de usuários, prompts, respostas, credenciais e IDs técnicos de chamadas ficam fora dos DTOs públicos. A contagem informa recorrência observada. Economia, produtividade, prioridade e confiança exigem métricas próprias.

## Estados e erros

| Resultado | Significado |
| --- | --- |
| `200 OPORTUNIDADE_DISPONIVEL` | Um ou mais contextos atingiram o limiar. |
| `200 DADOS_INSUFICIENTES` | Menos de 10 chamadas contextualizadas. A lista fica vazia e a cobertura informa a amostra observada, inclusive zero. |
| `200 NENHUMA_OPORTUNIDADE` | Pelo menos 10 chamadas contextualizadas no mês, distribuídas em contextos abaixo do limiar. A lista fica vazia. |
| `400 CONSULTA_METRICAS_INVALIDA` | Identificador, período ou filtro inválido. |
| `401` / `403` | Falha de autenticação ou acesso negado. Na negativa de escopo da aplicação, o código é `ACESSO_NEGADO`. |
| `404 RECURSO_NAO_ENCONTRADO` | O contexto solicitado não está entre as oportunidades do mês autorizado. |
| `503 ERRO_INTERNO` | Chave de identificação ausente ou inválida. |
| `500 ERRO_INTERNO` | Falha interna na consulta. |

Erros da aplicação usam Problem Detail com `type`, `title`, `status`, `detail`, `codigo` e os campos `instance` e `traceId` quando disponíveis. Negativas dos filtros de segurança seguem o contrato vigente de autenticação. O BFF retorna `{code, message}` nos erros. Usa `503 UPSTREAM_UNAVAILABLE` para indisponibilidade ou timeout e `502 DASHBOARD_ERROR` para falha interna do backend ou resposta incompatível.

## Configuração da homologação

Forneça `OPORTUNIDADES_RECORRENCIA_HMAC_KEY` ao processo do backend como segredo de 32 bytes codificado em 64 caracteres hexadecimais. Use uma chave dedicada, compartilhada entre as instâncias do mesmo ambiente. A troca de chave altera os identificadores retornados. O frontend deve buscar novamente a lista ao abrir outro período ou após uma troca de configuração.

O [Compose de homologação](../../Sprints/Sprint4/SUI-381/compose.homologacao.yaml) encaminha a chave a partir do ambiente usado pelo Compose. Para consultar a base histórica durante a demonstração, envie explicitamente o mês de interesse em `period`.
