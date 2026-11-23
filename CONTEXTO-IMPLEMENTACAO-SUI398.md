# Contexto de implementação — SUI-398 · tela de configuração do agente

Documento de handoff. A tela já foi escrita, mas **nada foi compilado nem executado**:
quem recebe este contexto roda o `tsc`, o Vitest e o Playwright, corrige o que aparecer e
commita. Branch: `SUI44-SUI398`, saindo da `main`.

---

## 1. O que a task pede

Dar ao Admin da Empresa uma tela para escolher o número de repetições que ativa o agente,
vendo o impacto e o custo estimado antes de salvar.

Critérios de aceite, com o estado de cada um:

| Critério | Estado |
| --- | --- |
| Tela na área administrativa, junto de "Pesos do ranking", só para Admin da Empresa | Feito — seção dentro da página que o menu "Configurações" já abre |
| Mostrar limiar vigente, limiar sugerido e parâmetros de custo editáveis | Feito com uma mudança de desenho; ver §4 |
| Ao alterar, exibir a simulação do backend. O frontend não recalcula a fórmula | Feito — `simulateRecurrence` com atraso de 400 ms |
| Explicar em linguagem simples o que é uso repetitivo e o limiar | Feito — bloco de texto no topo da seção |
| Tratar carregamento, erro, valor inválido e empresa sem dados | Feito — ver §6 |
| Após salvar, Recomendações do agente reflete o novo limiar | Já funcionava; ver §5 |
| Testes de componente e um cenário Playwright | Escritos, **não executados** |

## 2. Fontes de verdade

Não inventar contrato, campo, fórmula, regra de autorização nem código de erro. Tudo o
que a tela consome já existe e está documentado:

- `docs/api/oportunidades-recorrencia.md` — contrato, as quatro operações, os estados e a
  seção "Configuração da homologação".
- `docs/product/limiar-uso-repetitivo.md` — definição de uso repetitivo, fórmula do ponto
  de equilíbrio, parâmetros e limites (SUI-396).
- `docs/operations/evidence/sui-396-c01-recorrencia-2026-07.md` — a medição da C01.
- `backend/.../V49__create_recurrence_threshold_settings.sql` — faixas aceitas.

## 3. O que já existe e é reutilizado

**A SUI-397 entregou toda a camada de serviço.** Não criar função nova em
`frontend/src/services/`. Assinaturas verificadas em `services/ranking.ts`:

```ts
export interface RecurrenceSettings {
  minimoChamadas: number;
  custoCriacaoSolucaoUsd: number | null;
  reducaoEsperadaPercentual: number | null;
  configurado: boolean;
}
export function getRecurrenceSettings(signal?: AbortSignal): Promise<RecurrenceSettings>
export function saveRecurrenceSettings(settings: Omit<RecurrenceSettings, 'configurado'>): Promise<RecurrenceSettings>

export interface RecurrenceSimulation {
  periodo: { inicioInclusivo: string; fimExclusivo: string };
  minimoChamadas: number;
  contextosAtivados: number;
  chamadasNosContextos: number;
  custoAtualEstimadoUsd: number | null;
  reducaoPotencialUsd: number | null;
  custoCriacaoTotalUsd: number | null;
  saldoEstimadoUsd: number | null;
  estadoEconomico: 'DISPONIVEL' | 'SEM_CONTEXTOS_ATIVADOS' | 'PREMISSAS_INCOMPLETAS' | 'PRECOS_OU_TOKENS_INCOMPLETOS';
}
export function simulateRecurrence(period: string, settings: {
  minimoChamadas: number; custoCriacaoSolucaoUsd: number | null; reducaoEsperadaPercentual: number | null;
}): Promise<RecurrenceSimulation>
```

Faixas da V49, que a validação local espelha: `minimum_calls` de 1 a 100.000,
`solution_creation_cost_usd` maior que 0 e até 1.000.000,
`expected_reduction_percent` de 1 a 99.

Outros pontos verificados:

- `ApiError` em `services/api.ts` tem a assinatura `(message, status, details?)` — nessa
  ordem. Errar a ordem compila e falha em runtime.
- `useAnalysisFilters` em `store/analysisFilters.ts` expõe `referenceMonth`, no formato
  `YYYY-MM`, com padrão no último mês completo.
- O menu já tem `{ label: 'Configurações', to: '/admin/pesos-ranking' }` em
  `components/layout/navigation.ts`, e o `AppShell` já filtra esse destino por
  `accessRole === 'TENANT_ADMIN'`. **Não acrescentar item de menu nem rota.**
- `RankingWeightsSettings.tsx` é o molde de componente de configuração: estados de carga,
  erro, sucesso, desativação dos controles quando a carga falha.
- Nenhum teste ou spec afirmava o título "Pesos do ranking" — conferido antes de trocar o
  h1 da página para "Configurações".

## 4. Decisão de desenho: não existe campo "limiar sugerido"

O card pede para mostrar o limiar sugerido pelo ponto de equilíbrio e, na linha seguinte,
proíbe o frontend de recalcular a fórmula. **Nenhum endpoint devolve limiar sugerido.** A
simulação avalia um limiar *candidato*; ela não resolve a pergunta inversa.

E a C01 medida em 23/11 tem **0 de 20 contextos com preço completo no catálogo**, então
qualquer sugestão viria nula na base da demonstração.

Decisão: em lugar de um campo vazio, a tela mostra o efeito do limiar digitado mais um
texto por estado econômico. O mapa está no componente e é a resposta ao critério de
explicar em linguagem simples:

| `estadoEconomico` | O que a tela diz |
| --- | --- |
| `DISPONIVEL` | projeção a partir dos tokens e preços; não é faturamento nem economia realizada |
| `SEM_CONTEXTOS_ATIVADOS` | nenhum grupo chega a esse número no mês; sem grupos não há o que estimar |
| `PREMISSAS_INCOMPLETAS` | falta custo de criação e redução esperada; o Maestro não preenche valor econômico por conta própria |
| `PRECOS_OU_TOKENS_INCOMPLETOS` | algum modelo não tem preço de entrada ou saída; sem preço o custo fica indisponível e não vira zero |

Os quatro cartões financeiros aparecem **somente** com `DISPONIVEL`. Campo em branco
significa ausência, nunca zero — isso vale na validação, na serialização e na tela.

## 5. Por que "refletir o novo limiar" já funciona

`ProcessOpportunitiesPage.tsx` carrega a lista num `useEffect` com `useState` local, sem
cache, com dependências `[month, attempt]`, e o componente é keyed por usuário e empresa.
Navegar para a tela remonta e refaz a consulta. A página já imprime
`Limiar: N chamadas (definido pelo administrador | padrão do sistema)`.

**Não introduzir cache nem store para essa lista.** É o que mantém o critério satisfeito.

## 6. Arquivos escritos nesta branch

```
frontend/src/components/analytics/RecurrenceThresholdSettings.tsx       (novo)
frontend/src/components/analytics/RecurrenceThresholdSettings.test.tsx  (novo, 7 testes)
frontend/src/pages/admin/RankingWeightsPage.tsx                        (editado)
frontend/e2e/sui398-limiar.spec.ts                                     (novo)
```

O componente cobre: carregando, falha de carga com controles desativados, valor inválido
com `role="alert"` e botão desabilitado, simulando, falha de simulação, salvando, sucesso.
O período vem do `useAnalysisFilters`, a mesma store da tela de Recomendações, para a
simulação ser sempre do mês que o admin está olhando lá — sem seletor duplicado.

Os sete testes: limiar vigente e origem; simulação com custo indisponível; valores
financeiros quando `DISPONIVEL`; limiar fora da faixa bloqueia e não simula; redução fora
da faixa sem bloquear o branco; salvar envia os três campos e avisa; falha de carga
desativa os controles.

## 7. A armadilha do período no Playwright

O seletor de período começa no último mês completo e a base sintética da C01 termina em
**julho de 2026**. Um cenário que altera o limiar e verifica "a lista mudou" sem fixar o
mês compara **lista vazia com lista vazia e passa sem provar nada**.

O spec fixa `2026-07` com `page.getByLabel('Até o mês das análises')`, o mesmo locator do
`sui395-admin.spec.ts`, e calcula o limiar alto a partir do maior contexto do mês mais um.
Restaura o padrão de 10 no início e no fim, via `page.request.put`. Precisa de
`SUI381_TEST_PASSWORD` no ambiente, como os outros specs de admin.

## 8. O que fazer agora

```bash
cd frontend
npx tsc -b
npm test -- RecurrenceThresholdSettings
npm test            # suíte inteira, para garantir que a troca do h1 não quebrou nada
```

Depois, com o ambiente de homologação de pé e `SUI381_TEST_PASSWORD` definida:

```bash
npx playwright test e2e/sui398-limiar.spec.ts
```

**Dois pontos a confirmar, ambos de uma linha:**

1. **Formato do `period` na simulação.** O componente passa `${referenceMonth}-01`, por
   analogia com `getRecurrenceOpportunities`, que monta `?period=${month}-01`. Se o
   backend da SUI-397 esperar só `YYYY-MM`, ajustar no componente e no teste.
2. **Erros de compilação.** Um já foi corrigido na escrita — a ordem dos argumentos do
   `ApiError`. Pode haver outros, porque nada foi compilado.

## 9. Pendências reais, não bloqueantes

- Validação visual com o PO, que a DoD exige registrar. Criar
  `docs/operations/sui-398-homologacao-configuracao.md` no padrão da 403, 404 e 405.
- `docs/api/oportunidades-recorrencia.md` diz "página **Configurações**, junto dos pesos
  do ranking". Continua verdade, agora literalmente. Nenhuma edição necessária.
- Cobertura: os gates do frontend seguem os do projeto. A suíte inteira precisa passar, não
  só o arquivo novo.

## 10. Não inventar

Contratos de API · campos de banco · fórmulas de métricas · regras de autorização ·
granularidade de séries temporais · mensagens ou códigos de erro · integrações externas.

Em particular: não criar função de serviço nova, não acrescentar rota nem item de menu,
não recalcular a fórmula do ponto de equilíbrio no cliente, e não substituir ausência de
preço por zero em nenhum lugar.
