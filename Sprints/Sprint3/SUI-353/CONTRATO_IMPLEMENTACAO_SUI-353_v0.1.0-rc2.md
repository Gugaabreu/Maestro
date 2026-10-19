# Contrato de implementação — SUI-353 / MAESTRO MET-01 a MET-04

**Candidata:** `0.1.0-rc2`  
**Contrato normativo de fórmulas:** `CONTRATO_METRICAS_MVP1_v1.0-rc13.md` e `contrato_metricas_mvp1_v1.0-rc13.json`, entregues na SUI-352.  
**Escopo Jira:** SUI-353 — *S3.2: Implementar Métricas de Uso, Adoção, Tokens e Sucesso*.

Este documento especifica o motor de cálculo de referência `maestro_usage_metrics.py`. Ele não substitui nem altera a versão semântica das fórmulas do contrato SUI-352. A integração HTTP, autenticação real e dashboards não são declarados concluídos porque o repositório do backend principal não foi fornecido nesta tarefa.

## 1. Regras comuns

- O tenant deve ser autorizado pelo chamador antes da função de cálculo. A CLI exige `--company` por padrão; agregação global exige `--allow-global` explicitamente.
- O período é formado por datas de calendário UTC inclusivas. Sem datas, o padrão é o último mês-calendário completo em UTC.
- `ai_usage_logs.timestamp` ausente ou inválido é erro estrutural; os mesmos bytes verificados pelo manifesto SHA-256 são usados no parsing quando `--source-manifest` é fornecido.
- `company_id` é validado contra `companies.csv`. A identidade de empregado usa a chave composta `(company_id, employee_id)`.
- Dimensões aceitas: `department_id`, `ai_tool_id`, `model_id` e `cost_center`, desde que existam na fonte filtrada. Para MET-02, a população pode ser filtrada por `department_id` e `cost_center`; `ai_tool_id` e `model_id` não definem a população de empregados e fazem MET-02 retornar `NOT_APPLICABLE`, sem impedir os outros indicadores.
- Ausência não equivale a zero. Denominador zero nas métricas de razão retorna `value=null`, `status=NOT_APPLICABLE` e motivo. Para MET-01, ausência de linhas no período é um zero válido de chamadas desde que a coluna obrigatória exista; se uma política de frescor indicar `STALE` ou o frescor configurado não puder ser comprovado, o valor zero permanece inconclusivo (`is_conclusive=false`).
- Cobertura básica = registros válidos / registros selecionados × 100. Em fontes múltiplas, o índice resumido usa a menor cobertura aplicável e `source_breakdown` preserva as contagens por fonte/campo. O limiar padrão de conclusividade é 70%, configurável na chamada/CLI.
- `source_updated_at` é opcional porque a base não garante um carimbo de atualização autoritativo. Se uma política de frescor for solicitada, deve-se fornecer a data de atualização; ausência, inválida, futura ou vencida é marcada como `STALE` e não conclusiva.

## 2. Métricas implementadas

| ID | Fórmula | Unidade | Semântica de dado inválido |
|---|---|---|---|
| MET-01 | `SUM(request_count)` | chamadas | `request_count` ausente, não numérico, não finito, fracionário, zero ou negativo invalida o resultado; não publicar soma parcial. |
| MET-02 | colaboradores distintos `(company_id, employee_id)` com `active=True` e ao menos um log no período / total de colaboradores distintos com `active=True` no escopo × 100 | % | `active` só aceita `true`, `false`, `1`, `0`; identidade ausente, duplicada ou sem correspondência de cadastro torna MET-02 não conclusiva. A flag ativa é o snapshot atual, não histórico. |
| MET-03 | `(SUM(input_tokens) + SUM(output_tokens)) / SUM(request_count)` | tokens/chamada | qualquer token ausente, inválido, negativo, não finito ou fracionário torna o resultado `INVALID_DATA`; não somar parcialmente. Denominador zero retorna N/A. |
| MET-04 | `SUM(request_count WHERE request_status='success') / SUM(request_count) × 100` | % | as chamadas são ponderadas por `request_count`. Status ausente/desconhecido permanece no denominador e nunca entra no numerador; o diagnóstico é exposto e reduz a cobertura. Denominador zero retorna N/A. |

Catálogo de status conhecido no contrato atual: `success`, `error`, `timeout` e `rate_limited`. A entrada é normalizada por espaços externos e caixa antes da classificação. Um status desconhecido não é promovido a sucesso.

## 3. Formato de saída

A resposta JSON contém `contract_id`, `contract_version`, `generated_at`, `query` e `metrics`. O parâmetro opcional `group_by`/CLI `--group-by` também inclui uma lista `groups` com uma entrada por combinação de dimensão observada; cada grupo contém `group_values` e seu próprio conjunto `metrics`. As métricas no topo continuam representando o total filtrado, permitindo reconciliar os grupos com o agregado.

As dimensões agrupáveis são `department_id`, `ai_tool_id`, `model_id` e `cost_center`, se a coluna existir na fonte de uso. Valores de dimensão ausentes são preservados em um grupo com valor JSON `null`, em vez de serem descartados. `MET-02` retorna `NOT_APPLICABLE` dentro de grupos por `ai_tool_id` ou `model_id`, porque essas dimensões não definem uma população elegível de empregados.

Cada métrica inclui:

- `metric_id`, nome, `formula_version`, valor e unidade;
- período efetivo e filtros de dimensão;
- `status`, `reason` e `is_conclusive`;
- numerador e denominador, quando aplicáveis;
- bloco `coverage` com índice, status, limiar, contagens esperadas/observadas, `source_breakdown`, lacunas por campo, timestamp da última observação e frescor quando configurado.

Estados esperados incluem `AVAILABLE`, `AVAILABLE_NO_USAGE`, `PARTIAL_DATA`, `LOW_COVERAGE`, `MISSING_SOURCE`, `MISSING_SOURCE_COLUMN`, `INVALID_DATA`, `NOT_APPLICABLE` e `STALE`. Os valores são serializáveis como JSON estrito; `NaN` e infinitos não são publicados. Em escopo global, cada grupo inclui `company_id` implicitamente para não misturar identificadores de dimensão que possam se repetir entre tenants. Para `department_id`/`cost_center`, o agrupamento inclui valores existentes no cadastro de empregados mesmo se não houver uso no período, exibindo zero chamadas e a população elegível correspondente.

## 4. Cobertura dos critérios de aceite Jira

| Critério SUI-353 | Implementação/evidência |
|---|---|
| MET-01 a MET-04 determinísticas | `maestro_usage_metrics.py` usa funções puras de cálculo sobre DataFrames e carrega as fórmulas do contrato versionado. |
| Retornar valor, unidade, período e cobertura | `_result()` e `_coverage()` estruturam os metadados por métrica. |
| Intervalo selecionado pelo usuário | `--start-date` + `--end-date`; datas inclusivas em UTC. Sem datas: último mês completo. |
| Denominador elegível inclui usuários sem uso | MET-02 usa todos os colaboradores `active=True` da população filtrada como denominador; só o numerador exige log no intervalo. |
| `request_count` agrega chamadas | MET-01 soma chamadas; MET-03 e MET-04 usam a soma real de `request_count` como denominador/ponderação. |
| Denominador zero não vira zero silencioso | MET-02/03/04 retornam `value=null`, estado N/A e motivo quando a razão não é aplicável. MET-01 pode retornar zero válido quando não há linhas, a coluna existe e a política de frescor não está `STALE`. |
| Cobertura total, parcial e insuficiente testadas | `test_maestro_usage_metrics.py` cobre esses casos; `test_cli_usage_metrics.py` cobre a execução CLI e política de escopo. |
| Isolamento por tenant | Filtro por `company_id`, referências contra `companies.csv` e chave composta para identidade. Agregação global requer opt-in. |

## 5. Validação real de julho/2026

A validação é executada por `validate_sui353_real_base.py`, com SHA-256 da base original, manifesto de entrada dos 17 CSVs e comparação determinística dos valores abaixo.

| Métrica | Global | C01 |
|---|---:|---:|
| MET-01 | 791.741 | 372.716 |
| MET-02 | 47,2196478221% (1.019 / 2.158) | 82,1428571429% (276 / 336) |
| MET-03 | 775,4439418951 | 582,5513286255 |
| MET-04 | 95,1059753126% | 95,1177303899% |

C01 é calculado isoladamente; não é comparado às baselines globais. A validade histórica de MET-02 é limitada pelo snapshot `employees.active` atual, conforme SUI-352.

## 6. Execução e fronteiras de integração

```bash
python maestro_usage_metrics.py /caminho/R_Exportado \
  --company C01 --start-date 2026-07-01 --end-date 2026-07-31 \
  --source-manifest MANIFEST_ENTRADA_SHA256.txt \
  --output metricas_C01_jul2026.json
```

A implementação inclui motor reutilizável e CLI de referência, não um controller HTTP. O backend deve autenticar/autorizar a empresa no servidor e invocar o motor com o tenant autorizado. Nenhum endpoint ou dashboard é declarado integrado nesta entrega.


## 7. Ajustes da candidata 0.1.0-rc2

- MET-01 com zero chamadas permanece conclusiva somente quando qualquer política de frescor configurada não classificar a fonte como `STALE`. Fonte desatualizada/sem timestamp comprovado retorna `value=0`, `status=STALE` e `is_conclusive=false`.
- `group_by`/`--group-by` implementa decomposição adicional por dimensões autorizadas, mantém o agregado filtrado no topo, preserva grupos com dimensão ausente e documenta `MET-02=NOT_APPLICABLE` para agrupamento por ferramenta/modelo.
- A execução de grupos reutiliza os frames estruturais já validados no cálculo pai e o conjunto de chaves de empregados para validação de vínculo; não repete a validação estrutural global para cada grupo.
- O validador da base real confirma `start_date`, `end_date`, `end_inclusive=true` e `timezone=UTC` tanto no relatório quanto em cada métrica.
- A contagem de testes é verificada pelo executor; o relatório final usa a contagem real da execução RC2.


## Evidência real adicional de agregação RC2

Na base real de julho/2026, `--allow-global --group-by department_id` produziu 156 grupos considerando `(company_id, department_id)` para não combinar chaves locais entre tenants. A soma de `MET-01` por grupo reconcilia com 791.741 chamadas; a soma do numerador de sucesso reconcilia com 752.993; a soma do denominador de sucesso reconcilia com 791.741; e a soma da população elegível da MET-02 reconcilia com 2.158. Grupos existentes somente no cadastro de empregados continuam visíveis com zero chamadas no período.
