# MAESTRO / SUI-354 — Relatório de validação técnica RC4

**Candidata:** `0.1.0-rc4`  
**Data da execução:** 20/10/2026  
**Período de referência:** 2026-07-01 a 2026-07-31 (UTC)

## Veredito da execução

**39/39 testes automatizados aprovados** e **33/33 checagens da validação real aprovadas**. O teste de base real validou o manifesto de entrada dos 17 CSVs e reproduziu as baselines global e C01 com publicação de saídas por geração, hash/tamanho e marcador `CURRENT`.

## Baselines reproduzidas

| Métrica | Global julho/2026 | Tenant C01 julho/2026 | Resultado |
|---|---:|---:|---|
| MET-05 — custo total | USD 100.888,324 | USD 16.316,296 | PASS |
| MET-06 — custo/chamada | USD 0,1274259183243005 | USD 0,04377675227250776 | PASS |
| MET-07 — utilização do orçamento | 13,986361372879344% | 16,467683413621423% | PASS |
| MET-08 — custo sem `model_id` | 98,67641769923742% | 98,54599352696223% | PASS |

C01 é calculado isoladamente; não é comparado à baseline global.

## Correções e regressões RC4

- Datas de licença preenchidas inválidas agora têm diagnóstico explícito, bloqueiam o rateio e reprovam o gate específico, sem alterar diretamente MET-05 a MET-07.
- Orçamento ausente no período gera MET-07 N/A, aviso e execução concluída com métricas não conclusivas; não é tratado como chave natural corrompida. Um teste executa a CLI e confirma código 0 nesse caso.
- Custo total zero faz MET-08 N/A e shares nulas; o gate de shares aceita a condição não aplicável em vez de falhar por não somar 100%.
- O manifesto `generation_manifest.json` não pode ser symlink e deve resolver exatamente para um arquivo regular dentro da geração.
- Os rankings de concentração recebem estado `AVAILABLE_AS_DIAGNOSTIC_ONLY` quando MET-08 está inválida/inconclusiva.
- Foram adicionados testes para todos os achados: datas de licença (cálculo e CLI), orçamento ausente (cálculo e CLI), custo total zero, manifesto por symlink e status de concentração diagnóstica.

## Validação adicional

As 33 checagens reais incluem os valores MET-05 a MET-08 para global/C01; consistência do estado/gates da CLI; integridade de datas de licença; semântica da chave natural de orçamento; consistência de status dos diagnósticos de concentração; presença das fontes; manifesto dos 17 CSVs; consistência cambial aritmética; reconciliação de detalhe e shares; cobertura de centro de custo; hash/commit das gerações; checagem do hash do ZIP original.

- Hash SHA-256 da base de origem: `62b7180694ac703adaa9941d83d8e17d4bbece33470a88b5ca9637ce495c0a12`.
- Saída detalhada: `validation_sui354/validacao_real_sui354.json`.
- Saída dos testes: `resultado_testes_unitarios_sui354.txt`.

## Ressalvas remanescentes

- A validação cambial é aritmética porque não foi fornecida referência independente autenticada.
- Existem 34 linhas globais de faturamento sem `cost_center` (USD 1.775,884) e 6 linhas de C01 (USD 184,414), limitando o detalhamento por centro.
- `ai_budgets.csv` não possui coluna explícita de moeda; `budget_amount` segue a convenção USD aprovada no contrato SUI-352.
- O backend principal, o diff Git remoto e a branch-base não foram fornecidos. Não são declaradas integração HTTP/API, autorização de runtime, dashboards ou aprovação formal de produção; o contrato normativo mantém `effective_from=null`.

**Conclusão:** o pacote de referência RC4 passou nos testes disponíveis e na validação da base original. A conclusão não certifica o PR completo sem o diff Git e as fronteiras de integração ausentes.
