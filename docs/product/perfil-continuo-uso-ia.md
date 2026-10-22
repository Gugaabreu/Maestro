# Perfil contínuo de uso de IA do colaborador

## Finalidade

O perfil pessoal descreve como o uso de IA do colaborador mudou entre o período selecionado e o período anterior de mesma duração. Ele não representa produtividade, qualidade profissional, competência ou intenção e não gera score, ranking, missões ou recomendações.

O frontend reutiliza `GET /api/bff/dashboards/collaborator`. A identidade é obtida exclusivamente do bearer token; não existe parâmetro ou seletor de colaborador. O BFF consulta a API oficial para os dois intervalos e não recalcula fórmulas.

## Períodos

- `BIMONTHLY`: dois últimos meses completos e os dois meses imediatamente anteriores;
- `QUARTERLY`: três últimos meses completos e os três meses imediatamente anteriores;
- `SEMESTERLY`: seis últimos meses completos e os seis meses imediatamente anteriores.

Os limites são calculados em UTC. Ao mudar o período, toda a apresentação é reconstruída com a nova resposta, sem persistir classificação no usuário.

## Indicadores e textos derivados

Somente MET-01, MET-03 e MET-04 participam do perfil.

| Métrica | Aumento | Redução | Igualdade | Zero conclusivo |
| --- | --- | --- | --- | --- |
| MET-01 — Chamadas de IA | Mais chamadas que no período anterior | Menos chamadas que no período anterior | Mesmo volume do período anterior | Nenhuma chamada registrada |
| MET-03 — Tokens por chamada | Maior média que no período anterior | Menor média que no período anterior | Média estável em relação ao período anterior | Média de 0 tokens por chamada |
| MET-04 — Taxa de sucesso | Taxa maior que no período anterior | Taxa menor que no período anterior | Taxa estável em relação ao período anterior | 0% de sucesso registrado |

Esses rótulos descrevem exclusivamente a direção matemática da variação. “Maior” e “menor” não significam “melhor” ou “pior”. Não são usados limites arbitrários nem combinação das três métricas em uma nota.

## Estados de dados

| Condição do contrato | Apresentação |
| --- | --- |
| Estado `CONCLUSIVO` e valor diferente de zero | Valor, unidade, período, versão da fórmula e comparação descritiva |
| Estado `CONCLUSIVO` e valor igual a zero | Zero válido e texto específico da métrica |
| Estado `INCONCLUSIVO` com cobertura total igual a zero | Sem dados no período; nunca convertido em zero |
| Estado `INCONCLUSIVO` com cobertura total maior que zero | Resultado inconclusivo e observação de cobertura, quando fornecida |
| Métrica atual ausente na resposta | Dado ausente |
| Período anterior ausente ou inconclusivo | Valor atual preservado, sem comparação conclusiva |

## Privacidade e limites

- O navegador não envia `userId`, `employeeId` ou `companyId` na rota do colaborador.
- O backend deriva colaborador, empresa e escopo a partir do JWT e dos vínculos persistidos.
- O perfil não exibe prompts, respostas, credenciais ou conteúdo sensível.
- A primeira versão da API não possui um estado nominal separado para ausência. O perfil identifica ausência de registros por `INCONCLUSIVO` com cobertura total igual a zero, preservando o contrato vigente.
