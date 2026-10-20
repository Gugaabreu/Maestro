# Code review crítico — SUI-354 RC4

**Objeto:** pacote de referência `0.1.0-rc4`, MET-05 a MET-08.  
**Validação:** 39/39 testes automatizados e 33/33 checagens reais de julho/2026 passaram.

## Achados do review anterior e resolução RC4

| Achado | Resolução | Evidência |
|---|---|---|
| Datas preenchidas inválidas em licença não reprovavam gate explícito | Adicionado `met08_license_dates_valid`, diagnóstico por campo/linha, aviso explícito e bloqueio do rateio | `test_invalid_nonblank_license_dates_fail_specific_integrity_gate_and_suppress_allocation` |
| Orçamento ausente fazia a execução inteira falhar como chave inválida | Ausência por período agora é `NO_ROWS_FOR_PERIOD`; a chave natural é válida por ausência de linhas, MET-07 fica N/A e CLI retorna 0 se os outros gates passam | Testes de cálculo e CLI `test_missing_period_budget_is_na_not_natural_key_corruption` / `test_cli_returns_zero_when_selected_period_budget_is_absent` |
| Custo total zero fazia a reconciliação de shares falhar | Shares nulas são aceitas como não aplicáveis quando o custo total por empresa é zero; MET-08 segue N/A | `test_zero_cost_makes_met08_shares_not_applicable_but_gate_passes` |
| `generation_manifest.json` podia ser symlink para fora da geração | O resolvedor rejeita manifesto simbólico, exige caminho resolvido dentro da geração e usa `O_NOFOLLOW` quando disponível | `test_current_generation_rejects_manifest_symlink_escape` |
| Ranking de concentração podia declarar `AVAILABLE` com MET-08 inválida/N/A | O diagnóstico usa `AVAILABLE_AS_DIAGNOSTIC_ONLY` quando a métrica não é conclusiva | `test_invalid_met08_reference_marks_concentration_as_diagnostic_only` |

## Problemas encontrados nesta rodada

Nenhum dos quatro achados médios do review RC3 continuou reproduzível nos cenários cobertos pelos novos testes. Isso não equivale a uma prova de ausência de todos os bugs: a validação real usa uma base específica e os testes sintéticos cobrem apenas casos explicitamente enumerados.

## Pontos positivos

- Fórmulas normativas e `formula_version=1.0-rc5` preservadas.
- Identificadores normalizados antes dos joins e gates específicos de tenant.
- Ausência é diferenciada de zero e de erro de integridade.
- `CURRENT` é o ponto de commit do bundle e o resolvedor verifica manifesto, tamanho e SHA-256.
- O rateio é opt-in e restrito; diagnósticos não promovem MET-08 inválida a composição validada.
- Baselines globais/C01 reproduzidas com os 17 CSVs originais e manifesto SHA-256.

## Riscos/limitações que permanecem

- Não foi fornecida referência cambial externa autenticada; a consistência aritmética não prova procedência da taxa.
- 34 linhas globais e 6 de C01 não possuem `cost_center`, tornando incompleto o detalhe por centro de custo.
- Orçamentos são tratados em USD por decisão SUI-352 porque `ai_budgets.csv` não tem coluna de moeda.
- O backend principal, diff Git remoto e branch-base não foram fornecidos; não é possível certificar alterações fora do escopo nem integração real com API/autorização/dashboards.

## Veredito

**Aprovado com ressalvas para o pacote de referência RC4.** As correções específicas reproduzidas no review RC3 foram implementadas e novas regressões passaram. A aprovação formal do PR/branch completa permanece condicionada à inspeção do diff Git e às integrações ausentes.
