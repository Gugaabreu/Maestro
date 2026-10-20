# Contrato de implementação — SUI-354 / MAESTRO MET-05 a MET-08

**Candidata:** `0.1.0-rc4`  
**Contrato normativo de fórmulas:** `CONTRATO_METRICAS_MVP1_v1.0-rc13.md` e `contrato_metricas_mvp1_v1.0-rc13.json`, da SUI-352.  
**Escopo Jira:** SUI-354 — S3.3: Implementar Métricas de Custo, Orçamento e Concentração.

Este documento descreve o motor de referência `maestro_cost_metrics.py`. Não altera as fórmulas versionadas (`formula_version=1.0-rc5`) nem declara integração HTTP, autenticação no backend ou dashboards como concluídos.

## 1. Métricas cobertas

| ID | Fórmula normativa | Unidade | Regra principal |
|---|---|---|---|
| MET-05 | `SUM(ai_billing.total_cost_usd)` | USD | Sem soma parcial; overflow ou valor inválido produz `INVALID_DATA`. |
| MET-06 | `SUM(total_cost_usd) / SUM(request_count)` | USD/chamada | Fontes no mesmo tenant/período; chamadas inválidas geram `INVALID_DATA`; zero/ausência válida resulta N/A. |
| MET-07 | `SUM(total_cost_usd) / SUM(budget_amount) * 100` | % | Ausência de orçamento no período é N/A, não zero; chaves/valores presentes mas inválidos reprovam integridade. |
| MET-08 | Composição por empresa/ferramenta/modelo; componente adicional `SUM(cost WHERE model_id IS NULL) / SUM(cost) * 100` | USD e % | Mantém buckets de referência ausente/incompatível; participaçōes só podem ser consideradas válidas quando o denominador da empresa é diferente de zero. |

## 2. Regras de integridade e estado

- O tenant é selecionado por `--company`; a agregação global exige `--allow-global` explícito. O motor não substitui autorização de backend.
- Os identificadores são normalizados antes de checar ausência, unicidade e relações.
- Ausência de orçamento no mês mantém `budget_natural_key_valid=true` (não há linha cuja chave natural possa estar duplicada/incompleta), define `budget_rows_present=false`, `budget_data_status=NO_ROWS_FOR_PERIOD`, gera aviso e MET-07 `NOT_APPLICABLE`. Orçamento observado mas inválido continua reprovando o gate.
- `assigned_date`/`expiration_date` em branco são ausências documentadas; valores preenchidos não parseáveis produzem `met08_license_dates_valid=false`, `FAIL_INVALID_LICENSE_DATES` no diagnóstico e bloqueio total do rateio individual. MET-05 a MET-07 mantêm seus próprios resultados; o estado geral reprova o gate auxiliar de integridade do rateio.
- Custo total zero mantém MET-05 válida. MET-08 retorna `NOT_APPLICABLE`; shares são nulas e a checagem de shares aceita o estado zero-total somente quando todas as shares da empresa estão nulas. O estado não deve ser interpretado como composição reconciliada a 100%.
- Quando MET-08 é inválida ou inconclusiva, os rankings auxiliares recebem `AVAILABLE_AS_DIAGNOSTIC_ONLY` quando houver detalhe; isso não promove a métrica a resultado validado.
- `generation_manifest.json` deve ser arquivo regular dentro da geração (não symlink). O resolvedor valida caminho, tamanho e SHA-256, além de exigir geração sob `generations/` e `CURRENT` regular.
- O manifesto de entrada valida os mesmos bytes utilizados no parsing.

## 3. Gates da execução

`FAIL` e código 1 se houver falha cambial configurada, dados de métrica classificados como `INVALID_DATA`, chave natural de orçamento inválida quando há linhas, vínculo de licença inválido, datas de licença preenchidas inválidas, falha na reconciliação do detalhe ou shares inconsistentes quando definidas.

`COMPLETED_WITH_NON_CONCLUSIVE_METRICS` e código 0 quando os gates de integridade passam, mas há métrica legitimamente N/A/inconclusiva (por exemplo, sem orçamento do mês ou denominador zero). `PASS_WITH_DOCUMENTED_WARNINGS` e código 0 exige também métricas conclusivas. Falha estrutural que impede publicar o relatório resulta em código 2.

## 4. Evidência da RC4

- 39/39 testes automatizados passaram após as novas regressões.
- 33/33 checagens reais passaram com os 17 CSVs verificados pelo manifesto, para o escopo global e C01 de julho/2026.
- Baselines continuam a reproduzir MET-05 global USD 100.888,324 / C01 USD 16.316,296; MET-06 global USD 0,1274259183243005 / C01 USD 0,04377675227250776; MET-07 global 13,986361372879344% / C01 16,467683413621423%; MET-08 global 98,67641769923742% / C01 98,54599352696223%.
- Os resultados reais comprovam reprodução das baselines e os caminhos validados; não comprovam autenticação da taxa cambial externa, integração com backend/API/dashboard nem aprovação formal de produção.

## 5. Limitações conhecidas

A taxa cambial não foi autenticada por fonte externa independente. O detalhamento por `cost_center` é incompleto em 34 linhas globais e 6 de C01 em julho/2026. A moeda do orçamento não está explícita na fonte e é tratada como USD por decisão SUI-352. O backend principal e o diff Git remoto não foram fornecidos; portanto, o escopo comprovado é motor/CLI/testes/artefatos de referência.
