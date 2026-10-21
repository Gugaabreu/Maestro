# Modelo de otimização: realocação de licenças de IA

## 1. Problema decisório

O MAESTRO consolida eventos de uso, licenças e decisões de governança. A pergunta
operacional simulada é: **como realocar os assentos de ferramentas de IA por
assinatura já disponíveis para colaboradores elegíveis, priorizando a demanda
histórica bem-sucedida?**

O modelo não compra nem cancela contratos. Ele produz uma proposta de alocação
para revisão humana, por empresa, sem compartilhar capacidade ou dados entre
empresas.

## 2. Dados, recorte e rastreabilidade

| Item | Regra aplicada |
| --- | --- |
| Fonte | `backend/R_Exportado/ai_usage_logs.csv`, `ai_licenses.csv`, `ai_tools.csv`, `approved_ai_tools.csv`, `employees.csv` e `departments.csv`. |
| Data de corte | 31/07/2026, maior timestamp disponível na tabela de uso. |
| Janela de demanda | Último mês completo: 01/06/2026 a 30/06/2026. |
| Ferramentas elegíveis | `licensing_type = POR USUARIO (ASSINATURA)`; o campo derivado `is_subscription` não é usado como fonte de verdade. |
| Colaborador elegível | Colaborador ativo, com uso bem-sucedido no período e departamento permitido pela aprovação vigente. |
| Capacidade base | Número de licenças com status `Ativa` e expiração nula ou posterior/igual à data de corte, por empresa e ferramenta. |
| Benefício | Soma de `request_count` com `request_status = success`. É proxy de demanda observada, não indicador de produtividade individual. |

Ferramentas bloqueadas, em avaliação, fora do departamento autorizado ou sem assento
ativo elegível não entram no espaço de decisão. Assim, governança e isolamento
multiempresa são restrições do modelo, não filtros de apresentação.

## 3. Formulação matemática

Para cada empresa, sejam:

- \(E\): conjunto de colaboradores elegíveis;
- \(T\): conjunto de ferramentas por assinatura aprovadas;
- \(p_{e,t}\): requisições bem-sucedidas observadas para o colaborador \(e\) na ferramenta \(t\), no período;
- \(C_t\): quantidade de assentos disponíveis da ferramenta \(t\), no cenário;
- \(x_{e,t}\in\{0,1\}\): 1 se um assento de \(t\) é recomendado ao colaborador \(e\); 0 caso contrário.

### Função objetivo

Maximizar a demanda histórica bem-sucedida coberta pela alocação:

\[
\max Z = \sum_{e\in E}\sum_{t\in T} p_{e,t}x_{e,t}
\]

### Restrições

**No máximo uma licença simulada por colaborador** (parâmetro de política desta
simulação, explicitado para evitar sobreposição de ferramentas):

\[
\sum_{t\in T}x_{e,t}\leq1, \quad \forall e\in E
\]

**Capacidade por ferramenta:**

\[
\sum_{e\in E}x_{e,t}\leq C_t, \quad \forall t\in T
\]

**Elegibilidade e integridade:** variáveis só são criadas para combinações de
empresa, colaborador e ferramenta que atendem simultaneamente às regras de
atividade, aprovação e departamento. Portanto, uma combinação proibida não
pode ser selecionada pelo solver.

O problema é uma Programação Linear Inteira Mista binária (MILP), resolvida pelo
`scipy.optimize.milp` com HiGHS. Cada empresa é resolvida separadamente.

## 4. Implementação computacional

O script [`otimizacao_licencas.py`](../../../../scripts/pesquisa-operacional/otimizacao_licencas.py):

1. lê os CSVs tratados sem modificar sua origem;
2. determina a data de corte e a janela histórica;
3. calcula capacidade válida e candidatos elegíveis;
4. monta a matriz de restrições binárias por empresa;
5. resolve cada cenário pelo solver HiGHS;
6. grava resumo, diagnóstico de elegibilidade, alocações recomendadas e metadados
   de execução em CSV/JSON.

Essa implementação é determinística para a mesma base e mesmas regras. As saídas
não expõem prompt, conteúdo de IA ou identificadores pessoais além dos IDs
sintéticos já existentes na base de origem.

## 5. Cenários simulados

| Cenário | Capacidade | Finalidade |
| --- | --- | --- |
| Alocação atual observada | Licenças ativas e válidas tal como registradas | Referência descritiva; não passa pelo solver. |
| Otimização base | 100% dos assentos válidos por ferramenta | Realocação com o portfólio atual. |
| Redução de 20% | 80% de cada capacidade, arredondada para baixo | Teste de contenção de assentos. |
| Expansão de 20% | 120% de cada capacidade, arredondada para cima | Teste de ganho marginal por ampliação de capacidade. |

Os cenários não afirmam que há orçamento, disponibilidade de fornecedor ou
autorização para variar assentos. Eles isolam o efeito operacional da capacidade
para discussão de planejamento.

## 6. Resultados da execução

| Cenário | Assentos disponíveis | Assentos atribuídos a candidatos elegíveis | Demanda potencial coberta (requisições de sucesso) |
| --- | ---: | ---: | ---: |
| Alocação atual observada | 3.181 | 880 | 156.685 |
| Otimização base | 3.113 | 941 | 331.993 |
| Redução de 20% | 2.465 | 858 | 301.522 |
| Expansão de 20% | 3.761 | 965 | 353.215 |

O arquivo [`resumo_cenarios.csv`](resultados/resumo_cenarios.csv) contém os valores
gerados pelo script; [`alocacoes_recomendadas.csv`](resultados/alocacoes_recomendadas.csv)
permite auditar cada recomendação por empresa, colaborador sintético e ferramenta.

### Leitura gerencial responsável

- A otimização base cobre **331.993** requisições de sucesso no histórico, contra
  **156.685** das alocações atuais que também passaram pelo filtro de elegibilidade.
  A diferença é potencial de cobertura da proxy, e não economia realizada nem
  estimativa de produtividade.
- Mesmo com redução de 20%, o cenário mantém **301.522** requisições potenciais;
  antes de qualquer redução real, é necessário validar contrato, necessidade do
  usuário e impacto de troca de ferramenta.
- A expansão de 20% eleva a proxy em **21.222** requisições em relação ao cenário
  base (aprox. 6,4%). O ganho marginal é menor que o aumento de capacidade, o que
  sugere validar demanda adicional antes de contratar novos assentos.
- Na base, os maiores volumes elegíveis se concentram em ferramentas de
  desenvolvimento e produtividade. Isso orienta investigação, mas não autoriza
  inferir desempenho individual ou cortar acesso automaticamente.

## 7. Validação e limitações

O modelo valida as restrições por construção: cada variável pertence a uma única
empresa; o limite de assentos é aplicado por empresa e ferramenta; e candidatos
fora da aprovação ou do departamento não entram no MILP. As evidências são
versionadas em `resultados/metadados_execucao.json` e
`resultados/diagnostico_eligibilidade.csv`.

Limitações que impedem conclusões financeiras ou de RH:

1. não há preço contratual confiável por assento, nem penalidade de rescisão;
2. requisições bem-sucedidas não medem valor entregue, qualidade ou produtividade;
3. o histórico não registra preferência explícita, criticidade de atividade nem
   autorização individual para receber uma licença;
4. a política de “uma licença por colaborador” é uma simplificação de cenário e
   deve ser aprovada ou parametrizada antes de uso operacional;
5. a recomendação requer revisão de governança, gestor e titular da licença.

## 8. Próximos passos

Para evoluir do artefato acadêmico para uma funcionalidade do MAESTRO, a equipe
deve definir política de múltiplas licenças, preços e prazos contratuais, medida
de valor validada pelo negócio, frequência de recomputação, processo de aprovação
humana e endpoint com RBAC/auditoria. Enquanto esses itens não forem definidos,
o modelo deve permanecer em modo de simulação, sem automatizar concessão ou
revogação de acesso.
