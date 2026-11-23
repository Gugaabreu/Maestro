# SUI-403 — mascote como ponto de entrada do microlearning

> **Depende de:** SUI-389, SUI-392 · **Usado por:** cenas de prompts, gráficos e decisão
> **Data:** 22/11/2026 · **Apresentação:** 24/11/2026

**Objetivo:** um componente único do mascote, fixo no canto inferior direito, que sinaliza quando há lição para a tela e abre a jornada sem interromper o trabalho. Montado nos painéis de colaborador, gestor e administrador.

**Decisão de formato:** três estágios — mascote, balão, jornada. Canto inferior direito, fixo na viewport, montado por página.

---

## Por que três estágios

Um modal direto cobre o gráfico, e a lição de interpretação fala sobre o gráfico. Um balão só não cabe os quatro passos com caixa de texto. Então:

| Estágio | O que é | Onde |
| --- | --- | --- |
| 1 | Mascote com sinal de lição disponível | Fixo, canto inferior direito |
| 2 | Balão com a teoria em duas ou três linhas, botões **Entender** e **Agora não** | Abre do mascote, para cima e à esquerda |
| 3 | Jornada completa: teoria, conceito, prática, desafio | Modal centrado |

O balão é o que acompanha a leitura do gráfico. A jornada é tarefa focada e merece o modal.

## O que já existe e será reaproveitado

- `LearningLesson.tsx` — os quatro passos, desafio, avaliação por critério e nota. **Já é agnóstico de perfil**: importa só `services/aprendizado` e recebe a lição por prop.
- `services/aprendizado.ts` — as oito operações, também sem noção de perfil.
- `useModalFocus(onClose)` — devolve `containerRef`, prende o foco e o devolve ao elemento de origem.
- Imagens em `public/`: `maestro-mascote.png`, `mascote-batuta-joy.png`, `mascote-batuta-trophy.png`.
- `AppShell` não tem rodapé, elemento fixo nem `z-index` concorrente. O canto inferior direito está livre.

**A dispensa não precisa de nada no frontend.** O backend marca `DISPENSADA` e as regras de fadiga impedem a reoferta no período. O critério "não reaparece a cada navegação" é cumprido relendo do servidor — o que também atende o critério de não guardar progresso localmente.

## Restrições

- O frontend não decide qual lição mostrar. Ele envia a tela e exibe o que o backend devolver.
- Nenhum estado de progresso em `localStorage` ou `sessionStorage`.
- Acessível por teclado: foco gerenciado, `Esc` fecha, foco volta ao mascote, texto alternativo nas imagens.
- Em tela pequena não cobre gráfico nem controle.
- O personagem é o Batuta, não um ícone de balão de conversa. A posição é de widget; a identidade não.

## Review focus

1. **Mascote em tela sem lição.** Não deve ocupar espaço nem anunciar nada; some ou fica inerte sem sinal.
2. **Oferta dispensada e nova navegação.** Voltar ao painel não pode ressuscitar a mesma lição.
3. **Erro do backend.** Falha ao carregar oferta não pode quebrar o painel nem deixar o mascote em estado de carregamento permanente.
4. **Duas instâncias.** Se alguma rota montar dois painéis, não pode haver dois mascotes sobrepostos.
5. **Foco ao fechar.** Fechar o balão ou o modal devolve o foco ao mascote, não ao topo da página.

---

## T1 — Backend: telas de gestor e administrador

**Bloqueia todo o resto.** Hoje `POST /ofertas/contextuais` tem `required: [tela]` e o enum `Tela` tem um único valor, `PAINEL_COLABORADOR`. O mascote nos painéis de gestor e admin não teria o que enviar.

**Arquivos:** validação do enum no backend; `aprendizado-v1.yaml`; `docs/api/aprendizado.md`; migration de seed com a regra de gatilho.

- [ ] **Teste que falha**

```java
@Test void telaDeGestorEhAceita() { }
@Test void telaDeAdminEhAceita() { }
@Test void telaDesconhecidaRetornaQuatrocentos() { }
@Test void ml_g01_ofertadaAoGestorQuandoPainelTemMetricaInconclusiva() { }
@Test void ml_i02_ofertadaAoAdminPorOcorrenciaIndependenteDaTela() { }
```

- [ ] **Implementar:** acrescentar `PAINEL_GESTOR` e `PAINEL_ADMIN` ao enum, à validação e ao contrato. Seed com a regra de gatilho `TELA` da `ML-G01` para o painel do gestor. A `ML-I02` já dispara por `OCORRENCIA` e não depende da tela — mas a chamada precisa de uma tela válida para ser aceita.

- [ ] **Rodar:** `./mvnw test -Dtest='*aprendizado*'` e o teste de contrato.

- [ ] **Commit:** `feat(aprendizado): aceitar telas de gestor e administrador`

## T2 — Mover a jornada para um componente compartilhado

- [ ] Mover `pages/collaborator/LearningLesson.tsx` para `components/learning/LearningLesson.tsx` e ajustar os imports em `CollaboratorLearning.tsx`.
- [ ] Rodar a suíte do frontend e confirmar que nada mais referencia o caminho antigo.
- [ ] **Commit:** `refactor(frontend): mover a jornada de licao para components/learning`

Mudança de localização apenas. Nenhuma alteração de comportamento, nenhum teste novo.

## T3 — Mascote e balão

**Arquivos:** `components/learning/MaestroMicrolearning.tsx` e `.test.tsx`

**Props:** `{ tela: 'PAINEL_COLABORADOR' | 'PAINEL_GESTOR' | 'PAINEL_ADMIN' }`

**Estados, que são os cinco do card:**

| Estado | Mascote | Balão |
| --- | --- | --- |
| Sem lição | Inerte, sem sinal | Não abre |
| Lição disponível | Com sinal | Teoria resumida, **Entender** e **Agora não** |
| Em andamento | Com sinal | Retomar a lição |
| Concluída | Sem sinal | Não abre |
| Erro | Inerte, sem sinal | Não abre; o painel não quebra |

- [ ] **Testes que falham**

```tsx
test('sem oferta, o mascote nao exibe sinal e o balao nao abre')
test('com oferta, o mascote exibe sinal e o balao traz a teoria resumida')
test('oferta iniciada mostra retomar')
test('oferta concluida nao exibe sinal')
test('erro ao carregar nao quebra o painel nem deixa carregando para sempre')
test('agora nao chama a dispensa e fecha o balao')
test('o balao fecha com Esc e devolve o foco ao mascote')
test('a imagem do mascote tem texto alternativo')
test('nao grava nada em localStorage nem sessionStorage')
```

- [ ] **Implementar.** No `useEffect`, chama `efetivarOfertasContextuais` com a `tela` da prop. `Agora não` chama `dispensarOferta` e recarrega. Use `useModalFocus` no balão: ele já devolve o foco à origem.

Imagens: `mascote-batuta-joy.png` com lição disponível, `maestro-mascote.png` inerte, `mascote-batuta-trophy.png` ao concluir.

**Converta as imagens antes de usar.** Elas têm de 545 KB a 1,3 MB. Para um elemento de canto isso é inaceitável — e o projeto já usa `.webp` em `public/maestro/`. Gere versões reduzidas no mesmo padrão.

- [ ] **Rodar:** `npx vitest run MaestroMicrolearning`
- [ ] **Commit:** `feat(frontend): mascote do microlearning com sinal e balao`

## T4 — Abertura da jornada

- [ ] **Testes que falham**

```tsx
test('entender abre a jornada em modal com os quatro passos')
test('o modal fecha com Esc e devolve o foco ao mascote')
test('concluir a licao atualiza o estado do mascote sem recarregar a pagina')
```

- [ ] **Implementar.** `Entender` chama `consultarLicao` e renderiza `LearningLesson` dentro de um `role="dialog"` com `useModalFocus`. Ao fechar, recarrega as ofertas para refletir o novo estado.

- [ ] **Commit:** `feat(frontend): abrir a jornada de licao a partir do mascote`

## T5 — Montagem nos três painéis

- [ ] Montar `<MaestroMicrolearning tela="PAINEL_COLABORADOR" />` em `CollaboratorDashboard.tsx`, `PAINEL_GESTOR` em `ManagerDashboard.tsx` e `PAINEL_ADMIN` em `AdminDashboard.tsx`.

**Por página, não no `AppShell`.** Cada painel passa a sua tela, e o mascote não aparece no login nem nas telas de cadastro do admin, onde não há lição.

- [ ] **Teste:** cada painel renderiza exatamente um mascote, com a tela correta.
- [ ] **Commit:** `feat(frontend): integrar o mascote aos tres paineis`

## T6 — Tela pequena

- [ ] **Teste:** em viewport estreita, o mascote encolhe para ícone e o balão não sobrepõe gráfico nem controle.
- [ ] **Implementar.** Abaixo do ponto de corte, o balão vira faixa abaixo do conteúdo ou abre direto o modal. Nos dois casos deixa de sobrepor.
- [ ] **Commit:** `feat(frontend): ajustar o mascote em telas pequenas`

## T7 — Validação de UX e evidência

- [ ] Sessão com a Betina nos três painéis: posição, contraste, texto do balão e o percurso por teclado.
- [ ] Registrar o resultado em `docs/operations/`, no padrão das homologações da SUI-392 e da SUI-391.
- [ ] Rodar `npm test` e o build no frontend, e `./mvnw verify` no backend.

A cobertura de branches está com pouca margem sobre o gate. Testes entram junto com o código, não depois.

---

## Ordem

T1 → T2 → T3 → T4 → T5 → T6 → T7

A T1 é a única que bloqueia. A T6 é a primeira a cortar se o tempo apertar — a apresentação é em tela grande.

## O que isso destrava além do card

Com a T1 e a T5, as três cenas do roteiro passam a ter jornada de verdade: colaborador com a variante gerada da `ML-P01`, gestor com a `ML-G01` curada, administrador com a variante gerada da `ML-I02` — que hoje está publicada no banco e sem tela para aparecer.
