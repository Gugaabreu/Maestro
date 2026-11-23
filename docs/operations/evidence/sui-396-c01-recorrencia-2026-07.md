# SUI-396 — evidência C01 para recorrência

**Coleta:** 23/11/2026  
**Fonte:** PostgreSQL local de demonstração, empresa sintética `C01`  
**Janela:** 01/07/2026 00:00 UTC (inclusivo) a 01/08/2026 00:00 UTC (exclusivo)

## Regra aplicada

A consulta reproduziu a elegibilidade de `UsoRecorrenteRepositoryJdbc`:

- `request_count > 0`;
- `request_status = success`, normalizado;
- ferramenta aprovada até a data do uso;
- departamento coberto pela aprovação da ferramenta.

Os grupos foram formados por `project_id` e aplicação normalizada (`trim` e
minúsculas). Nenhum prompt, resposta, identificador de usuário ou conteúdo de
requisição foi consultado ou exportado.

| Medida | Resultado |
| --- | ---: |
| Chamadas elegíveis | 343.901 |
| Chamadas contextualizadas | 249.291 |
| Chamadas sem contexto completo | 94.610 |
| Contextos completos | 20 |
| Contextos com preço completo no catálogo | 0 |
| Contextos com custo inconclusivo | 20 |
| Tokens de entrada médios por chamada contextualizada | 165,60 |
| Tokens de saída médios por chamada contextualizada | 99,72 |

## Resultado para o cálculo financeiro

Todos os contextos completos contêm ao menos um registro cujo modelo não possui
preço de entrada ou de saída no catálogo. Por isso, o custo médio por chamada pelo
método oficial `tokens × preço do modelo` é **inconclusivo para os 20 contextos**.
Não foi usado zero, custo parcial ou a fatura agregada como substituto, porque nenhum
deles preservaria a fórmula definida para a SUI-396.

O dado demonstra a necessidade de preencher o catálogo de preços antes de derivar um
limiar financeiro para a C01. Até lá, o limiar operacional vigente de 10 chamadas não
deve ser apresentado como ponto de equilíbrio econômico.
