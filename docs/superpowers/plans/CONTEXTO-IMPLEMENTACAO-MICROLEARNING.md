# Contexto para implementar o microlearning do Maestro

> **Leia este arquivo primeiro.** Ele diz o que construir, o que já foi decidido, em que ordem trabalhar e por onde começar.
> **Data:** 19/11/2026 · **Apresentação:** 24/11/2026

---

## 1. O que está sendo construído

Um módulo novo no backend — `aprendizado` — que oferece lições curtas de microlearning quando o Maestro detecta um sinal no uso de IA, ou quando a pessoa pede. Cada lição tem quatro passos fixos: teoria, conceito, prática e desafio. O desafio é corrigido por rubrica determinística e o resultado mostra quais critérios foram atendidos.

Não é uma biblioteca de cursos. É um tutor reativo: a ocorrência revela a competência ausente, e o Maestro ensina a técnica que resolve aquela ocorrência.

## 2. Documentos, na ordem de leitura

| # | Documento | Para quê |
| --- | --- | --- |
| 1 | `docs/product/microlearning-maestro.md` | **A especificação.** Catálogo, gatilhos, avaliação, matriz de acesso. É a fonte da verdade do comportamento |
| 2 | `docs/superpowers/plans/2026-11-18-microlearning-aprendizado-backend.md` | **O plano.** 17 tarefas com teste primeiro, assinaturas exatas e ordem de execução |
| 3 | `docs/architecture/adr/ADR-010-modulo-aprendizado.md` | A decisão arquitetural e seus critérios de conformidade |
| 4 | `docs/product/corpus-microlearning.md` | Formato do conteúdo curado (SUI-390) — necessário na fase C |
| 5 | `docs/product/personalizacao-licoes.md` | Geração por IA (SUI-391) — necessário só na fase E |

Os documentos 1 e 2 bastam para começar. Leia os dois antes da primeira linha de código: o plano argumenta a partir da especificação e sozinho perde as justificativas.

## 3. Regras que não se negociam

Quebrar qualquer uma destas invalida a entrega, mesmo com tudo funcionando.

1. **Nenhum texto de prompt ou resposta de usuário é persistido** — nem em tabela, log, trilha de auditoria ou mensagem de erro. O texto do desafio é avaliado em memória e só o resultado estruturado é gravado. É a ADR-007 e é o que a banca vai conferir.
2. **O escopo nunca vem do cliente.** Empresa, funcionário e departamento saem do JWT e dos vínculos persistidos. O cliente pode dizer *qual tela* abriu, nunca *de quem* são os dados.
3. **Ausência de dado nunca vira zero.** Métrica `INCONCLUSIVO` não dispara lição nem aparece como 0.
4. **As fronteiras do Spring Modulith.** `aprendizado` depende de `metricas::api`, `governanca::api`, `gatewayia::api`, `organizacao::api` e `identidade::api`. Nada além. O build valida.
5. **Nenhum limiar inventado entra em vigor.** Os valores 85 % e 1.200 tokens são propostas não calibradas e as regras que os usam nascem com `ativo = false`.
6. **Supressão de grupos pequenos:** piso de cinco, aplicado ao denominador de cada estatística publicada.

## 4. Decisões já tomadas — não reabrir

Estas foram discutidas, decididas e algumas já estão em produção. Reabri-las custa tempo que não existe.

| Decisão | Onde está |
| --- | --- |
| Lição gerada por técnica × perfil, não por pessoa. 21 variantes | Spec, 6.5 |
| Gatilhos lidos de dado já persistido. Sem eventos de domínio | Spec, 7.2 |
| Avaliação de gatilho sob demanda, na chamada de `GET /ofertas`. Sem agendador | Spec, 7.4 |
| Recuperação determinística por metadado. Sem busca vetorial | Spec, 7.3 |
| Geração atribuída ao tenant de plataforma `MAESTRO`, nunca a uma empresa | Spec, 8.3 |
| Avaliação do desafio determinística na fase 1. LLM só na fase 2 | Spec, 6.2 |
| `ML-P02` e `ML-P03` por pedido; mecanismo de indicador implementado, regras inativas | Spec, 5.4 |
| Nota de utilidade da lição fora da MET-11 | Spec, 9 |
| Política da empresa injetada na leitura, não no texto gerado | Spec, 6.5 |

## 5. Ordem de execução

Não siga a numeração das tarefas. Siga as fases — elas fecham primeiro o que a apresentação mostra.

| Fase | Tarefas | Ao fim disso você tem |
| --- | --- | --- |
| **A** | 1 a 4 | Módulo declarado, tabelas, persistência |
| **B** | 5 a 11 | Oferta, lição, desafio, agregados funcionando |
| **C** | 13 | Corpus semeado — já dá para ver lição de verdade |
| **D** | 15, 16, 17 | OpenAPI, BFF e jornada no navegador — **a cena da demonstração** |
| **E** | 12 | Geração por IA; entra na demo se validada até 21/11 |
| **F** | 14 | ADR, C4 e fechamento dos gates |

A fase E é a única com contingência já decidida: sem ela, a demonstração usa as lições curadas e identifica a origem na tela.

## 6. Ambiente e comandos

```bash
# branch
git checkout -b SUI392-microlearning-jornada

# backend
cd backend
./mvnw test                                   # suíte comum, H2
./mvnw verify                                 # + JaCoCo e os gates
./mvnw verify -Ppostgres-integration          # esquema no PostgreSQL

# bff
cd bff && node --test

# frontend
cd frontend && npx playwright test aprendizado
```

**Gates obrigatórios para integrar na `main`:** linhas ≥ 86 %, branches ≥ 90 %, complexidade ciclomática ≤ 10 por método, delta de tolerância zero no Jenkins. Cobertura abaixo do gate não entra, então teste junto, não depois.

**Convenções:** commits `feat(aprendizado): ...`, `test(aprendizado): ...`, `docs(arquitetura): ...`. Sem commit direto na `main`. Merge por PR com aprovação de outro integrante. Domínio e documentação em português; tabelas e colunas em inglês.

**Migrations:** a partir de **V38**. As V29 e V33 não existem — a sequência tem buracos, o que é aceito pelo Flyway, mas confira antes de numerar.

## 7. Por onde começar agora

**Tarefa 1 do plano.** Ela cria o `package-info.java` com `@ApplicationModule`, a migration V38 com as três tabelas do catálogo, e atualiza a matriz de dependências em `backend-structure.md`.

O primeiro passo é escrever o teste que falha — o da matriz de dependências permitidas. Rode, veja falhar, depois implemente. O plano traz o teste pronto.

Uma correção que entra junto: `backend-structure.md` diz que `metricas` depende só de `organizacao::api`, mas o `package-info.java` do módulo declara `organizacao::api` e `identidade::api`. A documentação está defasada.

## 8. O que ainda não existe e você vai sentir falta

- **O conteúdo das lições.** Os treze YAML da SUI-390 não foram escritos. Até a fase C você trabalha com fixtures. Para a jornada no navegador da Tarefa 17, precisa de pelo menos a `ML-P01` escrita de verdade.
- **Porta de leitura de alertas por usuário.** A Tarefa 6 pode precisar de um método a mais no named interface `api` do gateway. Confirme no `AlertasFinOpsUseCase` antes de assumir qualquer coisa. Cuidado com a confusão de nomes: o alerta de **orçamento** vem de `ConsultarAlertasFinOpsUseCase`, em `governanca`; o de **política de risco**, do `gatewayia`.
- **As cenas do gestor e do administrador.** São SUI-404 e SUI-405, e o mascote é SUI-403. A demonstração precisa dos quatro cards, não só da SUI-392.

## 9. Se algo no plano parecer errado

Pergunte antes de decidir sozinho. O plano carrega decisões que custaram discussão, e várias foram corrigidas depois de conferir o repositório — três afirmações minhas estavam erradas e só apareceram na verificação. Se uma assinatura, um nome de coluna ou uma regra não fizer sentido contra o código real, é provável que o plano esteja desatualizado, não o código.
