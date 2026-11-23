# S5 — definição de uso repetitivo e limiar por ponto de equilíbrio

> **Branch:** `feature/SUI-XXX-limiar-recorrencia`, saindo da `main`. Trocar `XXX` pelo número do card.
> **Data:** 23/11/2026 · **Apresentação:** 24/11/2026
> **Fontes de verdade:** [`docs/api/oportunidades-recorrencia.md`](../../api/oportunidades-recorrencia.md) · [`docs/api/gateway-ia.md`](../../api/gateway-ia.md) · `V27__create_ranking_metric_weights.sql`

**Objetivo:** responder ao feedback da banca de 16/11 substituindo o 10 fixo por um limiar derivado de premissas explícitas e configuráveis por empresa.

---

## Decisões já tomadas

**O limiar é por empresa, não por contexto.** O `minimoChamadas` é hoje um campo único no topo da resposta, e os estados `DADOS_INSUFICIENTES` e `NENHUMA_OPORTUNIDADE` são agregados do mês. Um limiar por contexto não teria contra o que comparar nesses dois estados, e o limiar de um contexto abaixo do próprio limiar nunca apareceria na resposta. O refinamento por contexto entra no documento como evolução.

**A `versaoRegra` continua `recorrencia-contexto-v1`.** O algoritmo não muda: soma de chamadas elegíveis por contexto comparada a um limiar. Só a origem do limiar muda, de constante para configuração. **Mas as duas descrições de estado no `oportunidades-recorrencia.md` têm o 10 escrito no texto** e precisam passar a referenciar o limiar vigente — está na T5.

**Preço ausente produz limiar inconclusivo, não o padrão.** O `gateway-ia.md` fixa a doutrina: o custo não é inferido de tabela desatualizada nem preenchido com zero; quando indisponível, permanece ausente. O catálogo já expõe `precoEntradaDisponivel`, `precoSaidaDisponivel` e `orientacaoCustoDisponivel` para isso. Quando a empresa não tem preço utilizável, o backend não calcula limiar derivado e usa o padrão documentado, informando que a derivação ficou indisponível.

## Global

- **Migration: V49.** V41 a V48 estão ocupadas.
- Não inventar contrato, coluna, fórmula de métrica, regra de autorização nem código de erro. O desenho de configuração por empresa já existe em `ranking_metric_weights`, nos endpoints de pesos e em `RankingWeightsSettings`: espelhar, não recriar.
- O custo estimado por chamada **reusa o caminho de gasto estimado que já existe** (`UsoCustoModelosController`, `GastoEstimadoColaboradoresController`) com preços em `USD_POR_MIL_TOKENS`. Nenhuma fórmula de custo nova.

---

## T1 — Medir a C01

Os valores padrão do documento dependem de números reais. Esta tarefa não produz código.

**Antes de escrever as consultas:** pegue os nomes de coluna na `V1__create_mvp_schema.sql` e na classe de repositório da regra de recorrência. Não escreva SQL por analogia com os nomes de campo do DTO — os DTOs usam `tokensEntrada`, o banco não necessariamente.

- [ ] Chamadas elegíveis por contexto no mês de referência da demonstração, usando a mesma definição da regra: soma de `request_count` dos registros bem-sucedidos, com contagem positiva, classificados como `PERMITIDO` pela MET-09.
- [ ] Tokens de entrada e de saída por chamada, médios por contexto.
- [ ] Modelo predominante de cada contexto e se ele tem preço de entrada e de saída no catálogo.
- [ ] Custo médio por chamada por contexto, pelo caminho de gasto estimado já existente.
- [ ] Registrar quantos contextos ficam **sem preço utilizável**. Esse número é o que justifica o estado inconclusivo e vale mais no documento do que a média.
- [ ] Guardar os resultados em `docs/operations/evidence/` para o documento citar.

## T2 — O documento

Entregável da DoD. Criar `docs/product/limiar-uso-repetitivo.md`.

**A sensibilidade vem antes do resultado.** A banca disse que o 10 era critério da equipe sem base comprovada. O numerador da fórmula é premissa pura e o percentual de redução também — então um ponto estimado apresentado como "justificado" recebe a mesma crítica de volta. O que o documento defende é que as premissas ficaram explícitas, separadas das medições e configuráveis.

- [ ] **Definição de uso repetitivo** em linguagem clara: unidade são chamadas de IA; contexto é projeto cadastrado mais aplicação, normalizados; período é o mês calendário em UTC, início inclusivo e fim exclusivo; elegibilidade é sucesso com contagem positiva e `PERMITIDO` pela MET-09. **E o que fica de fora:** registros sem projeto ou aplicação utilizável, que entram só em `chamadasElegiveis`; chamadas recusadas, bloqueadas ou com erro; variação de objetivo dentro do mesmo contexto, que a contagem não distingue.
- [ ] **Fórmula:** repetições mínimas = custo estimado de criar a solução reutilizável ÷ economia estimada por chamada. Economia por chamada = custo médio por chamada do contexto × percentual de redução esperado.
- [ ] **Tabela de parâmetros** com valor padrão e origem de cada um, em duas seções separadas:
  - *Medidos na base:* chamadas por contexto, tokens de entrada e saída por chamada, modelo por chamada, preço por mil tokens do catálogo.
  - *Premissas da equipe:* custo de criar a solução reutilizável, percentual de redução esperado por chamada.
- [ ] **Exemplo da C01** com os números da T1, e o arredondamento declarado — para cima, porque um limiar fracionário não é contável em chamadas.
- [ ] **Sensibilidade, no mínimo três cenários**, variando as duas premissas e mantendo as medições fixas. Mostrar qual premissa move mais o resultado.
- [ ] **Limites:** base sintética; economia estimada e nunca medida; preço ausente produz limiar inconclusivo; a contagem mede frequência de chamadas e não confirma que a tarefa é a mesma; decisão final humana.
- [ ] **Commit:** `docs(recorrencia): definir uso repetitivo e o limiar por ponto de equilibrio`

## T3 — Configuração no backend

**Antes de escrever:** descubra (a) onde o 10 está hoje — constante, enum ou serviço — e (b) como os pesos do ranking se comportam para uma empresa **sem linha** em `ranking_metric_weights`. Copie exatamente esse comportamento de ausência; não invente um terceiro jeito. Se o 10 estiver espalhado em mais de um lugar, pare e me chame.

- [ ] **V49** criando a configuração por empresa, no desenho da V27: `company_id` como chave primária, FK para `companies`, `CHECK` de faixa em cada parâmetro, e `updated_at`. Guardar as duas premissas e um campo opcional de limiar definido pelo administrador, que representa a decisão humana final.
- [ ] Teste de migration: aplica em banco limpo e em banco já migrado, sem duplicar.
- [ ] Caso de uso de leitura e de atualização da configuração, restritos a `TENANT_ADMIN` da própria empresa.
- [ ] A regra de recorrência passa a resolver o limiar nesta ordem: limiar definido pelo administrador, se houver; senão o derivado das premissas com o custo medido; senão o padrão documentado, com a derivação marcada como indisponível.
- [ ] Testes: configuração ausente cai no padrão; preço ausente cai no padrão e sinaliza indisponível; limiar do administrador tem precedência; empresa A não lê a configuração de B.
- [ ] Atualizar `oportunidades-recorrencia-v1.yaml` e espelhar o contrato dos pesos do ranking nos dois endpoints novos.
- [ ] **Commit:** `feat(recorrencia): derivar o limiar da configuracao da empresa`

## T4 — BFF e tela de configuração

- [ ] Repasse no BFF nos dois métodos e caminhos novos, resolvendo a empresa pela sessão, como já faz para os pesos.
- [ ] Componente de configuração espelhando `RankingWeightsSettings`: campos das duas premissas, campo opcional do limiar, e **o limiar resultante mostrado ao lado**, para o administrador ver o efeito antes de salvar.
- [ ] Quando a derivação estiver indisponível por falta de preço, dizer isso na tela. Não mostrar zero nem o padrão disfarçado de cálculo.
- [ ] Página e rota em `/admin/limiar-recorrencia`, com `allowedRoles={['ADMIN']}` e `allowedAccessRoles={['TENANT_ADMIN']}`, no padrão de `/admin/pesos-ranking`.
- [ ] Testes do componente: carrega, salva, rejeita fora de faixa, exibe o estado indisponível.
- [ ] Asserções de rota no `AppRoutes.test.tsx`: `TENANT_ADMIN` entra, `PLATFORM_ADMIN` e colaborador não.
- [ ] **Commit:** `feat(recorrencia): configurar o limiar pela tela do administrador`

## T5 — Fechamento

- [ ] `oportunidades-recorrencia.md`: tirar o 10 das descrições de `DADOS_INSUFICIENTES` e `NENHUMA_OPORTUNIDADE` e da linha de `minimoChamadas`, passando a referenciar o limiar vigente. Linkar o documento da T2. Registrar os endpoints novos.
- [ ] `docs/operations/sui-XXX-homologacao-limiar.md`: configuração alterada na C01, limiar resultante, efeito observado na lista de oportunidades, e a tabela de aceite do PO.
- [ ] `./mvnw verify` e a suíte do frontend.
- [ ] **Commit:** `docs(recorrencia): registrar o limiar configuravel e a homologacao`

---

## Entrega mínima defensável

**T1 e T2.** É o que a DoD pede — documento versionado com fórmula, parâmetros, exemplo da C01 e limitações — e é o que responde à banca. A T3 e a T4 são a linha de "Dependências" do card, que diz que o documento *alimenta* a configuração, não que a entrega. Se o dia apertar, o documento sai com o padrão de 10 justificado pelo cálculo e a configuração vira o card seguinte.

Na ordem inversa não funciona: sem a T2 você não sabe quais parâmetros a tela configura.

## Risco de ordem

A T3 muda a origem de um número que a regra de recorrência usa hoje, e a tela de oportunidades do admin é uma das que entram na demonstração. Se a T3 e a T4 não terminarem com folga para rodar o `verify` inteiro, **é melhor não mergear a T3** do que mergear com a regra lendo configuração que ninguém conferiu na C01. O documento sozinho não toca em nada que já funciona.
