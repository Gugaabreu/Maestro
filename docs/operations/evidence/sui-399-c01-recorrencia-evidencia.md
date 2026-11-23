# SUI-399 — evidência da massa sintética C01

**Verificação:** 23/11/2026, ambiente local de homologação via Docker Compose  
**Banco:** `qsoft_ai_governance`, PostgreSQL 17.11  
**Tenant:** C01, marcado em `demo_tenants` como demonstração sintética  
**Período da fixture:** novembro/2026, até 23/11 (UTC)  
**Reprodutibilidade:** `scripts/environment/generate_sui399_recurrence_demo.py`, seed 399

## Carga confirmada

| Cenário sintético | Chamadas esperadas | Chamadas confirmadas |
| --- | ---: | ---: |
| Resumo de reuniões e decisões | 8 | 8 |
| Revisão de pull requests | 10 | 10 |
| Relatório mensal de indicadores | 14 | 14 |
| Rascunho de casos de teste | 15 | 15 |
| Classificação inicial de solicitações | 19 | 19 |
| **Total** | **66** | **66** |

As 66 chamadas foram concluídas e permitidas pelas aprovações de ferramenta da C01. A fixture soma 117.501 tokens de entrada e saída. A carga foi aplicada duas vezes; a segunda removeu e recriou as mesmas 66 linhas, confirmando idempotência sem duplicações.

## Resultado da regra de recorrência

A consulta considera todos os contextos elegíveis da C01 em novembro. A consulta mensal anterior à fixture confirmou que esse mês não tinha grupos elegíveis, então a janela mostra os cinco cenários desta task:

| Limiar | Grupos que atingem o limite | Chamadas nesses grupos |
| ---: | ---: | ---: |
| 10 (padrão) | 4 de 5 | 58 |
| 15 (simulação) | 2 de 5 | 34 |

Quatro cenários atingem 10 chamadas (10, 14, 15 e 19) e dois atingem 15 (15 e 19). Os registros foram datados entre 01 e 23/11 para aparecerem no mês corrente durante a apresentação. O filtro global de análises do administrador agora permite selecionar o mês atual e informa que os dados vão até hoje.

## Métricas, ranking e privacidade

As novas linhas entram na fonte `ai_usage_logs`, usada pelos cálculos existentes de métricas e ranking. Não foram alteradas fórmulas, pesos, configurações de limiar nem snapshots derivados. Os testes de serviço de métricas/ranking passaram (30 testes), assim como os testes de endpoint e persistência de métricas/ranking (41 testes, perfil de teste/H2). Os testes da API de recorrência passaram (4 testes), incluindo a regra de que o rótulo de cenário só aparece para um tenant em `demo_tenants` e com prefixo reservado `DEMO-SUI399:`. O frontend passou nos 17 testes focados e no build de produção; os containers atualizados ficaram saudáveis e a página local respondeu HTTP 200.

Os nomes dos cenários são rótulos sintéticos preparados para demonstração. Eles não são descobertos pela análise: a regra soma chamadas bem-sucedidas e permitidas por projeto e aplicativo, sem ler prompts nem confirmar que os pedidos eram a mesma tarefa. O administrador deve validar o contexto com a equipe. Os modelos dessa massa não têm preços completos; ela demonstra frequência, não ROI ou economia em dinheiro.
