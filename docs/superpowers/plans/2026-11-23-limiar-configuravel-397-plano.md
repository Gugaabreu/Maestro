# SUI-397 — limiar de repetições configurável por empresa

> **Branch:** `feature/SUI-397-limiar-configuravel`, saindo da `main`.
> **Data:** 23/11/2026 · **Apresentação:** 24/11/2026
> **Spec:** [`docs/product/limiar-uso-repetitivo.md`](../../product/limiar-uso-repetitivo.md) (SUI-396) · **Contrato:** [`docs/api/oportunidades-recorrencia.md`](../../api/oportunidades-recorrencia.md)

**Objetivo:** o administrador da empresa define o limiar que ativa a oportunidade, e a resposta diz qual limiar foi aplicado e de onde veio.

---

## Sobre os nomes neste plano

Eu não consigo ler o Java deste repositório daqui — os pacotes ficam nove pastas abaixo
da pasta conectada e o limite de staging é sete. Então este plano **não dá assinaturas
de método**. Onde ele diz "espelhar os pesos do ranking", significa literalmente: abra o
caso de uso, o repositório, o controlador e o DTO dos pesos e copie a forma. Nomes,
pacotes e camadas saem de lá, não daqui.

## Decisões já tomadas

**Auditoria = quem e quando, não histórico.** A tabela de configuração carrega
`updated_at` e `updated_by`, e a autorização da alteração vai pelo mecanismo que já
existe, com uma origem nova. Histórico com valor anterior e posterior, no desenho do
`finops_alert_history`, fica como evolução. O `ranking_metric_weights` não tem auditoria
nenhuma, então aqui não há precedente a copiar: é a parte nova do card.

**A `v2` é obrigatória.** A resposta ganha campo e o `minimoChamadas` muda de constante
para valor resolvido. Não há compatibilidade a preservar: o único consumidor é o próprio
BFF.

**Custo inconclusivo é estado, não zero.** Na C01 medida em 23/11, **0 de 20 contextos
têm preço completo no catálogo** ([evidência](../../operations/evidence/sui-396-c01-recorrencia-2026-07.md)).
A simulação vai devolver custo inconclusivo na base de demonstração, hoje e amanhã. As
contagens saem certas; o custo não. Vocabulário já existe no catálogo de modelos:
`precoEntradaDisponivel`, `precoSaidaDisponivel`, `orientacaoCustoDisponivel`.

## Global

- **Migration: V49.** V41 a V48 ocupadas.
- Não inventar contrato, coluna, fórmula de métrica, regra de autorização nem código de
  erro. Faixas, nomes de erro e forma de resposta saem dos pesos do ranking e do contrato
  de recorrência vigente.
- Gates mantidos: linhas ≥ 86%, branches ≥ 90%, complexidade ≤ 10 por método.

---

## T1 — Persistência e configuração

**Antes de escrever:** veja como a leitura dos pesos do ranking se comporta para uma
empresa **sem linha** na tabela. Copie exatamente esse comportamento de ausência; não
invente um terceiro jeito de representar "não configurado".

- [ ] **V49** no desenho da V27: `company_id` como chave primária com FK para `companies`,
      as três colunas de configuração, `updated_at` e `updated_by`. Para o `updated_by`,
      use a FK composta `(company_id, user_id)` para `auth_users`, como o
      `ai_governance_alerts` já faz.
- [ ] `CHECK` em cada coluna, e eles são a defesa contra divisão por zero — não trate isso
      em runtime:
  - limiar de repetições: mínimo 1. Limiar zero publicaria qualquer contexto com qualquer
    chamada.
  - percentual de redução esperado: entre 1 e 99. Zero anula a economia por chamada e 100
    tornaria a solução gratuita.
  - custo de criação: estritamente positivo.
  - **O teto do limiar é premissa da equipe.** Escolha um, registre na tabela de
    parâmetros da SUI-396 e justifique em uma linha — acima dele a lista de oportunidades
    fica efetivamente desligada.
- [ ] Teste de migration: aplica em banco limpo e em banco já migrado, sem duplicar.
- [ ] Caso de uso de leitura e de alteração, restritos a `TENANT_ADMIN` da própria empresa,
      espelhando os pesos do ranking.
- [ ] Testes: empresa sem configuração devolve o padrão documentado; empresa A não lê nem
      escreve a configuração de B; valor fora de faixa é recusado antes de tocar o banco;
      `MANAGER`, `COLLABORATOR` e `PLATFORM_ADMIN` recebem negativa.
- [ ] **Antes de pendurar a origem nova na auditoria:** confirme quem escreve em
      `authentication_login_events` e em que camada. Eu inferi essa tabela do nome da V26
      mais o texto do `rbac-multi-tenant.md`; não assuma dono de módulo pela vizinhança.
- [ ] **Commit:** `feat(recorrencia): persistir a configuracao de limiar por empresa`

## T2 — Aplicar o limiar e publicar a `v2`

**Antes de escrever:** descubra onde o 10 está hoje — constante, enum ou serviço. **Se
estiver em mais de um lugar, pare e me chame:** aí o card deixa de ser uma troca de
origem e passa a ser uma consolidação, e o tamanho muda.

- [ ] A regra resolve o limiar **uma vez por consulta** e passa o valor resolvido adiante.
      Lista e detalhe precisam resolver o mesmo limiar para o mesmo período, senão existe
      contexto que aparece na lista e devolve `404` ao abrir.
- [ ] `versaoRegra` passa a `recorrencia-contexto-v2`. `minimoChamadas` passa a carregar o
      valor aplicado, e entra o campo de origem com os dois valores: padrão ou configurado.
- [ ] Testes de limiar **com valor diferente de 10**: com limiar N configurado, um contexto
      com N-1 chamadas não ativa e um com N ativa. Esse par é o que pega `>` trocado por `>=`.
- [ ] Testes: origem vem como padrão quando não há configuração e como configurado quando
      há; o detalhe de um contexto abaixo do limiar configurado devolve `404`; os dois
      estados agregados passam a comparar contra o limiar aplicado.
- [ ] **Commit:** `feat(recorrencia): aplicar o limiar configurado na v2 da regra`

## T3 — Simulação

Para um limiar candidato, no período autorizado: quantos contextos seriam ativados,
quantas chamadas estão envolvidas, e o custo estimado.

- [ ] As contagens são determinísticas e sempre conclusivas.
- [ ] O custo carrega **estado próprio**, separado das contagens. Quando qualquer modelo do
      contexto não tem preço de entrada ou de saída no catálogo, o custo daquele contexto é
      inconclusivo. Não devolva zero, não omita o campo, não use custo parcial nem fatura
      agregada.
- [ ] O limiar candidato passa pela mesma validação de faixa da T1, sem gravar nada.
- [ ] Testes: limiar candidato maior que o vigente reduz os contextos ativados; limiar
      candidato igual ao vigente reproduz a lista atual; contexto sem preço completo sai
      com custo inconclusivo e contagem correta; faixa inválida é recusada.
- [ ] **Commit:** `feat(recorrencia): simular o efeito de um limiar candidato`

## T4 — BFF

- [ ] Acrescentar as operações novas à **lista fechada** de métodos e caminhos. O BFF
      resolve a empresa pela sessão e encaminha o Bearer, como já faz nas duas operações
      de recorrência e nos pesos do ranking.
- [ ] Testes: caminho fora da lista é recusado; o Bearer é preservado; erro do backend vira
      o par de códigos que o contrato já define para recorrência — `503 UPSTREAM_UNAVAILABLE`
      e `502 DASHBOARD_ERROR`. Não crie códigos novos.
- [ ] **Commit:** `feat(bff): encaminhar a configuracao e a simulacao de limiar`

## T5 — Contrato, documentação e fechamento

- [ ] `oportunidades-recorrencia-v1.yaml`: versão da regra, campo de origem, e os dois
      caminhos novos.
- [ ] `docs/api/oportunidades-recorrencia.md`: **as três linhas com o 10 escrito no texto**
      — a de `minimoChamadas` e as de `DADOS_INSUFICIENTES` e `NENHUMA_OPORTUNIDADE` —
      passam a referenciar o limiar aplicado. Documentar o padrão para empresa sem
      configuração, a origem, a auditoria e a simulação.
- [ ] `docs/product/limiar-uso-repetitivo.md`: preencher as duas linhas de premissa da
      tabela de parâmetros, que hoje estão como "sem padrão aprovado", com as faixas e o
      teto escolhidos na T1.
- [ ] `docs/operations/sui-397-homologacao-limiar.md`: configuração alterada na C01, limiar
      resultante, efeito observado na lista, resultado da simulação — incluindo o custo
      inconclusivo, que é o esperado nesta base — e a tabela de aceite do PO.
- [ ] `./mvnw verify` e a suíte do BFF.
- [ ] **Commit:** `docs(recorrencia): registrar o limiar configuravel e a homologacao`

---

## Entrega mínima defensável

**T1, T2 e T5.** Persistir, aplicar e documentar responde o critério central do card e o
feedback da banca. A **T3 é a primeira a cair**: a simulação é o único entregável cujo
valor na C01 é um estado inconclusivo, e ela não bloqueia nada. A T4 cai junto com a T3 se
a simulação não existir, menos as operações de configuração, que o BFF precisa encaminhar
para a tela da task seguinte.

## Condição de não mergear

A T2 troca a origem de um número que a tela de oportunidades do admin usa, e essa tela
entra na demonstração de amanhã. **Se o `verify` não fechar com folga, não mergeia a T2.**
A T1 sozinha é inerte: cria tabela e endpoints que ninguém chama ainda, e não muda o
comportamento de nenhuma tela.

Essa é a ordem certa de desistir, se o dia pedir: primeiro a T3, depois a T2, nunca a T1
pela metade.

## Para o ensaio

Com a configuração vazia na C01, a resposta tem que sair idêntica à de hoje — limiar 10,
origem padrão. Esse é o primeiro teste de fumaça depois do merge, e é o que garante que
a `v2` não mudou o que a banca já viu funcionando.

E se alguém configurar um limiar durante o ensaio, lembre que são 20 contextos completos
em julho/2026: um limiar alto demais esvazia a lista e a tela fica correta mas sem nada
para mostrar.
