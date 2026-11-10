# Casos de referência da SUI-376

Todos os casos usam o artefato congelado `sui376-kmeans-1.0.0` com o pacote sintético auditado da SUI-374. O perfil é uma saída de inferência sobre a chave `(company_id, employee_id, period)`.

| Caso | Empresa | Colaborador | Período | Estado de entrada | Perfil obtido |
| --- | --- | --- | --- | --- | --- |
| Dois perfis na mesma empresa | C02 | C02-E0001 | 2026-07-01 | `ELIGIBLE` | P02 |
| Dois perfis na mesma empresa | C02 | C02-E0003 | 2026-07-01 | `ELIGIBLE` | P01 |
| Mesmo identificador local | C02 | E-LOCAL-001 | 2026-07-01 | `ELIGIBLE` | P02 |
| Mesmo identificador local | C16 | E-LOCAL-001 | 2026-07-01 | `ELIGIBLE` | P01 |
| Colaborador sem histórico suficiente | C01 | C01-E0003 | 2025-06-01 | `INSUFFICIENT_HISTORY` | Nulo |
| Mesmo colaborador após atingir elegibilidade | C01 | C01-E0003 | 2025-09-01 | `ELIGIBLE` | P01 |

Os dois primeiros casos podem ser consultados em `output/evaluation_assignments.csv`; os dois últimos, em `output/panel_assignments.csv`. Para reproduzir a colisão em memória, selecione C02-E0001 em C02 e C16-E0009 em C16 no snapshot `evaluation_population_snapshot.csv`. Substitua os dois identificadores locais por `E-LOCAL-001` na cópia das linhas e use `score_population` com o modelo congelado. A saída preserva as duas empresas e as atribuições de cada linha. A suíte de regressão testa também se o resultado em lote coincide com a inferência isolada de cada registro.

Em julho de 2026, C02 tem 93 elegíveis, com 21 no P01 e 72 no P02. Em março de 2026, C03 tem distribuição suprimida conforme a amostra mínima da SUI-374. Esses agregados estão em `output/company_distribution.csv`, que cobre os snapshots de desenvolvimento e avaliação.

Ao reaplicar o artefato aos arquivos auditados, o painel reproduziu as 31.095 linhas publicadas, incluindo 10.955 atribuições e 20.140 registros sem perfil. No snapshot reservado de julho, foram reproduzidas 860 linhas, com 279 atribuições (207 P01 e 72 P02) e 581 registros sem perfil.
