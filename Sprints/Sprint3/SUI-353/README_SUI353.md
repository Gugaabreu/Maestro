# MAESTRO MVP 1 — pacote de validação e implementação de métricas

**Task de implementação:** SUI-353 — *S3.2: Implementar Métricas de Uso, Adoção, Tokens e Sucesso*.  
**Contrato de referência:** `CONTRATO_METRICAS_MVP1_v1.0-rc13.md` e `contrato_metricas_mvp1_v1.0-rc13.json` (SUI-352).  
**Candidata desta implementação:** `0.1.0-rc2`. A versão de fórmula continua a ser a do contrato (`formula_version=1.0-rc5`); esta candidata implementa o cálculo sem alterar as fórmulas acordadas.

## Escopo entregue nesta task

O módulo `maestro_usage_metrics.py` implementa MET-01 a MET-04 como motor determinístico e CLI de referência:

- **MET-01 — Chamadas:** soma de `request_count`, nunca contagem de linhas.
- **MET-02 — Usuários ativos:** distinct `(company_id, employee_id)` ativo com uso no intervalo / distinct funcionários com `employees.active=True` no mesmo tenant/população elegível × 100. A flag é o snapshot da base, não histórico de vínculo.
- **MET-03 — Tokens por chamada:** `(SUM(input_tokens) + SUM(output_tokens)) / SUM(request_count)`; não publica soma parcial quando tokens obrigatórios estão ausentes/inválidos.
- **MET-04 — Taxa de sucesso:** `SUM(request_count WHERE request_status='success') / SUM(request_count) × 100`; status desconhecidos ficam no denominador e nunca são considerados sucesso.

As quatro respostas incluem valor, unidade, intervalo, filtros de dimensão, status, numerador/denominador quando aplicável, cobertura, população esperada/observada, lacunas por campo e frescor quando configurado. Denominador zero resulta em `NOT_APPLICABLE`/valor `null` para métricas de razão; não é convertido silenciosamente em zero.

## Agregação por dimensões

A resposta normal continua trazendo os quatro totais para o escopo filtrado. Use `--group-by` para incluir também uma decomposição por uma ou mais dimensões, sem descartar os registros que não têm valor na dimensão. Os valores ausentes aparecem no `group_values` do grupo como `null`.

```bash
python maestro_usage_metrics.py /caminho/R_Exportado \
  --company C01 --start-date 2026-07-01 --end-date 2026-07-31 \
  --group-by department_id ai_tool_id --output metricas_C01_por_departamento_ferramenta.json
```

`MET-02` retorna `NOT_APPLICABLE` nos grupos por `ai_tool_id` ou `model_id`, porque esses recortes não definem população de empregados elegíveis. Grupos por `department_id` ou `cost_center` incluem valores existentes no cadastro de empregados mesmo que não haja uso naquele período, para mostrar zero chamadas e a população elegível. Em escopo global, `company_id` é incluído implicitamente em cada chave de grupo para não misturar dimensões tenant-localizadas.

## Execução

Instale a dependência utilizada pelo motor:

```bash
python -m pip install pandas
```

Exemplo para um tenant autorizado e intervalo selecionado:

```bash
python maestro_usage_metrics.py /caminho/para/R_Exportado \
  --company C01 --start-date 2026-07-01 --end-date 2026-07-31 \
  --source-manifest MANIFEST_ENTRADA_SHA256.txt \
  --output metricas_C01_jul2026.json
```

A agregação global exige a opção explícita `--allow-global` e deve ser usada apenas para reconciliação administrativa:

```bash
python maestro_usage_metrics.py /caminho/para/R_Exportado \
  --allow-global --start-date 2026-07-01 --end-date 2026-07-31 \
  --source-manifest MANIFEST_ENTRADA_SHA256.txt \
  --output metricas_global_jul2026.json
```

Sem datas, o período padrão é o último mês-calendário completo em UTC. Datas fornecidas são inclusivas, interpretadas como datas de calendário UTC; timestamps da fonte são normalizados para UTC. `--coverage-threshold` altera o limiar de conclusividade (padrão 70%). `--source-updated-at` e `--freshness-max-age-days` permitem avaliar frescor quando a data de atualização for conhecida.

**Segurança/integração:** este motor não é um controller HTTP nem a fronteira de autenticação. A integração de backend deve obter `company_id` das credenciais/autorização do servidor; não confie em um `company_id` escolhido pelo cliente sem autorização. A CLI implementa cálculos de referência e não declara integração a API ou dashboards.

## Validação reproduzível da SUI-353

- `validate_sui353_real_base.py` verifica SHA-256 do ZIP original, os 17 CSVs e reproduz as baselines globais e C01 de julho/2026.
- A validação real usa `base/R_Exportado`, `MANIFEST_ENTRADA_SHA256.txt` e `/mnt/data/base_tratada_maestro_corrigida_source.zip` (ou o caminho equivalente no ambiente que executar).
- Saídas reais ficam em `validation_sui353/`: `metricas_global_jul2026.json`, `metricas_C01_jul2026.json` e `validacao_real_sui353.json`.

Resultados de referência esperados, conforme contrato SUI-352:

| Métrica | Global julho/2026 | Tenant C01 julho/2026 |
|---|---:|---:|
| MET-01 | 791.741 chamadas | 372.716 chamadas |
| MET-02 | 1.019 / 2.158 = 47,2196478% | 276 / 336 = 82,1428571% |
| MET-03 | 775,4439419 tokens/chamada | 582,5513286 tokens/chamada |
| MET-04 | 752.993 / 791.741 = 95,1059753% | 354.519 / 372.716 = 95,1177304% |

C01 é calculado isoladamente e não é comparado com baselines globais.

## Suíte automatizada

O executor `run_all_cli_batches.py` agora inclui tanto os testes herdados da validação SUI-352 quanto os testes próprios da implementação SUI-353:

- Unitários: `test_metric_calculations.py`, `test_met08_composicao.py`, `test_regras_met09.py` e `test_maestro_usage_metrics.py`.
- CLI: `test_cli_integration.py` e `test_cli_usage_metrics.py`.
- O fingerprint inclui o código MET-01..MET-04, o adaptador/validador herdado, os testes e os contratos relevantes.
- Para uma rodada oficial completa, execute:

```bash
python run_all_cli_batches.py --reset-log 1 1
python run_all_cli_batches.py 2 13
```

O último lote executa os testes unitários no mesmo fingerprint e declara sucesso somente quando todos os 13 lotes CLI e os unitários atuais estiverem aprovados. Na candidata RC2, a suíte registrada é de 170 testes unitários e 61 testes CLI (231 no total). Também é possível executar rapidamente os testes do motor:

```bash
python -m unittest -v test_maestro_usage_metrics test_cli_usage_metrics
```

## Pacote e limitações conhecidas

A base original contém 17 CSVs e é verificada por SHA-256. A taxa de usuários ativos usa `employees.active` atual porque a fonte não contém histórico de vigência. Valores monetários e fórmulas das métricas que não fazem parte da SUI-353 permanecem definidos pelo contrato SUI-352. A execução de referência global/C01 comprova cálculo e reconciliação, não integração HTTP nem autorização real de usuário.

O pacote também preserva o validador/artefatos SUI-352 para rastreabilidade; a implementação nova está separada em `maestro_usage_metrics.py` e seus testes específicos. Na candidata RC2, o zero válido de MET-01 nunca é conclusivo quando uma política de frescor classifica a fonte como `STALE`, o validador real compara os períodos completos e `group_by` está coberto por testes de reconciliação incluindo departamentos sem uso e chaves dimensionais repetidas entre tenants. A validação real da decomposição por departamento gerou 156 grupos e reconcilia chamadas, sucesso, tokens e população ativa com os totais globais. A geração usa os frames e o registro de empregados já validados, evitando revalidar toda a base a cada grupo.
