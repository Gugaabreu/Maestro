# SUI-400 — retorno do agente específico por tarefa, evidência e custo

> **Branch:** `feature/SUI-XXX-recomendacoes-especificas`, saindo da `main`. Trocar `XXX` pelo número do card.
> **Data:** 23/11/2026 · **Apresentação:** 24/11/2026
> **Contrato:** [`docs/api/oportunidades-recorrencia.md`](../../api/oportunidades-recorrencia.md)
> **Massa:** [`docs/operations/sui-399-c01-cenarios-recorrencia.md`](../../operations/sui-399-c01-cenarios-recorrencia.md)
> **Fórmula:** [`docs/product/limiar-uso-repetitivo.md`](../../product/limiar-uso-repetitivo.md)

**Objetivo:** cada oportunidade descreve qual contexto se repete, com que evidência medida, e o que fazer a respeito.

---

## Decisões tomadas

**Custo indisponível na demonstração.** Os preços dos cinco modelos da massa SUI-399 não estão no catálogo, e não serão preenchidos. Os campos econômicos existem no contrato e voltam com estado de indisponível na C01.

**A massa fica como está.** A distribuição em round-robin do gerador produz uma ou duas chamadas por pessoa, então pessoas distintas ≈ `min(chamadas, tamanho do departamento)`.

Essa segunda decisão tem consequência direta na redação da tela, e é a parte mais importante deste plano. A regra mede **frequência de um contexto**, não repetição por pessoa. Com 19 chamadas em 12 pessoas, qualquer texto que diga "a equipe repete esta tarefa" é falso e a banca vai perceber. A redação correta já está escrita na própria SUI-399:

> A regra mede frequência de chamadas bem-sucedidas e permitidas no mesmo projeto e aplicativo. Ela não lê prompts, não verifica se duas chamadas tinham o mesmo objetivo (…). O administrador deve confirmar com a equipe se o grupo corresponde à mesma atividade antes de propor uma solução.

A tela precisa carregar essa ressalva ao lado dos números, não num rodapé. Alinhar com a SUI-395, que trata a linguagem das recomendações.

## Global

- **Sem migration.** Nenhum campo novo de banco; tudo sai de `ai_usage_logs`, `ai_tools`, `ai_models` e `departments`.
- **O BFF reconstrói a resposta campo por campo.** `projectRecurrenceOpportunities.js` valida e remonta um literal explícito; campo que não estiver lá é descartado em silêncio e `requireValid` lança `502 DASHBOARD_ERROR`. Backend sem BFF não aparece na tela.
- **Supressão de grupos pequenos:** piso de cinco, a regra já vigente no projeto. Copiar a implementação existente, não escrever outra.
- Fora do contrato, como hoje: prompt, resposta, dado pessoal e identificador técnico de chamada. O `contextoId` opaco de 64 hexadecimais continua sendo o único identificador exposto.
- Medido e estimado se diferenciam com o vocabulário que já existe — `estadoEconomico` da SUI-398 é o mais próximo. **Não criar um quarto esquema.**

---

## T1 — Campos medidos no backend

Tudo nesta tarefa é contagem ou média sobre dados já lidos pela consulta.

- [ ] Por oportunidade, na lista e no detalhe: ferramenta e modelo predominantes (o de maior número de chamadas no contexto), departamentos envolvidos, chamadas, e tokens médios de entrada e de saída por chamada.
- [ ] Quantidade de pessoas distintas, **com o piso de cinco**: abaixo do piso, o campo vem suprimido com o motivo, nunca com o número nem com zero.
- [ ] Lista e detalhe resolvem os mesmos valores para o mesmo período. Um número que muda ao abrir o detalhe é o defeito mais visível desta tela.
- [ ] Testes: contexto com cinco pessoas ou mais traz a contagem; com menos, traz suprimido; empate de ferramenta resolve de forma determinística; tokens médios conferem com a soma dividida pelas chamadas; empresa A não vê contexto de B.
- [ ] **Commit:** `feat(recorrencia): enriquecer oportunidades com evidencia medida`

## T2 — Projeção no BFF

- [ ] Estender `summary()` e o literal do detalhe em `projectRecurrenceOpportunities.js` com os campos da T1, validando cada um como os atuais são validados.
- [ ] A supressão é um estado, não um número ausente: validar que vem explícita.
- [ ] Testes em `test/recurrenceOpportunities.test.js`: resposta completa passa; campo faltando dá `502`; campo com tipo errado dá `502`; **nenhum campo novo do backend chega à tela sem estar na projeção** — este é o teste que pega o descarte silencioso.
- [ ] **Commit:** `feat(bff): projetar a evidencia das oportunidades de recorrencia`

## T3 — Tela de Recomendações do agente

- [ ] No resumo de cada oportunidade: nome do contexto, ferramenta e modelo, departamentos, chamadas, pessoas (ou a supressão), tokens médios.
- [ ] A ressalva da SUI-399 ao lado dos números, não em rodapé: a contagem mede frequência do contexto e não confirma que as chamadas tinham o mesmo objetivo; confirmar com a equipe antes de propor solução.
- [ ] Marcar visualmente o que é medido e o que é estimado, em cada campo.
- [ ] Estados de carregamento, erro e vazio seguem os que a tela já tem.
- [ ] Testes de componente: oportunidade completa; pessoas suprimidas; campo estimado marcado como tal.
- [ ] **Commit:** `feat(recorrencia): mostrar a evidencia especifica na tela do agente`

## T4 — Proposta concreta e campos econômicos

Primeira a cair se a noite apertar. Na C01 ela acrescenta um selo de indisponível e nada mais.

- [ ] Custo estimado do período por contexto, reaproveitando o caminho de custo da simulação da SUI-398. Nunca zero no lugar de ausente.
- [ ] Estado econômico por oportunidade, no vocabulário da SUI-398. Nos cinco cenários da C01 ele vem indisponível por falta de preço.
- [ ] A proposta cita o ponto de equilíbrio quando houver preço, e quando não houver diz o que falta — preço no catálogo — em vez de omitir.
- [ ] Testes: contexto sem preço completo traz custo indisponível com contagens corretas; com preço, traz o valor e o ponto de equilíbrio.
- [ ] **Commit:** `feat(recorrencia): completar a proposta com custo e ponto de equilibrio`

## T5 — Contrato, decisão de exibição e homologação

- [ ] `oportunidades-recorrencia-v1.yaml` e `docs/api/oportunidades-recorrencia.md` com os campos novos, o estado de supressão e o estado econômico.
- [ ] **Registrar a decisão de exibição de projeto e aplicação.** A regra já existe e está na SUI-399: nome de cenário só para projeto com namespace `DEMO-SUI399:` em empresa marcada em `demo_tenants`; projeto de empresa normal continua oculto. Este card a documenta no contrato, que é onde falta.
- [ ] `docs/operations/sui-XXX-homologacao-recomendacoes.md` com as três recomendações específicas que a DoD pede, e o custo indisponível registrado como esperado nesta massa.
- [ ] **Alinhar o mês.** A SUI-399 instrui novembro/2026; o `sui398-limiar.spec.ts` e o `sui-398-homologacao-configuracao.md` fixam julho/2026; o padrão do seletor é outubro. Decidir um e corrigir os três lugares.
- [ ] `./mvnw verify`, suíte do BFF e suíte do frontend.
- [ ] **Commit:** `docs(recorrencia): registrar a evidencia especifica e a homologacao`

---

## Entrega mínima defensável

**T1, T2, T3 e o alinhamento de mês da T5.** São os campos medidos, que mudam o que a banca vê: cada recomendação passa a dizer qual contexto, em qual ferramenta e modelo, em quais departamentos, com quantas chamadas e quantas pessoas.

A **T4 não muda nada visível na C01** — por decisão sua, o custo fica indisponível de qualquer forma. Então ela é a primeira a sair e é a mais honesta de adiar: o card fica parcial num critério, e isso vale uma linha no documento de homologação dizendo que os campos econômicos existem no contrato e dependem de preço no catálogo.

## O risco de ordem

A T2 é obrigatória entre a T1 e a T3. Se a T1 entrar sem a T2, a tela não muda e parece que o backend não funcionou. Se a T2 entrar com validação de campo que a T1 não devolve, a tela de Recomendações **para de carregar** com `502` — e ela é uma das telas da demonstração.

Então: ou T1 e T2 no mesmo commit, ou T2 validando os campos novos como opcionais até a T1 estar na main. **Nunca T2 exigindo o que a T1 ainda não devolve.**
