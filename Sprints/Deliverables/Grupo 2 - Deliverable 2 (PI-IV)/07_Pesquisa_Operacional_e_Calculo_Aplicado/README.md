# Pesquisa Operacional e Cálculo Aplicado - MAESTRO

Este pacote apresenta uma aplicação reproduzível de Pesquisa Operacional ao
contexto do MAESTRO. O problema escolhido é a **realocação de licenças de IA
por assinatura** entre colaboradores com demanda observada, respeitando a
governança da ferramenta e o escopo organizacional.

## Evidências entregues

| Entregável | Evidência |
| --- | --- |
| Desenvolvimento do modelo de otimização | [Modelo matemático e decisões](01_modelo_otimizacao_licencas.md). |
| Implementação da solução matemática/computacional | [`scripts/pesquisa-operacional/otimizacao_licencas.py`](../../../../scripts/pesquisa-operacional/otimizacao_licencas.py). |
| Simulação de cenários | Cenários atual observado, otimização base, redução de 20% e expansão de 20%, descritos no modelo. |
| Resultados obtidos | [`resultados/resumo_cenarios.csv`](resultados/resumo_cenarios.csv), [`resultados/alocacoes_recomendadas.csv`](resultados/alocacoes_recomendadas.csv) e análise no documento do modelo. |

## Execução reproduzível

Na raiz do repositório, com Python 3.11+ e as dependências `pandas`, `numpy` e
`scipy` disponíveis:

```powershell
python scripts/pesquisa-operacional/otimizacao_licencas.py
```

O script lê exclusivamente os CSVs tratados em `backend/R_Exportado/` e grava
as evidências no diretório `resultados/`. Não altera a base de dados, não chama
serviços externos e não atribui licenças no produto.

## Limites éticos e de interpretação

- Os dados são sintéticos; os resultados não representam empresas ou pessoas reais.
- `request_count` bem-sucedido é uma **proxy de demanda**, e não prova produtividade,
  ROI, desempenho individual ou necessidade de licença.
- A saída é recomendação para revisão humana de gestor e governança; ela não deve
  automatizar contratação, remoção de acesso ou avaliação de pessoas.
- Não se calculam economias financeiras: o recorte não contém preço contratual
  confiável por assento nem regra de rescisão/recontratação.
