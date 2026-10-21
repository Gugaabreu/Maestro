# MAESTRO — Contrato das métricas do MVP 1

**Identificador:** MAESTRO-METRICS-MVP1  
**Versão:** 1.0-rc13  
**Data:** 2026-10-14  
**Estado:** release candidate 1.0-rc13. Esta versão adiciona validação explícita de `currency_original`, exige taxa igual a 1 quando a moeda original é USD, valida `employees.active` no escopo do tenant selecionado quando aplicável, verifica o manifesto de entrada antes do parsing usando os mesmos bytes verificados, calcula MET-10 uma única vez, oferece referência cambial independente opcional via CSV aprovado pelo operador e publicação atômica dos bundles por diretório de geração. As fórmulas de negócio permanecem em `formula_version=1.0-rc5`. Baselines globais/C01 e suíte foram reexecutados com RC13 e estão registrados nos artefatos deste pacote. A aprovação formal da release final permanece pendente; API/dashboards são consumidores futuros e não são declarados integrados.  
**Task:** [SUI-352](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-352)  
**Fonte da base tratada:** arquivos `R_Exportado/*.csv` fornecidos com a documentação de correção da SUI-351.

## 1. Regras comuns do contrato

- **Período:** usar o timestamp da requisição; padrão = último mês completo. A validação de exemplo deste contrato usa julho/2026, último mês completo presente em `ai_usage_logs.csv` e `ai_billing.csv` no pacote recebido. Julho/2026 é a baseline reproduzida, não necessariamente o período corrente de uma consulta futura. Datas obrigatórias ausentes ou malformadas em `ai_usage_logs.timestamp`, `ai_billing.billing_month` ou `security_events.timestamp` interrompem a execução antes da geração de saídas, para não excluir silenciosamente linhas de um período desconhecido.
- **Escopo:** restringir tenant/empresa e permissões no backend antes de agregar. Para cálculos cruzando fontes, manter o mesmo período e o mesmo tenant em numerador e denominador. Nunca unir ou somar dados de empresas distintas para responder uma consulta de tenant único. O agregado global mostrado para julho serve exclusivamente à reconciliação da baseline documental; resultados apresentados a um tenant devem ser calculados após filtrar `company_id` autorizado.
- **Granularidade de uso:** uma linha de `ai_usage_logs.csv` pode representar múltiplas chamadas. Somar `request_count`; não usar a contagem de linhas como quantidade de chamadas. `request_status` qualifica todas as chamadas representadas pela linha, conforme decisão D-06 do documento de requisitos. `usage_id`, `billing_id` e `event_id` são obrigatórios, não podem estar vazios e devem ser únicos; qualquer violação interrompe a execução antes da geração de evidências.
- **Dados ausentes:** distinguir nulo, zero válido, N/A e erro de cálculo. Nunca substituir ausência por zero ou por sentinela. Denominador zero resulta em N/A com motivo. `employee_id` ausente/em branco ou sem correspondência no cadastro `employees.csv` nos logs do período torna MET-02 N/A e falha na integridade; `request_count` inválido torna MET-09 N/A, sem status de reconciliação. O schema de entrada é validado antes de qualquer cálculo, incluindo todas as colunas obrigatórias por CSV. As referências `company_id` das fontes de uso, faturamento, orçamento, licenças, aprovações, departamentos, empregados e eventos devem existir em `companies.csv`; referências ausentes ou órfãs interrompem a execução antes de calcular ou escrever evidências. A reconciliação de moeda também exige cobertura numérica completa (sem nulos, textos inválidos ou infinitos) em todos os campos usados no cálculo. Os caminhos de saída são verificados antes da execução para evitar sobrescrever CSVs de entrada e arquivos não-CSV do pacote (código, documentação, testes, contrato, manifestos e logs); os arquivos são preparados temporariamente antes de publicar o conjunto de saídas.
- **Moeda canônica do produto:** USD. Todos os valores monetários analíticos, incluindo `ai_billing.total_cost_usd` e `ai_budgets.budget_amount`, são interpretados em USD. A reconciliação cambial exige `exchange_rate_to_usd > 0`; taxas nulas/negativas falham no gate mesmo quando a multiplicação fecha aritmeticamente. A ausência de uma coluna de moeda em `ai_budgets.csv` é limitação do esquema; o contrato aplica a decisão funcional de padronização em USD, sem converter novamente `budget_amount`.
- **Precisão:** calcular usando valores numéricos originais com precisão integral disponível; arredondar somente para exibição (moeda em duas casas, percentuais conforme padrão de interface). Os resultados de auditoria guardam precisão sem arredondamento.
- **Versionamento:** cada definição mantém `metric_id` e `formula_version=1.0-rc5` (as fórmulas de negócio não mudaram nesta RC13), com `specification_date=2026-10-09`. `effective_from` permanece nulo até aprovação final/liberação; portanto, o pacote não afirma vigência em produção. Mudança semântica/fórmula gera nova versão e preserva identificação histórica.
- **Exportação para planilhas:** por padrão, os CSVs preservam valores textuais literais, para manter a fidelidade de arquivos legíveis por máquina. Quando o destino for abertura manual em planilha, usar `--spreadsheet-safe-csv`: a exportação prefixa apóstrofo em células textuais com prefixo interpretável como fórmula. Esse modo altera apenas a representação exportada, não as fontes nem os valores usados nos cálculos; não usar a saída protegida como entrada canônica para outro processamento.
- **Fonte única das baselines:** as dez expectativas numéricas da baseline global de julho/2026 ficam no bloco `reference_baseline` do `contrato_metricas_mvp1_v1.0-rc13.json`; `validar_metricas_mvp1.py` carrega esse bloco em vez de manter valores de baseline duplicados no código.
- **Dimensões opcionais:** departamento, ferramenta, modelo e centro de custo somente quando houver coluna/relacionamento confiável. Não inferir uma dimensão ausente.
- **Status da evidência de referência (RC13):** o mapeamento de colunas, as fórmulas e os resultados de julho foram confrontados com os 17 CSVs originais. A execução RC13 terminou com código 0 e `baseline_status=PASS` para MET-01 a MET-10; C01 terminou com código 0 e integridade aprovada. As evidências globais/C01 e os logs deste pacote foram regenerados pelo código RC13 a partir dos mesmos bytes cujos hashes foram verificados. As métricas globais permanecem: MET-01 791.741 chamadas; MET-02 1.019/2.158 = 47,2196478%; MET-03 775,4439419 tokens/chamada; MET-04 95,1059753%; MET-05 USD 100.888,324; MET-06 USD 0,1274259183/chamada; MET-07 13,9863614%; MET-08 98,6764177% sem `model_id` (USD 99.552,984); MET-09 81.006 chamadas fora de política (10,2313762%); MET-10 4 eventos, 0,05052157 por 10.000 chamadas. C01 foi calculado isoladamente e não comparado à baseline global. A única limitação de qualidade observada é `cost_center` ausente em 34 linhas globais (USD 1.775,884; 1,7602%) e 6 linhas de C01 (USD 184,414; 1,1302%), documentada como incompletude do detalhamento por centro. A aprovação formal ainda está pendente; esta versão não declara integração à API/dashboards.

## 2. Contrato de cada métrica

### MET-01 — Chamadas de IA
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `SUM(ai_usage_logs.request_count)` dentro do período e tenant.
- **Unidade:** chamadas.
- **Fonte/colunas:** `ai_usage_logs.csv`: `timestamp`, `company_id`, `request_count`.
- **Granularidade:** linha agregada de log; `request_count` deve ser positivo e válido.
- **Ausência/limite:** `request_count` nulo/inválido/não finito é erro de qualidade, não zero; agregações que transbordem também resultam em N/A. Filtrar por `timestamp`; exibir período.
- **Exemplo julho/2026:** 791.741 chamadas. **Validação:** coincide com baseline documentada.

### MET-02 — Taxa de usuários ativos
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula adotada:** pares distintos `(company_id, employee_id)` com `employees.active=True` e pelo menos um log no período ÷ total de pares distintos `(company_id, employee_id)` com `employees.active=True` no mesmo escopo × 100. A chave composta evita colapsar IDs locais repetidos entre empresas.
- **Unidade:** percentual; exibir numerador, denominador, período e definição de elegibilidade.
- **Fonte/colunas:** `ai_usage_logs.csv` (`timestamp`, `company_id`, `employee_id`) e `employees.csv` (`employee_id`, `company_id`, `active`).
- **Granularidade:** pessoas distintas, não linhas ou chamadas. `usa_ia` não substitui o filtro por período.
- **Regra de negócio confirmada:** usar `employees.active` como fonte de verdade para a população ativa na base tratada. A flag é o snapshot disponível e define quais colaboradores entram no numerador e no denominador.
- **Limitação explícita:** como não há histórico de vigência/desligamento, o status significa “ativo conforme a tabela atual”, e não prova que a pessoa estava ativa em cada data histórica do log. A métrica histórica deve ser rotulada com essa semântica.
- **Exemplo julho/2026:** 1.019 colaboradores marcados `active=True` com pelo menos um log em julho ÷ 2.158 colaboradores `active=True` = 47,2196478%, exibido como 47,22%. Os 19 colaboradores inativos na tabela atual que têm logs em julho não entram no numerador. A implementação identifica uma pessoa pela chave composta `(company_id, employee_id)`, evitando misturar IDs locais de tenants diferentes.
- **Reconciliação:** a baseline documental original (1.038 / 2.158 = 48,10%) contava todos os usuários com logs, inclusive os 19 que hoje estão inativos. Para seguir a decisão de negócio de usar a flag `active`, o valor adotado passa a ser 1.019 / 2.158 = 47,22%; manter 48,10% apenas como referência histórica da definição anterior, não como valor oficial da MET-02.

### MET-03 — Tokens por chamada
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `(SUM(input_tokens) + SUM(output_tokens)) / SUM(request_count)`.
- **Unidade:** tokens/chamada.
- **Fonte/colunas:** `ai_usage_logs.csv`: `timestamp`, `company_id`, `request_count`, `input_tokens`, `output_tokens`.
- **Granularidade:** proporção entre somas; não calcular média simples das médias de cada linha.
- **Ausência/limite:** sem chamadas = N/A; qualquer valor ausente, não numérico, negativo ou não finito em `input_tokens` ou `output_tokens` gera resultado N/A com status `COBERTURA INCOMPLETA — TOKENS AUSENTES/INVÁLIDOS`, contagens de lacunas no detalhe e falha da checagem de cobertura. Não somar parcialmente os valores disponíveis nem tratar ausência como zero.
- **Exemplo julho/2026:** (316.507.198 tokens de entrada + 297.443.564 de saída) ÷ 791.741 chamadas = 775,4439419 tokens/chamada; arredondado = 775,44. **Validação:** coincide com baseline.

### MET-04 — Taxa de sucesso
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `SUM(request_count WHERE request_status='success') / SUM(request_count) * 100`.
- **Unidade:** percentual.
- **Fonte/colunas:** `ai_usage_logs.csv`: `timestamp`, `company_id`, `request_count`, `request_status`.
- **Granularidade:** chamadas ponderadas por `request_count`. IDs obrigatórios (`usage_id`, `billing_id`, `event_id`) são validados por presença e unicidade antes de calcular; identificador ausente/branco ou duplicado interrompe a execução.
- **Ausência/limite:** status desconhecido/nulo não pode ser tratado como sucesso; mostrar contagem por status e validar o catálogo aceito. Status nulo ou em branco deve aparecer no resumo como `status_ausente`, nunca desaparecer por agrupamento. Em julho há `success`, `error`, `timeout` e `rate_limited`.
- **Exemplo julho/2026:** 752.993 / 791.741 = 95,1059753%; arredondado = 95,11%. **Validação:** coincide com baseline.

### MET-05 — Custo total de IA
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `SUM(ai_billing.total_cost_usd)` no período e tenant autorizados.
- **Unidade:** USD.
- **Fonte/colunas:** `ai_billing.csv`: `billing_month`, `company_id`, `total_cost_usd`; para auditoria, `total_cost_original`, `currency_original`, `exchange_rate_to_usd`, `total_cost_usd`.
- **Granularidade:** registros de faturamento por período/centro/ferramenta/modelo conforme a linha. Não somar uma segunda vez custo do Gateway se já estiver incluído no faturamento.
- **Ausência/limite:** qualquer valor `total_cost_usd` ausente, não numérico ou não finito torna o agregado N/A e a checagem de cobertura falha; custo ausente não é zero e não é ignorado para produzir um total parcial. A documentação da base informa `total_cost` e `amount_normalized` em USD; no arquivo recebido, ambos coincidem com `total_cost_usd`.
- **Exemplo julho/2026:** US$ 100.888,324 antes de arredondamento; exibição em centavos = US$ 100.888,32. **Validação:** coincide com baseline documental.

### MET-06 — Custo por chamada
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** custo total reconciliado ÷ total de chamadas, no mesmo período e tenant.
- **Unidade:** USD/chamada.
- **Fontes/colunas:** `ai_billing.csv` (`billing_month`, `company_id`, `total_cost_usd`) + `ai_usage_logs.csv` (`timestamp`, `company_id`, `request_count`).
- **Granularidade:** dividir agregados comparáveis; não fazer média dos custos unitários de cada linha.
- **Ausência/limite:** denominador zero = N/A; se qualquer fonte obrigatória estiver ausente ou escopo/período diferir, sinalizar cobertura insuficiente.
- **Exemplo julho/2026:** US$ 100.888,324 ÷ 791.741 = US$ 0,1274259183/chamada; exibição = US$ 0,127426. **Validação:** coincide com baseline.

### MET-07 — Utilização do orçamento
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `SUM(total_cost_usd) / SUM(budget_amount) * 100`, mesmo mês e tenant; somar orçamento nos centros de custo do escopo antes da divisão.
- **Unidade:** percentual.
- **Fontes/colunas:** `ai_billing.csv` (`billing_month`, `company_id`, `cost_center`, `total_cost_usd`) + `ai_budgets.csv` (`company_id`, `cost_center`, `year`, `month`, `budget_amount`).
- **Granularidade:** custo e orçamento agregados sobre os mesmos tenant/período; verificar correspondência de centro de custo antes de detalhar por centro.
- **Ausência/limite:** orçamento ausente, inválido ou zero = N/A com status `N/A — ORÇAMENTO AUSENTE/INVÁLIDO/ZERO`, nunca `RECONCILIADO`. Custo total ausente/inválido = N/A com motivo próprio. Só marcar a métrica como reconciliada quando o custo e o denominador forem válidos e positivos. Antes da agregação, validar a chave natural única `(company_id, cost_center, year, month)`, ausência de componentes da chave, duplicidades e valores de orçamento negativos; qualquer violação impede calcular MET-07 e falha a checagem de integridade. Por decisão de negócio, `budget_amount` é tratado como USD para padronização do produto. A coluna `currency` não existe em `ai_budgets.csv`; essa ausência deve ser documentada no esquema ou contrato de dados, mas não bloqueia o cálculo conforme a convenção estabelecida. Na amostra de julho, 34 linhas de `ai_billing.csv` não têm `cost_center` e somam US$ 1.775,884 (1,76% do custo do mês). Os 155 pares empresa/centro de custo não nulos usados no faturamento têm correspondência no orçamento; o agregado global por tenant/mês é calculável, mas o detalhamento por centro deve sinalizar cobertura incompleta.
- **Exemplo julho/2026:** US$ 100.888,324 ÷ US$ 721.333,60 × 100 = 13,9863614%; exibição = 13,99%.
- **Estado:** **REGRA DE MOEDA CONFIRMADA: USD**. A falta de coluna de moeda continua registrada como limitação de esquema, não pendência da regra funcional.

### MET-08 — Composição do custo
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula principal:** para cada combinação de empresa + ferramenta + modelo, somar `total_cost_usd`; calcular a participação do grupo dividindo esse custo pelo custo total da mesma empresa e período × 100. Exibir valor USD e participação.
- **Componente adicional obrigatório:** custo sem `model_id` — `SUM(total_cost_usd WHERE model_id IS NULL)` e sua participação no custo total da mesma empresa/período.
- **Unidade:** USD e percentual do custo total da própria empresa.
- **Fonte/colunas:** `ai_billing.csv` (`billing_month`, `company_id`, `ai_tool_id`, `model_id`, `total_cost_usd`), `ai_tools.csv` (`ai_tool_id`, `tool_name`, `is_subscription`), `ai_models.csv` (`ai_tool_id`, `model_id`, `model_name`) e `ai_licenses.csv` (`company_id`, `employee_id`, `ai_tool_id`, `license_status`, `assigned_date`, `expiration_date`).
- **Granularidade/isolamento:** o arquivo de detalhe mantém `company_id` em cada linha e calcula a participação dentro da empresa correspondente; nunca agrega ferramentas/modelos entre empresas para obter participação de tenant. Grupos são formados apenas a partir de relações verificadas.
- **Ausência/limite:** não distribuir custo sem uma relação verificável. Custo com `model_id` ausente deve ser exibido como “não alocado por modelo”. Como `ai_tool_id` está preenchido nos registros observados, não rotular essa parcela como “sem ferramenta”. Custo de assinatura pode ser detalhado por usuário licenciado sem alterar o total faturado, conforme documento de requisitos.
- **Evidência resumida global, julho/2026:** US$ 99.552,984 não alocados por modelo ÷ US$ 100.888,324 = 98,6764177% (98,68%). Esse valor é o componente adicional de custo sem modelo, não substitui a distribuição completa por ferramenta/modelo.
- **Arquivo de composição:** `evidencias_metricas_jul2026_MET08_detalhe.csv`, com custo e participação de cada empresa/ferramenta/modelo. O teste confirma que os custos por empresa reconciliam com o faturamento e que as participações somam 100% por empresa (tolerância de 0,000001 p.p.).
- **Rateio de assinatura por usuário — somente detalhe:** para ferramentas com `is_subscription=true`, somar o custo faturado da combinação empresa+ferramenta no mês e dividir pelo número de colaboradores distintos elegíveis com licença para a mesma empresa+ferramenta. São elegíveis os registros com `license_status=Ativa`, `assigned_date` anterior ao primeiro dia do mês seguinte e `expiration_date` nula ou igual/posterior ao primeiro dia do mês selecionado. O vínculo deve ser validado pela chave composta `company_id + employee_id` contra `employees.csv`; IDs órfãos ou vinculados a outra empresa não podem receber rateio e provocam falha na checagem de integridade. Data legitimamente vazia pode seguir a regra de ausência documentada; data preenchida e não parseável em `assigned_date` ou `expiration_date` falha na integridade e bloqueia todo o rateio por usuário daquela execução, gerando saída individual vazia e status N/A no resumo, para não reduzir silenciosamente o denominador. Se qualquer valor de faturamento estiver ausente/inválido, o script não gera composição nem rateio parcial da MET-08; a comparação de totais registra a reconciliação como não comprovada sem lançar exceção, e os valores parciais não são reportados como custo total.
- **Arquivos do rateio e privacidade:** `evidencias_metricas_jul2026_MET08_assinatura_resumo.csv` apresenta custo de assinatura, contagem de licenciados e custo médio alocado por licenciado. O CSV por usuário contém custo individual e `employee_id` pseudônimo derivado, sem nomes; ele não é gerado por padrão e exige a opção explícita `--include-user-level-allocation`. Isso é pseudonimização, não anonimização irreversível: trate o CSV por usuário como dado restrito com possível reidentificação por associação, respeite o escopo de tenant e não o anexe a locais acessíveis publicamente ou além da equipe autorizada. O valor individual não deve ser somado novamente ao faturamento.
- **Limitação do rateio:** a base não oferece histórico de mudança de `license_status`. A condição de status `Ativa` combinada com a janela de datas é um proxy operacional para a validação de referência, não prova de elegibilidade histórica em cada dia do mês. Grupos de assinatura faturados sem nenhum licenciado elegível ficam como N/A e geram falha de validação; não são rateados artificialmente.

### MET-09 — Uso fora de política
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** soma de `request_count` em linhas sem autorização válida ÷ soma de `request_count` total × 100. Classificar uma linha como autorizada somente se existir registro para `company_id + ai_tool_id`, `approval_status='Aprovado'`, `approval_date <= timestamp` e departamento explicitamente listado em `allowed_departments` ou valor `TODOS OS DEPARTAMENTOS`. Essa regra foi aprovada para o MVP 1 em 09/10/2026.
- **Unidade:** percentual e número de chamadas.
- **Fontes/colunas:** `ai_usage_logs.csv` (`timestamp`, `company_id`, `department_id`, `ai_tool_id`, `request_count`) + `approved_ai_tools.csv` (`company_id`, `ai_tool_id`, `approval_status`, `approval_date`, `allowed_departments`) + `departments.csv` (`company_id`, `department_id`, `department_name`).
- **Granularidade:** ponderar por `request_count`; comparar nome de departamento normalizado na empresa correta.
- **Ausência/limite:** negar por padrão quando status/regra/departamento estiver ausente ou inconclusivo. O CSV de aprovações tem data de aprovação, mas não tem data final de vigência/histórico de alterações. Portanto, `approval_status` é interpretado como snapshot atualmente disponível, condicionado a `approval_date <= timestamp`; o cálculo é a regra operacional aprovada para o MVP, não uma reconstrução comprovada de todas as mudanças históricas. Ausência de registro, status, data ou permissão explícita nega autorização. Se `request_count` estiver ausente, inválido ou sem denominador positivo, MET-09 recebe resultado N/A e status não reconciliado; o detalhamento parcial de chamadas fora de política também é suprimido.
- **Exemplo julho/2026:** 60.830 chamadas sem status aprovado/data de aprovação válida + 20.176 chamadas com aprovação/data válidas, mas departamento ausente/não permitido = 81.006 chamadas fora de política; 81.006 ÷ 791.741 = 10,2313762%, arredondado = 10,23%. A regra reproduz exatamente o baseline documental.
- **Leitura do diagnóstico:** `sem registro de aprovação` é um subconjunto de `sem registro/status aprovado/data válida`, e não uma terceira categoria disjunta. Não somar esse número novamente ao subtotal de 60.830.

### MET-10 — Eventos de segurança por 10 mil chamadas
- **Versão da fórmula:** `1.0-rc5`. **Data da especificação:** 2026-10-09. **Vigência:** pendente de aprovação final/liberação (`effective_from=null`).
- **Fórmula:** `COUNT(DISTINCT security_events.event_id) / SUM(request_count) * 10000`.
- **Unidade:** eventos por 10.000 chamadas.
- **Fontes/colunas:** `security_events.csv` (`event_id`, `timestamp`, `company_id`) + `ai_usage_logs.csv` (`timestamp`, `company_id`, `request_count`).
- **Granularidade:** eventos distintos por período/tenant; chamadas agregadas no mesmo período/tenant.
- **Ausência/limite:** sem chamadas = N/A; deduplicar por `event_id`. Evento não é incidente; incidente só pode ser contado quando existir `incident_id`, coluna que não existe no `security_events.csv` entregue.
- **Exemplo julho/2026:** 4 eventos / 791.741 chamadas × 10.000 = 0,05052157 evento por 10.000 chamadas; arredondado = 0,0505. **Validação:** coincide com baseline documental; não corresponde à contagem de incidentes.

## 3. Resultado da reconciliação de julho/2026

| ID | Resultado reproduzido | Baseline documental | Resultado da checagem |
|---|---:|---:|---|
| MET-01 | 791.741 chamadas | 791.741 | Reconciliado |
| MET-02 | 1.019 / 2.158 = 47,22% | 1.038 / 2.158 = 48,10% (definição anterior) | Recalculado conforme decisão: somente `active=True` no numerador; 19 usuários atualmente inativos excluídos |
| MET-03 | 775,4439419 tokens/chamada | 775,44 | Reconciliado |
| MET-04 | 95,1059753% | 95,11% | Reconciliado |
| MET-05 | US$ 100.888,324 | US$ 100.888,32 | Reconciliado (valor de exibição em centavos) |
| MET-06 | US$ 0,1274259183/chamada | US$ 0,127426 | Reconciliado |
| MET-07 | 13,9863614% USD gasto / USD orçamento | 13,99% | Reconciliado conforme decisão de moeda canônica USD; `ai_budgets.csv` não registra moeda explicitamente |
| MET-08 | Distribuição completa em CSV por empresa/ferramenta/modelo; 98,6764177% sem model_id (US$ 99.552,984) | 98,68% sem model_id | Custos por empresa reconciliados; participações somam 100% por empresa |
| MET-09 | 81.006 chamadas / 10,2313762% | 81.006 / 10,23% | Reconciliado sob a regra de autorização aprovada |
| MET-10 | 4 eventos / 0,05052157 por 10 mil chamadas | 4 / 0,0505 | Reconciliado; eventos não são incidentes |

## 4. Checagens de integridade executadas

- Pacote contém 17 CSVs esperados.
- Identificadores de uso (`usage_id`), faturamento (`billing_id`) e eventos (`event_id`) não apresentaram duplicidades no arquivo recebido.
- Os campos de moeda corrente de `ai_billing.csv` são USD em todas as 7.025 linhas; `total_cost` e `amount_normalized` coincidem com `total_cost_usd`.
- A relação `total_cost_original × exchange_rate_to_usd = total_cost_usd` não mostrou diferenças acima de US$ 0,001; tarifas verificadas são 0,20 para BRL e 1,0 para USD.
- Todos os registros de faturamento e uso têm ferramenta/modelo correspondentes nas tabelas de referência quando essas chaves não são nulas; todos os department/company pairs de logs têm correspondência em `departments.csv`.
- `request_count` não tem nulos, zeros, negativos ou infinitos no pacote recebido; os status observados em julho foram `success`, `error`, `timeout` e `rate_limited`.
- Os campos numéricos usados nas métricas devem ser finitos. Valores explícitos `inf`/`-inf` interrompem a execução antes de gerar evidências; somas que transbordam o domínio finito geram N/A e falha de integridade, nunca um valor infinito publicado.
- As chaves únicas e compostas das tabelas de referência são verificadas antes de qualquer cálculo: `companies.company_id`, `employees.(company_id, employee_id)`, `approved_ai_tools.(company_id, ai_tool_id)`, `departments.(company_id, department_id)`, `ai_tools.ai_tool_id` e `ai_models.model_id`. Chaves incompletas ou duplicadas interrompem a execução.
- A coluna `employees.active` aceita somente `true`, `false`, `1` ou `0` (sem distinção de maiúsculas/minúsculas). Valores ausentes ou desconhecidos interrompem a execução em vez de serem interpretados silenciosamente como inativos.
- IDs usados em referências, filtros, sets e joins são normalizados uma única vez antes de todos esses usos: espaços externos são removidos e valores vazios passam a ausentes. Assim, validação e cálculos usam a mesma representação canônica.
- Para julho, os 155 pares empresa/centro de custo não nulos no faturamento têm correspondência em `ai_budgets.csv`; outros 34 registros de faturamento não têm `cost_center` (US$ 1.775,884), logo não são passíveis de detalhamento confiável por centro.
- Teste de escopo por tenant para `C01`: 9.557 linhas de log, 372.716 chamadas, 92 registros de faturamento, US$ 16.316,296 de custo e nenhum evento de segurança no mês. A execução isolada filtrou uso, faturamento, orçamento, empregados, aprovações, departamentos e licenças por `company_id=C01`; as checagens estruturais passaram. Esses valores não são a baseline global do documento e foram rotulados como cálculo sem baseline documental.
- MET-08: composição de custo gerada em 84 grupos empresa/ferramenta/modelo no conjunto global e 10 grupos para C01. Os custos detalhados reconciliaram com o faturamento por empresa e as participações fecharam em 100% por empresa. O rateio de assinaturas também foi gerado por empresa/ferramenta e por usuário elegível sem alterar o total faturado.
- O mês de julho existe nas fontes de uso, faturamento e orçamento para as 18 empresas. O agregado global desta validação é apenas a reprodução da baseline do projeto; a API não deve reutilizá-lo como resultado de uma consulta por empresa.

## 5. Registro de decisões e publicação

**Decisões funcionais confirmadas:**
- **D-02 / MET-02 — resolvida por decisão funcional:** `employees.active` é a fonte de verdade para determinar a população ativa da base entregue. Numerador: distinct employees ativos com logs no intervalo. Denominador: empregados com `active=True`. A falta de histórico permanece como limitação interpretativa, não impede usar a flag atual conforme instruído.
- **D-01 / MET-07 — resolvida por decisão funcional:** todos os valores monetários do contrato, inclusive `budget_amount`, são interpretados como USD. A ausência da coluna `currency` em `ai_budgets.csv` é uma limitação do esquema registrada, não uma dúvida sobre a convenção do produto.

**Decisão D-03 / MET-09 — resolvida em 09/10/2026:** solicitante aprovou a regra conservadora: registro por empresa+ferramenta, status `Aprovado`, data de aprovação anterior ou igual à chamada e departamento explicitamente permitido ou `TODOS OS DEPARTAMENTOS`. Falta de evidência nega autorização. A ausência de histórico de status permanece como limitação conhecida.

**Distribuição da entrega:** o artefato principal desta task é o pacote versionado de contrato, evidências e testes para anexação à SUI-352. Não declarar publicação no GitHub enquanto ela não ocorrer; o repositório citado no Apêndice A não ficou acessível pela conexão ativa. A integração às API e aos dashboards é consumo subsequente do contrato e pertence às tasks de implementação, a menos que o PO amplie explicitamente o escopo desta task.

## Histórico da versão 1.0-rc2 — 2026-10-14

- A reconciliação cambial rejeita `exchange_rate_to_usd <= 0` sem impor taxa igual a 1; taxas positivas como 0,2 continuam válidas.
- O rateio MET-08 diferencia datas em branco de datas preenchidas inválidas. Qualquer data de licença malformada bloqueia a alocação individual na execução; o resumo recebe estado N/A e a saída por usuário fica vazia.
- Removida a função de escrita individual não usada; a publicação segue o caminho comum `write_csv_bundle()` com staging/rollback.
- Testes da revisão: 92/92 unitários e 40/40 testes CLI de integração, executados em lotes para respeitar o limite do ambiente. Os resultados de baseline global/C01 já empacotados são evidências da execução anterior e não foram recalculados nesta sessão porque os 17 CSVs de origem não acompanham o ZIP.

## Histórico da versão 1.0-rc3 — 2026-10-14

- A decomposição da MET-09 agora reporta zero quando uma categoria não tem ocorrências, desde que a validação global de `request_count` esteja válida. Se o denominador estiver ausente/inválido, a decomposição continua suprimida e N/A.
- `reconcile_fx_data()` conta taxas nulas/negativas mesmo quando outra coluna cambial apresenta dados ausentes, para não ocultar problemas simultâneos no diagnóstico.
- Acrescentada a opção `--spreadsheet-safe-csv`, que neutraliza células de texto semelhantes a fórmulas em CSVs destinados à abertura manual em planilhas. O modo é opt-in para manter exportações canônicas literais por padrão.
- Testes executados nesta revisão: 94/94 unitários e 41/41 testes CLI, total de 135/135. Os testes cobrem diagnósticos vazios da MET-09, contagem cambial sob cobertura incompleta e neutralização de texto de catálogo em modo seguro.
- A evidência C01 pré-existente tinha `NaN` numa categoria vazia da MET-09. O campo de diagnóstico foi corrigido para zero conforme a partição registrada (0 + 10.981 = 10.981), sem alterar o resultado da métrica; isso não substitui a reexecução com os 17 CSVs originais.
- As baselines global/C01 continuam identificadas como evidência de execução anterior, não como recalculadas pela RC3. O anexo `base_tratada_maestro_corrigida.zip` está listado na SUI-351, mas o ambiente não conseguiu baixá-lo para esta execução.

## Histórico da versão 1.0-rc4 — 2026-10-14

- O diagnóstico MET-09 identifica explicitamente `sem registro de aprovação` como subconjunto de `sem registro/status aprovado/data válida`, orientando que não seja somado de novo ao subtotal. Foi acrescentado teste CLI de regressão para essa semântica.
- O README reforça que `--spreadsheet-safe-csv` deve ser usado quando os CSVs serão abertos manualmente em planilhas; a exportação padrão continua literal para consumidores máquina a máquina.
- As evidências global/C01 receberam apenas um esclarecimento textual no diagnóstico MET-09; valores métricos e números de baseline não foram recalculados nem alterados.
- A suíte completa passou nesta RC: 94/94 testes unitários e 41/41 testes de integração CLI (135/135). Os dados originais da SUI-351 não puderam ser recuperados neste ambiente: `api.media.atlassian.com` não resolve DNS. A reexecução de baselines global/C01 permanece pendente de acesso à base.

## Histórico da versão 1.0-rc5 — validação real em 14/10/2026

Este registro documenta a execução RC5 sobre a base original e permanece como histórico. A limitação de não executar a base com a versão corrente, mencionada em revisões anteriores, foi resolvida na validação RC7 descrita na seção seguinte.

- A base `base_tratada_maestro_corrigida.zip` foi fornecida e extraída; o SHA-256 do ZIP confere com o manifesto de entrada (`62b7180694ac703adaa9941d83d8e17d4bbece33470a88b5ca9637ce495c0a12`) e os hashes dos 17 CSVs também conferem.
- A execução global de julho/2026 terminou com código 0; todas as dez baselines documentais reconciliaram e o gate global apresentou `PASS`.
- A execução isolada de C01 terminou com código 0; as checagens de integridade passaram. Os resultados C01 são calculados para o tenant e não são comparados contra as baselines globais.
- Evidências global/C01 e os arquivos complementares MET-08 foram regenerados com a RC5; os logs de execução foram incluídos no pacote. O manifesto SHA-256 da RC5 cobria 20 artefatos, excluindo o próprio manifesto e o ZIP contêiner; o manifesto de entrega RC9 é regenerado para corresponder exatamente aos arquivos finais deste pacote.
- Suíte reexecutada: 94/94 testes unitários e 41/41 testes CLI, 135/135 aprovados.
- Avisos conhecidos: 34 linhas globais sem `cost_center` (USD 1.775,884; 1,7602% do custo global) e 6 linhas C01 sem `cost_center` (USD 184,414; 1,1302% do custo C01). Isso impede detalhamento completo por centro, não a reconciliação global do custo.
- A aprovação formal e a anexação destes novos artefatos à SUI-352 permanecem pendentes; `effective_from` continua nulo até a liberação final.
- Após o code review da RC5, sem alteração das fórmulas ou dos resultados de julho: baselines globais passaram a ser carregadas do bloco `reference_baseline` do contrato JSON; a saída restrita MET-08 passou a emitir pseudônimo `emp_<SHA-256>` escopado por tenant em vez do `employee_id` de origem. A suíte RC5 tinha 96 testes unitários e 42 testes CLI (138/138). A RC7 substitui o SHA-256 sem chave por HMAC com segredo externo e acrescenta validações independentes da baseline.

## Histórico da versão 1.0-rc7 — hardening pós-code-review

- O gate da baseline global agora compara cada resultado numérico diretamente com a expectativa no contrato JSON e valida componentes de referência quando definidos. MET-02 compara taxa, numerador e denominador; status favorável sem correspondência numérica não aprova a baseline.
- A saída restrita MET-08 usa HMAC-SHA-256 com chave externa via `MAESTRO_PSEUDONYMIZATION_KEY` (mínimo 32 bytes). Sem chave válida, a opção de saída individual falha antes de carregar/processar dados; a execução agregada padrão não precisa da chave, pois não exporta os IDs individuais. O payload usa codificação JSON de chave composta para evitar ambiguidades de delimitador.
- A CLI bloqueia caminhos que colidam com o código, o contrato e os manifestos de entrada/saída essenciais do pacote.
- O bloco complementar da MET-08 referencia `#/reference_baseline/metrics/MET-08`; os valores numéricos não são duplicados nesse bloco.
- A versão do pacote/candidata foi elevada para `1.0-rc7` para distinguir o hardening técnico do RC5 já distribuído; `formula_version=1.0-rc5` permanece porque as fórmulas de negócio não mudaram.
- Validação real: o ZIP original da SUI-351 e os 17 CSVs passaram pela conferência SHA-256. A execução global de julho retornou código 0 e `baseline_status=PASS`; C01 retornou código 0 e passou nas checagens de integridade. Veja `resultado_execucao.txt`, `resultado_escopo_C01.txt`, `resultado_testes.txt` e `resultado_testes_integracao.txt`.

## 6. Definition of Done — situação evidenciada

- [x] MET-01 a MET-10 possuem fórmula, unidade, fonte/colunas, granularidade, período e limites documentados nesta versão candidata.
- [x] Dado ausente é distinguido de zero válido, com N/A para denominador zero.
- [x] As fórmulas foram comparadas com o esquema real dos CSVs entregues; as chaves usadas nos joins foram verificadas.
- [x] Decisões provisórias foram marcadas como provisórias.
- [x] Há um exemplo reproduzível por métrica para julho/2026, com valores intermediários e resultado comparado com o baseline.
- [x] Decisão de negócio para MET-02 aplicada: usar `employees.active=True` para numerador e denominador; resultado de julho recalculado para 47,22%.
- [x] Decisão de negócio para MET-07 aplicada: considerar `budget_amount` em USD; resultado de julho mantido em 13,99%, com ausência da coluna de moeda registrada como limitação de esquema.
- [x] Regra temporal/operacional da MET-09 aprovada pelo solicitante e documentada; 11 testes unitários da regra passaram.
- [x] MET-08 detalhada por empresa/ferramenta/modelo, com custo reconciliado por empresa e participações somando 100% dentro da empresa.
- [x] Rateio informativo do custo de assinatura por usuário licenciado definido e reproduzido; rateio não altera total faturado e usa proxy documentado de elegibilidade.
- [x] Cada métrica possui `formula_version`, data da especificação e estado de vigência explícito no contrato JSON; nenhuma métrica é declarada ativa em produção nesta release candidate.
- [x] Após os ajustes de RC7, 146 testes passaram: 77 de fórmulas/qualidade de entrada, 13 de MET-08, 11 de MET-09 e 45 de integração CLI (histórico RC7). Na RC9, testes unitários cobrem tamanho esperado de lotes e validação do resultado unitário; testes CLI cobrem defeitos numéricos fora do período/tenant sem bloquear consultas válidas dentro do escopo. As regressões cobrem comparação independente das baselines/componentes, HMAC com segredo externo e proteção contra sobrescrita de arquivos não-CSV do pacote. Novos testes garantem rejeição de taxa cambial zero/negativa, preservam taxa positiva subunitária e bloqueiam rateio por usuário quando datas preenchidas de licença são malformadas. Novas regressões cobrem IDs de empregado sem cadastro ou duplicado, domínio booleano inválido, normalização de IDs, empresa órfã, ausência em campos cambiais, infinito numérico, overflow de agregação, caminhos inválidos e divergência de baseline global.
- [x] Reexecutar as baselines global e C01 com o código RC9 e os 17 CSVs originais da SUI-351; o ZIP de origem e os 17 CSVs passaram na validação SHA-256; evidências e logs RC9 foram regenerados.
- [ ] Anexar o pacote RC9 e o contrato RC9 à SUI-352; concluir a revisão/aprovação formal da release final.

## 7. Registro de decisões

- **D-01 — Moeda-base do orçamento:** resolvida em 09/10/2026. O PO/solicitante confirmou padronização dos valores monetários em USD; tratar `budget_amount` como USD. Não fazer conversão adicional. Como melhoria futura de rastreabilidade, formalizar `currency=USD` no dicionário de dados ou schema, sem bloquear o contrato atual.
- **D-02 — População ativa:** resolvida em 09/10/2026. Usar a coluna `employees.active` da base corrigida; incluir somente `active=True` no numerador e no denominador. Limitação: a flag disponível não traz histórico de status.
- **D-03 — Uso fora de política:** resolvida em 09/10/2026. Só considerar autorizado quando existir correspondência empresa+ferramenta, status `Aprovado`, `approval_date <= timestamp` e departamento explicitamente permitido ou `TODOS OS DEPARTAMENTOS`. Ausência de qualquer condição nega autorização. O status é snapshot sem histórico de mudanças.

## 8. Artefatos e execução

- `CONTRATO_METRICAS_MVP1_v1.0-rc13.md`: contrato detalhado, fórmulas e decisões da release candidate atual.
- `evidencias_metricas_jul2026.csv`: resultados de julho, fórmulas, baseline e status por métrica; a linha MET-08 quantifica a parcela não alocada por modelo.
- `contrato_metricas_mvp1_v1.0-rc13.json`: contrato legível por máquina para consumidores e validações.
- `validar_metricas_mvp1.py`: rotina reproduzível que lê os 17 CSVs, recalcula os dez indicadores, confere relações e gera evidência CSV. Timestamps obrigatórios ausentes/malformados interrompem a execução; existe validação opcional do manifesto de entrada por `--source-manifest`. Dependência: pandas.
- `test_metric_calculations.py`: 95 testes de fórmulas, qualidade de entrada e consolidação de logs de lote, incluindo IDs/referências, cobertura de moeda, schema, tokens ausentes/inválidos, denominador zero, orçamento inválido, manifesto, caminhos de saída e saída restrita antiga.
- `test_regras_met09.py`: 11 testes unitários da regra de autorização aprovada; a mesma função é chamada pelo processamento principal. O status MET-09 depende de denominador e chamadas fora de política válidos.
- `test_met08_composicao.py`: 13 testes de composição, reconciliação, isolamento por empresa, elegibilidade e vínculo das licenças ao cadastro de empregados.
- `run_all_cli_batches.py`: executor que divide os testes de integração CLI em lotes de até cinco e consolida o log de resultados.
- `batch_log_utils.py`: parser e consolidador idempotente dos resultados de lote; um único resultado válido mais recente por lote entra na contagem agregada e lacunas impedem declarar a suíte completa.
- `test_cli_integration.py`: 56 testes de ponta a ponta com fixture sintética dos 17 CSVs, incluindo ausência/duplicidade de IDs, empregado sem cadastro ou duplicado, `active` inválido, normalização de IDs com espaços, empresa órfã, campo cambial ausente, taxa cambial zero/negativa, `inf`, overflow de agregação, caminhos de saída inválidos, baseline divergente, `request_count` inválido e bloqueio do CSV restrito para datas de licença malformadas.
- `README.md`: comandos de execução e interpretação dos resultados.
- `run_all_cli_batches.py`: executor de integração CLI idempotente em lotes. A RC13 tem 56 testes CLI em 12 lotes; pode-se reexecutar um lote sem duplicar a contagem, e o executor não declara a suíte completa enquanto houver lote ausente.
- `evidencias_metricas_jul2026.csv.bundle.json` e `evidencias_metricas_jul2026_C01.csv.bundle.json`: manifestos de commit dos bundles global/C01, com caminhos relativos, SHA-256 e tamanhos dos CSVs. Verificar os marcadores e os hashes antes de consumir as saídas; eles detectam conjuntos ausentes/mistos, mas não tornam a troca de vários arquivos uma única transação atômica.
- `MANIFEST_ENTRADA_SHA256.txt`: hashes do ZIP de origem (registrado no cabeçalho) e de cada um dos 17 CSVs usados para as evidências.
- `MANIFEST_SHA256.txt`: hashes dos arquivos de entrega para detectar alterações posteriores.

Comando global: `python validar_metricas_mvp1.py /caminho/para/R_Exportado --month 2026-07 --source-manifest MANIFEST_ENTRADA_SHA256.txt --output evidencias_metricas_jul2026.csv`. O script gera por padrão os CSVs agregados `*_MET08_detalhe.csv` e `*_MET08_assinatura_resumo.csv`. A saída individual `*_MET08_assinatura_por_usuario.csv` só é produzida com `--include-user-level-allocation` explicitamente informado e permanece restrita.

Para CSVs que serão abertos manualmente em planilhas, acrescente `--spreadsheet-safe-csv`; essa opção neutraliza texto semelhante a fórmula somente na exportação. Não habilite essa opção em arquivos que serão reimportados como dados canônicos.

Comando para o tenant C01: `python validar_metricas_mvp1.py /caminho/para/R_Exportado --month 2026-07 --company C01 --source-manifest MANIFEST_ENTRADA_SHA256.txt --output evidencias_metricas_jul2026_C01.csv`; todos os CSVs complementares MET-08 também são filtrados para C01. Para o escopo global de julho/2026, divergência em qualquer baseline documentada resulta em código 1 e aparece numa seção separada de validação da baseline.


## Histórico da versão 1.0-rc8 — 14/10/2026

- **Escopo de validação:** as verificações de catálogo de `request_status` são aplicadas ao período/tenant consultado; domínios de aprovação/licença, allowlists de departamento e diagnóstico de datas opcionais são aplicados ao tenant selecionado. A validação estrutural continua global: schema, unicidade de chaves/IDs, referências de empresa e timestamps obrigatórios permanecem gates fail-fast para evitar esconder registros ou relações inválidas na base de origem.
- **Executor de testes idempotente:** cada registro de lote leva seu identificador, e a agregação usa o resultado válido mais recente de cada lote. Um lote repetido não duplica contagem; um log incompleto/tornado inválido ou lote ausente impede declarar a suíte completa.
- **HMAC operacional:** a chave de `MAESTRO_PSEUDONYMIZATION_KEY` deve ser gerada com fonte criptograficamente segura e guardada em gerenciador de segredos/configuração protegida. Não registrar nem anexar o valor ao pacote. Rotacionar a chave muda os pseudônimos; a rotação deve ser planejada com os consumidores autorizados.
- **Publicação de artefatos:** `write_csv_bundle()` prepara os CSVs, publica com rollback de melhor esforço e só depois troca atomicamente um manifesto de commit JSON com caminho relativo, tamanho e SHA-256 de cada saída. Os CSVs individuais não são uma transação atômica, portanto consumidores devem verificar o manifesto e rejeitar conjuntos sem marcador ou cujos hashes não coincidam; diretório exclusivo por execução segue recomendado.
- **Testes RC8:** 104 testes unitários e 46 testes CLI; a execução completa conta apenas o resultado mais recente de cada lote e verifica a ausência de lacunas.
- As fórmulas e `formula_version=1.0-rc5` não mudam; RC8 identifica o pacote, não uma alteração semântica de métrica. `effective_from=null` permanece até aprovação final.


- [x] RC11: `currency_original` exigida no schema, validação de formato e taxa unitária para USD original; escopo `employees.active` consistente com consulta por tenant.
- [x] RC11: manifesto de entrada validado antes do parsing, com DataFrames construídos dos mesmos bytes verificados; MET-10 calcula taxa uma única vez.
- [x] RC11: verificador executável de bundle comprova status, caminhos únicos, contenção de raiz, alvos regulares, tamanho e SHA-256 das saídas; raízes externas exigem autorização explícita.
- [x] RC12: referência cambial independente opcional via CSV com SHA-256 e publicação atômica por diretório de geração; testes para divergência de taxa e falha/commit da geração.
- [x] RC13: validação real global e C01 reexecutada a partir dos 17 CSVs com hashes conferidos; global `baseline_status=PASS`, C01 integridade aprovada; suíte limpa 119 unitários + 56 CLI = 175/175.

## Histórico da versão 1.0-rc9 — 14/10/2026

- **Gates numéricos por escopo:** a validação de `request_count`, infinitos numéricos e reconciliação cambial utiliza as linhas do período/tenant selecionado. Validar a base completa ainda exige schema, unicidade de IDs/chaves, referências de empresa e timestamps obrigatórios globais; esses gates não foram enfraquecidos.
- **Regressão realista de escopo:** novo teste CLI insere `request_count=inf` em agosto/C02 e taxa cambial zero em janeiro/C02 e confirma que uma consulta julho/C01 válida continua aprovada. Os gates para dados inválidos dentro do escopo continuam falhando.
- **Consolidador de testes:** a suíte não é marcada completa sem todos os lotes com a quantidade esperada e uma execução unitária atual, associada ao fingerprint dos arquivos de código/teste/contrato. A saída CSV inclui um manifesto de commit JSON com hashes verificados. Alterar o código ou contrato inicia novo log; a reexecução de lote preserva resultados dos demais lotes e invalida resumos agregados antigos.
- **Publicação de saída:** os CSVs são preparados em staging e acompanhados por um manifesto JSON de commit publicado atomicamente por último. O manifesto lista hashes e tamanhos para que consumidores detectem saída parcial/mista após interrupção; o rollback continua de melhor esforço. Diretório exclusivo por execução permanece recomendado.
- **Testes RC9:** 107/107 testes unitários + 47/47 testes CLI de integração = 154/154 aprovados.
- **Validação real:** base ZIP original e os 17 CSVs passaram em SHA-256; global julho/2026 terminou com código 0 e `baseline_status=PASS`; C01 terminou com código 0 e integridade aprovada.
- As fórmulas de negócio não mudaram (`formula_version=1.0-rc5`); `effective_from=null` permanece até a aprovação final. A limitação de `cost_center` permanece conhecida, e o diff Git remoto contra a branch-base continua não fornecido.




## RC11 — escopo de rótulos e contenção do manifesto de bundle

- Em uma consulta com `--company`, a validação de `departments.csv.department_name` aplica-se somente aos departamentos da empresa consultada. Em uma execução global, todos os departamentos são validados. Os catálogos compartilhados `ai_tools.csv` e `ai_models.csv` continuam sujeitos ao gate global.
- `--verify-bundle-manifest` confina caminhos resolvidos ao diretório do manifesto por padrão, rejeitando `../` que escape da raiz e symlinks cujo destino fique fora dela. Se a geração tiver CSVs em outros diretórios, o operador deve autorizar cada raiz adicional explicitamente com `--verify-bundle-allowed-root DIR` (flag repetível). O alvo deve ser arquivo regular e o tamanho/hash devem corresponder; caminhos com NUL e coleções de papéis malformadas são rejeitados de modo controlado. A opção adicional não deve ser usada com raízes não confiáveis.
- Regressões RC11 verificam: departamento inválido em C02 não bloqueia C01, execução global continua falhando; traversal e symlink externos são rejeitados; saída em uma raiz externa passa somente quando essa raiz é explicitamente autorizada.
- A versão candidata é `1.0-rc11`; `formula_version=1.0-rc5` permanece porque as fórmulas de negócio não mudaram. A validação real RC11 terminou com código 0 global e C01; a suíte passou 167/167.
## Histórico da versão 1.0-rc10 — 14/10/2026

- `ai_billing.csv.currency_original` é obrigatória. No domínio MVP1 configurado no contrato JSON, somente `BRL` e `USD` são aceitos; códigos vazios, malformados ou desconhecidos são rejeitados. Para `USD` de origem, `exchange_rate_to_usd` deve ser 1 dentro da tolerância de 1e-12. Para `BRL`, o gate verifica taxa positiva e consistência aritmética, mas não consulta uma fonte cambial externa.
- A validação do domínio `employees.active` respeita o escopo da MET-02: global em consultas globais e limitada ao tenant selecionado em `--company`. Integridade estrutural de schema, IDs/chaves e referências continua global.
- Quando `--source-manifest` é informado, o programa carrega os 17 CSVs como bytes, verifica SHA-256 antes de analisar cabeçalhos/linhas e constrói os DataFrames a partir desses mesmos bytes, evitando divergência entre a versão hashada e a versão processada.
- MET-10 calcula a taxa de eventos uma única vez e reutiliza o valor no resultado e no status.
- Os bundles de evidências usam manifesto de commit schema 2, com `expected_output_count`, papéis únicos e SHA-256/tamanho por saída. O verificador exige os três papéis agregados, o CSV principal e a contagem correta; rejeita lista incompleta, papel ausente/duplicado, arquivo ausente ou alterado. Consumidores automatizados devem validar o manifesto antes de consumir os CSVs.
- **Validação real RC10:** SHA-256 do ZIP de origem `62b7180694ac703adaa9941d83d8e17d4bbece33470a88b5ca9637ce495c0a12`; 17/17 hashes CSV válidos. Execução global de julho/2026 com código 0 e dez baselines `PASS`; C01 com código 0 e integridade aprovada. Suíte: 111 testes unitários + 51 testes CLI = 162/162, sem falhas ou erros; manifestos de bundle global e C01 verificados.
- **Avisos de qualidade mantidos:** 34 linhas globais sem `cost_center` (USD 1.775,884; 1,7602%) e seis linhas de C01 (USD 184,414; 1,1302%). Os agregados reconciliam, mas o detalhamento por centro de custo permanece incompleto.
- A publicação multi-arquivo não é uma transação atômica do filesystem; staging, rollback de melhor esforço e marcador de commit permitem detectar saídas incompletas/mistas. Diretório exclusivo por execução continua recomendado.
- As fórmulas de negócio não mudaram (`formula_version=1.0-rc5`). `effective_from=null` permanece até aprovação final. A aprovação formal, a anexação na SUI-352 e a comparação com diff Git real contra a branch-base continuam pendentes; não se declara integração efetiva com API/dashboards.


## Comportamento de segurança da RC11

A validação de `departments.csv.department_name` acompanha o escopo: `--company C01` valida os departamentos de C01; a execução global valida todos. Os catálogos compartilhados de ferramentas e modelos permanecem globais. Testes demonstram que departamento inválido em C02 não bloqueia C01 e continua bloqueando a execução global. Isso não flexibiliza validações estruturais de chaves, referências de empresa e timestamps obrigatórios.

O comando `python validar_metricas_mvp1.py --verify-bundle-manifest evidencias_metricas_jul2026.csv.bundle.json` só lê arquivos resolvidos dentro da pasta do manifesto por padrão. Para saídas legitimamente localizadas em outras pastas, cada raiz adicional precisa ser autorizada explicitamente, por exemplo `--verify-bundle-allowed-root /caminho/da/pasta`. O verificador rejeita traversal de caminho, symlinks que escapem das raízes, alvos que não sejam arquivos regulares e divergências de tamanho/SHA-256. Autorize apenas diretórios confiáveis.


## RC12 — referência cambial opcional e publicação atômica por geração

- `--fx-reference <CSV>` oferece uma validação cambial independente opcional sem escolher ou autenticar um provedor pelo produto. O arquivo de referência deve conter `period` (YYYY-MM), `currency`, `exchange_rate_to_usd`, `rate_date` (YYYY-MM-DD) e `source`; cada chave período+moeda deve ser única e cobrir todas as combinações usadas na consulta. Taxas devem ser positivas e finitas, códigos devem pertencer ao domínio de moedas do contrato e a tolerância absoluta padrão é `1e-6`, ajustável por `--fx-reference-tolerance`. A validação registra o SHA-256 do arquivo de referência. Sem essa opção, a saída indica claramente que foi verificada consistência aritmética, não a procedência independente da taxa. O arquivo é fornecido pelo operador; a ferramenta não autentica a fonte nem acessa a internet.
- `--bundle-generation-root <DIR>` prepara todos os CSVs e o manifesto em um diretório staging oculto e exclusivo no mesmo filesystem, verifica o bundle completo e só então renomeia o diretório para `generation-<UTC>-<id>`. O rename do diretório é o ponto atômico de visibilidade; consumidores devem escolher uma geração publicada, verificar o manifesto de commit e só então ler os CSVs. Com esse modo, `--output` e `--met08-output` devem ser apenas nomes de arquivo CSV, não caminhos. A saída legada em caminhos fixos continua disponível, mas substituições individuais de CSV não são uma transação multi-arquivo; consumidores devem verificar o manifesto.
- Falhas antes da publicação removem o diretório staging quando o processo termina normalmente por exceção; interrupção abrupta pode deixar diretório `.maestro-staging-*`, que não é publicado e deve ser removido por manutenção. Apenas diretórios finais `generation-*` com manifesto válido podem ser consumidos.
- **Validação independente cambial:** ainda depende de uma referência local selecionada e aprovada pelo responsável de negócio. Não foi adicionada uma fonte cambial externa por padrão porque a task não determina provedor, convenção de cotação ou política de data.
- As fórmulas continuam `formula_version=1.0-rc5`; a mudança é de validação/auditoria e de publicação de evidências, não semântica das métricas.


## RC13 — validação temporal da referência cambial

- A referência cambial opcional exige que `rate_date` seja uma data válida `YYYY-MM-DD` pertencente ao mesmo mês-calendário informado em `period` (`YYYY-MM`). Referências com datas em meses anteriores ou futuros são rejeitadas, mesmo quando a taxa numérica coincide com a taxa utilizada no faturamento.
- A política é deliberadamente estrita e local ao contrato da referência fornecida pelo operador; não declara que a fonte é oficial nem substitui a aprovação do provedor. Uma convenção diferente (por exemplo, fechamento de mês anterior) exige decisão de negócio explícita e nova alteração de contrato.
- README, JSON, runner e testes foram sincronizados: 119 testes unitários + 56 testes CLI = 175/175; os 56 testes CLI são executados em 12 lotes (11 lotes de cinco e um lote final de um).
- A RC13 não altera `formula_version=1.0-rc5` nem as fórmulas das métricas.


### RC13 — resultado atual e convenção temporal de referência

- **Suíte atual:** 119 testes unitários e 56 testes CLI, total de 175/175 aprovados. `test_metric_calculations.py` contém 95 testes; a suíte CLI usa 12 lotes de até cinco testes. A consistência dessas contagens entre runner, README e contrato é verificada por teste automatizado.
- **Regra temporal de `--fx-reference`:** `rate_date` deve ser uma data válida `YYYY-MM-DD` pertencente ao mesmo mês-calendário de `period` (`YYYY-MM`). Datas anteriores ou posteriores ao mês declarado são rejeitadas mesmo que o valor da taxa coincida. Uma convenção alternativa de fixing exige decisão explícita do negócio e alteração futura do contrato.
- **Versão de fórmula:** as fórmulas mantêm `formula_version=1.0-rc5`; RC13 acrescenta validação da referência e sincronização documental, sem mudança semântica das métricas.
- **Validação de dados originais:** ZIP e 17 CSVs conferem com `MANIFEST_ENTRADA_SHA256.txt`; global julho/2026 concluiu com `baseline_status=PASS` e código 0; C01 concluiu com integridade aprovada e código 0.
