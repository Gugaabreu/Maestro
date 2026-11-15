# Piloto sintético: Dados e Analytics da NexoCode

Esta massa demonstra como tarefas de um sistema de trabalho podem ser associadas
às chamadas de IA do MAESTRO. A migration V36 cria `work_task_outcomes` (resultado
e esforço da tarefa) e `work_task_ai_usage` (vínculo com uma chamada). Nenhuma
chamada existente é alterada.

A fixture usa 12 registros individuais bem-sucedidos de abril de 2026 da empresa
`C01`, departamento `C01-D05`. Para cada um, cria uma tarefa simulada com IA e
uma tarefa comparável simulada sem IA, do mesmo tipo, complexidade e colaborador.
Os tempos, tipos e aprovações são **sintéticos**. A associação dessas chamadas
a tarefas também é sintética. Reaplicar a fixture substitui somente suas 24
tarefas e 12 vínculos; falhas revertem a transação.

## Aplicar no ambiente local

Com as migrations aplicadas e a carga original presente, na raiz do projeto:

```powershell
docker compose --env-file backend/.env cp scripts/environment/nexocode-data-analytics-tasks-demo.sql postgres:/tmp/nexocode-data-analytics-tasks-demo.sql
docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/nexocode-data-analytics-tasks-demo.sql'
```

## Conferir

```sql
SELECT COUNT(*) AS tarefas,
       COUNT(*) FILTER (WHERE l.usage_id IS NOT NULL) AS tarefas_com_ia
FROM work_task_outcomes t LEFT JOIN work_task_ai_usage l ON l.task_id = t.task_id
WHERE t.company_id = 'C01' AND t.source_system = 'MAESTRO_DEMO_DA_V1';
-- Esperado: 24 tarefas, 12 com IA.

SELECT t.task_type, t.complexity,
       CASE WHEN l.usage_id IS NULL THEN 'Sem IA' ELSE 'Com IA' END AS grupo,
       COUNT(*) AS tarefas, ROUND(AVG(t.work_minutes), 1) AS minutos_medios,
       COUNT(*) FILTER (WHERE t.approved) AS aprovadas,
       COALESCE(SUM(u.input_tokens + u.output_tokens), 0) AS tokens_vinculados
FROM work_task_outcomes t
LEFT JOIN work_task_ai_usage l ON l.task_id = t.task_id
LEFT JOIN ai_usage_logs u ON u.usage_id = l.usage_id
WHERE t.company_id = 'C01' AND t.source_system = 'MAESTRO_DEMO_DA_V1'
GROUP BY t.task_type, t.complexity, grupo
ORDER BY t.task_type, t.complexity, grupo;
```

Os resultados permitem comparar volume, aprovação, minutos e tokens por tipo e
complexidade. O tempo de uma chamada não substitui `work_minutes`: este campo
representa esforço humano informado pelo sistema de trabalho. Esta massa não
comprova produtividade real nem fornece benefício financeiro para calcular ROI.
Em produção, o identificador da tarefa deve vir do sistema de origem, e a empresa
deve validar a regra de associação com as chamadas de IA.

## Visão pessoal do gestor

Para demonstrar a comparação em **Meu uso** do Gerente 007, aplique também
`manager-personal-tasks-demo.sql` após a carga acima. Ele cria seis tarefas
sintéticas, três com e três sem IA, vinculando três chamadas de abril de 2026
que já existem. O departamento da tarefa segue o registro histórico da chamada.

```powershell
docker compose --env-file backend/.env cp scripts/environment/manager-personal-tasks-demo.sql postgres:/tmp/manager-personal-tasks-demo.sql
docker compose --env-file backend/.env exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -f /tmp/manager-personal-tasks-demo.sql'
```
