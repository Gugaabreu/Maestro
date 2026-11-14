# Resultados por tarefa

`GET /api/v1/empresas/{empresaId}/resultados-tarefas?mes=YYYY-MM`

Para consultar a janela comum das análises, envie
`?inicio=YYYY-MM&fim=YYYY-MM` (ambos inclusivos, até 12 meses). Esse par tem
precedência sobre `mes`. O campo `mes` da resposta informa o mês final da
janela; as linhas agregam as tarefas de todos os meses solicitados.

Consulta somente para `TENANT_ADMIN` da empresa autenticada. Sem `mes`, a API
seleciona o mês mais recente com tarefas registradas na empresa. A resposta usa
`Cache-Control: no-store` e contém `mes`, `estado` (`DISPONIVEL` ou `SEM_DADOS`)
e `linhas`. Cada linha identifica colaborador, departamento, tipo de tarefa,
complexidade, presença de IA, origem dos dados, quantidade de tarefas,
quantidade aprovada, minutos totais (incluindo tarefas não aprovadas),
minutos médios por tarefa aprovada e tokens médios por
tarefa aprovada. Uma média sem tarefas aprovadas é `null`.

Os minutos vêm de `work_task_outcomes.work_minutes`, informados pelo sistema de
trabalho; não derivam da latência de IA. Tokens vêm das chamadas em
`work_task_ai_usage`, sem duplicar as tarefas em agregações. A presença de IA
significa que há pelo menos uma chamada vinculada à tarefa. `origem` distingue
`INTEGRACAO` de `DEMONSTRACAO_SINTETICA`.

A apresentação compara apenas linhas do mesmo tipo e complexidade. O indicador
de tempo por entrega aprovada usa `minutosTotais / aprovadas`, incluindo o
esforço das tarefas não aprovadas, e só compara colaboradores com registros
com e sem IA no mesmo departamento, tipo, complexidade e origem. A contagem
de pares e de tarefas excluídas acompanha o resultado. A variação exibida é
`(tempo com IA / tempo sem IA − 1) × 100`; valores negativos indicam menor
tempo observado no grupo com IA. Se um grupo não tiver aprovações, ou as
origens forem misturadas, a comparação fica indisponível. O resultado é
observacional, sem atribuição causal à IA.

`GET /api/v1/empresas/{empresaId}/resultados-tarefas/me?inicio=YYYY-MM&fim=YYYY-MM`
atende colaboradores e gestores. O colaborador é determinado pela sessão,
sem parâmetro de identidade enviado pelo navegador. A consulta devolve somente
as próprias tarefas no período (até 12 meses): tipo, complexidade, origem,
minutos, aprovação e vínculo com IA. A interface compara a mediana dos minutos
das entregas aprovadas do mesmo tipo, complexidade e origem, indicando as
contagens e a limitação observacional. Sem tarefas, retorna `SEM_DADOS`.

A contagem
de tarefas e aprovadas informa a cobertura de cada média. O contrato não
fornece nota individual de produtividade nem benefício financeiro. A fixture
local está em [Dados e Analytics](../../scripts/environment/nexocode-data-analytics-tasks-demo.md).
