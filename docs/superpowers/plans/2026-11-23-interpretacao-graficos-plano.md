# S5 — microlearning de interpretação de gráficos para colaborador, gestor e admin

> **Branch:** `feature/SUI-XXX-interpretacao-graficos`, saindo da `main`. Trocar `XXX` pelo número real do card.
> **Data:** 23/11/2026 · **Apresentação:** 24/11/2026
> **Spec:** [`docs/product/microlearning-maestro.md`](../../product/microlearning-maestro.md) §4.3 e §6.5

**Objetivo do dia:** as sete lições de gráfico que já estão publicadas ficam alcançáveis nos três perfis.

---

## O que já está pronto

O tipo 3 da SUI-389 é exatamente este card. A §4.3 já especificou as técnicas e a SUI-390 já publicou o conteúdo.

| Critério do card | Situação |
| --- | --- |
| Lição com o que mostra, valor esperado e erro comum | `ML-G01`, `ML-G02` e `ML-G03` autoradas, revisadas e aprovadas em `scripts/aprendizado/corpus/` |
| Sete lições publicadas (G01×3, G02×2, G03×2 perfis) | V44, em produção |
| Desafio de uma pergunta com correção imediata | Rubrica determinística em cada YAML, avaliada em memória |
| Inconclusivo explicado como tal, sem virar zero | É o assunto inteiro da `ML-G01` |
| Escopo por perfil | `perfisAlvo` no corpus; o `catalogo` da API já vem filtrado pelo papel do titular |
| Pedir lição ao mascote | **Já funciona para o colaborador**, via `/colaborador/aprendizado` |

**Faltam três coisas para a DoD:** gestor e admin não têm por onde pedir; a `ML-G01` só dispara automaticamente no painel do gestor; e nenhuma lição traz a leitura do valor atual.

## Duas decisões já tomadas

**Lição por habilidade de leitura, não por gráfico.** O card pede uma lição por gráfico priorizado. A §4.3 decidiu o contrário e está certa: o erro "ausência não é zero" é o mesmo erro no gráfico de chamadas, no de custo e no de ranking. Por gráfico seriam mais de vinte lições novas, cada uma com YAML, autor, revisor distinto e o gate de publicação de dez itens. A T1 existe para registrar essa escolha com o mapa que a justifica.

**Eixos e unidades não entram como técnica nova.** Nenhuma das três lições ensina a ler eixo e unidade — a G01 é estado, a G02 é variação, a G03 é supressão. É o único item de conteúdo que o card nomeia e que nada cobre. Com autor e revisor distintos obrigatórios, uma `ML-G04` hoje é aposta. Fica registrada como divergência na T1 e como evolução no card.

---

## T1 — Mapa dos gráficos por painel

Primeiro critério de aceite do card, e o documento que justifica a decisão acima. Criar `docs/product/graficos-microlearning.md`.

Inventário de partida, pelos controladores que já existem em `metricas` e `dashboards`: adoção por departamento, chamadas mensais do colaborador, ferramentas e modelos do colaborador, gasto estimado por colaborador, orçamento executado, ranking de métricas, resultados de tarefas, status do meu ranking, tokens fora de política, uso e custo por modelo, uso por horário do colaborador, oportunidades por recorrência, perfis de IA.

- [ ] Para cada gráfico, atribuir o painel lendo `CollaboratorDashboard.tsx`, `ManagerDashboard.tsx` e `AdminDashboard.tsx`. **Não inferir pelo nome do controlador** — vários servem mais de um painel.
- [ ] Tabela final com: painel · gráfico · métrica · técnica que serve · prioridade na demonstração.
- [ ] Marcar os priorizados da demonstração. Sugestão: um por painel, os que a banca vai ver de qualquer forma.
- [ ] Registrar as duas divergências: lição por habilidade e eixos/unidades fora de escopo.
- [ ] **Commit:** `docs(aprendizado): mapear os graficos atendidos por cada licao`

## T2 — Catálogo de lições para gestor e admin

A tarefa que torna a DoD alcançável. Se o dia der errado, é esta que você entrega.

**Antes de escrever qualquer código:** confirmar se `POST /ofertas/pedidos` aceita `MANAGER` e `TENANT_ADMIN`. A linha 31 do `docs/api/aprendizado.md` diz "o pedido explícito escolhe uma técnica publicada para o colaborador", o que pode significar "o titular" ou pode significar o papel. A tabela de perfis logo acima lista catálogo próprio para os três, o que sugere a primeira leitura. Conferir em `AprendizadoController` e `JornadaAprendizadoService`. **Se for restrito a `COLLABORATOR`, pare:** a task passa a incluir mudança de autorização no backend e o tamanho muda.

- [ ] Extrair de `CollaboratorLearning.tsx` a parte genérica — carregar, listar ofertas ativas, listar catálogo, pedir lição, abrir pelo `abrirOferta` — para um componente parametrizado por `ContextoAprendizado`. Manter `CollaboratorLearning` como o caso `{ tela: 'PAINEL_COLABORADOR' }` e confirmar que os testes existentes dela seguem passando sem alteração.
- [ ] `ManagerLearning`: usa `{ tela: 'PAINEL_GESTOR', from, to }`. A janela segue as regras da seção "Janela do painel de gestor" — primeiro dia do mês, `to` no mês seguinte ao fim, 1 a 6 meses, fim não futuro. Reaproveitar o seletor de período do `ManagerDashboard`, não escrever outro.
- [ ] `AdminLearning`: usa `{ tela: 'PAINEL_ADMIN' }`, sem janela.
- [ ] Rotas novas e `caminhoCatalogo` passado em `ManagerDashboard.tsx:148` e `AdminDashboard.tsx:164`, no mesmo formato da linha 72 do painel do colaborador.
- [ ] Testes espelhando `CollaboratorLearning.test.tsx` para os dois perfis: catálogo vazio, catálogo com itens, pedido abrindo a lição, erro da API.
- [ ] **Commit:** `feat(aprendizado): abrir o catalogo de licoes para gestor e admin`

## T3 — Gatilho de tela da `ML-G01` nos painéis de colaborador e admin

Hoje a `ML-G01` só é ofertada automaticamente no painel do gestor, quando há indicador inconclusivo na janela exibida.

**A regra de gatilho já existe e já é global.** A V47 inseriu a `ML-G01` como `TELA`, ativa, com `company_id IS NULL`. O recorte por painel está em Java, não no catálogo. **Então provavelmente não há migration nesta tarefa** — o que falta é o sinal avaliar a condição nos outros dois painéis.

- [ ] Ler como `SinaisAprendizado` avalia a condição de gráfico hoje para `PAINEL_GESTOR`.
- [ ] Estender para `PAINEL_COLABORADOR`: o contrato desse painel não manda janela, então a competência é a corrente. Usar os indicadores próprios do titular, nunca os de terceiros.
- [ ] Estender para `PAINEL_ADMIN`: mesma coisa no escopo da empresa.
- [ ] **Se a avaliação exigir estrutura nova** — porta nova, consulta nova em repositório, mudança de contrato interno — **pare e me chame.** Aí a tarefa deixa de ser de meio dia.
- [ ] Testes: dispara com indicador inconclusivo no painel do colaborador; não dispara com todos conclusivos; não dispara para `PLATFORM_ADMIN`; o gestor continua recebendo o que já recebia.
- [ ] **Commit:** `feat(aprendizado): avaliar o sinal de grafico nos paineis de colaborador e admin`

## T4 — Leitura do valor atual · cortável

Primeiro item a cair se o dia apertar. O usuário está olhando o gráfico enquanto lê a lição; o valor na tela já está ali.

O que torna isto barato: o sinal **já consulta o estado do indicador** para decidir se oferta a `ML-G01`, e descarta esse estado depois de decidir.

- [ ] Carregar esse estado para a resposta do detalhe da oferta, como campo opcional, **calculado na hora e nunca persistido na lição** — a §6.5 mantém a lição estática e compartilhada entre pessoas do mesmo perfil.
- [ ] Devolver o estado junto do valor. Inconclusivo vira texto de inconclusivo, nunca zero.
- [ ] Atualizar `aprendizado-v1.yaml`, o DTO, o repasse no BFF e o `LicaoAprendizado` do frontend.
- [ ] Teste de estado inconclusivo e teste de escopo: o campo não traz nada que a tela do perfil não mostre.
- [ ] **Commit:** `feat(aprendizado): complementar a licao com a leitura autorizada da tela`

## T5 — Documentação, cobertura e homologação

- [ ] `docs/api/aprendizado.md`: atualizar a linha 39, que hoje afirma que o painel do colaborador só usa a `ML-P01`. Registrar as rotas de catálogo novas na tabela de operações.
- [ ] `docs/operations/sui-XXX-homologacao-graficos.md`, no padrão da 391, 403 e 405: contas usadas, lições pedidas em cada perfil, desafio respondido, resultado.
- [ ] `./mvnw verify` e a suíte do frontend. Branches está com pouca margem sobre o gate.
- [ ] **Commit:** `docs(aprendizado): registrar as licoes de grafico e a homologacao`

---

## Entrega mínima defensável

T1, T2 e T5. A DoD pede "lições dos gráficos priorizados publicadas, revisadas pelo PO e demonstráveis nos três perfis": publicadas e revisadas já estão desde a 390, e a T2 entrega o demonstrável. A T3 é oferta automática, que o card pede como complemento, e a T4 é explicitamente cortável.

## Para o ensaio

Com a `ML-G01` ativa nos três painéis, o colaborador pode receber duas ofertas ao mesmo tempo — a `ML-P01` por risco e a `ML-G01` por indicador inconclusivo. O gestor já podia receber duas desde a SUI-405. O balão lista todas e a cota contextual é de duas. Não quebra, mas ensaie sabendo qual abre.

E na C01 de demonstração a MET-11 do departamento do gestor é inconclusiva de propósito, porque a carga de utilidade cobre só `C01-D05`. É isso que faz a `ML-G01` dele disparar. Se alguém completar essa cobertura antes da banca, a cena para de funcionar.
