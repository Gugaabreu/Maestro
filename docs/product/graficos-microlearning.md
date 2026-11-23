# Gráficos atendidos pelo microlearning

Este mapa registra a cobertura do tipo `GRAFICOS` no catálogo curado. A lição é
organizada por habilidade de leitura — e não por componente visual isolado — para
evitar repetir a mesma orientação sobre estado, comparação e supressão em cada
painel.

| Painel | Visualização existente | Leitura autorizada | Lição aplicável | Prioridade da demonstração |
| --- | --- | --- | --- | --- |
| Colaborador | Chamadas por mês, tendência de tokens e calendário de uso em `CollaboratorUsageDetails` | Uso do próprio titular | `ML-G02` — comparar períodos sem inferir produtividade | Média |
| Colaborador | Treemap de ferramentas e modelos em `CollaboratorUsageDetails` | Uso do próprio titular | `ML-G02` | Baixa |
| Colaborador | Cartões de indicadores no painel inicial | Estado e valor do próprio titular | `ML-G01` — inconclusivo não é zero | Média |
| Gestor | Indicadores e cartões de segurança/utilidade em `ManagerDashboard` | Departamento autorizado | `ML-G01` e `ML-G02` | **Alta: ML-G01** |
| Gestor | Ranking do departamento em `ManagerDashboard` | Departamento autorizado, sem expor dados fora da tela | `ML-I01`; não é uma lição de gráfico | Média |
| Gestor | Tendência de tokens, calendário e treemap de uso pessoal em `ManagerMyUsage` | Uso do próprio gestor | `ML-G02` | Baixa |
| Admin da empresa | Adoção, orçamento e chamadas fora da política em `AdminHomeOverview` | Empresa ou departamento selecionado | `ML-G01` para estado indisponível/inconclusivo | Média |
| Admin da empresa | Barras mensais, orçamento, tokens fora da política, uso/custo por modelo e adoção por área em `AdminAnalyticsDashboard` | Empresa e filtros autorizados | `ML-G01` e `ML-G03` | Média |
| Admin da empresa | Ranking por área em `AdminHomeOverview` | Área selecionada e autorizada | `ML-I01`; não é uma lição de gráfico | Baixa |

## Lições publicadas

- `ML-G01` explica que ausência de resultado não equivale a zero; está disponível
  para colaborador, gestor e admin da empresa.
- `ML-G02` ensina comparação entre períodos, escopo, mesma duração e resultado
  conclusivo; está disponível para colaborador e gestor.
- `ML-G03` explica supressão de grupos pequenos como proteção de privacidade;
  está disponível para gestor e admin da empresa.

As lições incluem teoria, conceito, prática fictícia e desafio corrigido por rubrica
determinística. O catálogo do perfil e o conteúdo da oferta são calculados no backend;
nenhuma lição recebe dados fora do escopo da tela autenticada.

## Decisões e limites

- A Sprint 5 reaproveita as três habilidades de leitura publicadas na V44. Criar uma
  lição para cada gráfico multiplicaria o corpus sem acrescentar uma regra de leitura
  nova.
- A explicação detalhada de eixos e unidades por gráfico ainda não possui uma técnica
  curada própria. Ela permanece como evolução: o catálogo atual ensina estado,
  comparabilidade e supressão, sem inventar uma explicação dinâmica por componente.
- A leitura do valor atual permanece no gráfico autorizado da própria tela. Esta entrega
  não adiciona campo novo à oferta de aprendizado, pois o contrato atual não identifica
  qual gráfico foi selecionado pelo usuário.
