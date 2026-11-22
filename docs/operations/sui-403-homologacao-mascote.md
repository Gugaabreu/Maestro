# SUI-403 — Homologação do mascote no painel de colaborador

Em 22/11/2026, a candidata local da branch `SUI277-SUI403` sobre `9b92a1d3` foi homologada com frontend, BFF, backend e PostgreSQL 16 isolados. O Flyway aplicou a V46 e a [exportação da SUI-391](../../scripts/environment/seed-variantes-aprendizado-demo.sql) forneceu a variante real `GERADA` da ML-P01. As duas contas sintéticas tinham sua própria ocorrência de segurança elegível.

## Entrada e comportamento

No painel do colaborador, o botão **Aprender com o Maestro** abre o balão do Batuta. Uma oferta nova mostra **Entender**. Uma oferta em andamento mostra **Retomar lição**. **Agora não** grava a dispensa. O link **Ver catálogo e histórico** mantém o acesso às lições por pedido.

O mesmo componente de lição atende o modal e a rota de catálogo. O servidor registra a teoria quando a pessoa aceita a oferta, armazena o progresso e confirma a dispensa. Ao fechar o modal, o foco volta ao mascote e a lista é consultada novamente. Enquanto uma ação está sendo gravada, o modal preserva a jornada aberta.

## Evidências

| Cenário em Edge | Resultado observado |
| --- | --- |
| Aceite e conclusão da ML-P01 pelo mascote | O modal exibiu a origem gerada. O PostgreSQL guardou quatro etapas, um desafio reprovado seguido de um aprovado, nota 5 e estado `CONCLUIDA`. |
| Dispensa e recarga do painel | O backend respondeu HTTP 204. A sugestão deixou de aparecer após a recarga. O banco registrou `DISPENSADA`, com zero etapas. |
| Viewport estreita e teclado | A abertura por Enter, o balão acima dos filtros sem sobreposição, o modal contido na largura de 390 px e o retorno do foco com Esc foram verificados no mesmo fluxo. O restante do percurso foi executado em 1280 px. |

O Playwright concluiu **2 testes** em 39,1 s. O banco registrou zero chamadas ao gateway de IA. A suíte do frontend passou com **190 testes** (`npm test -- --pool=threads --maxWorkers=4`). O build de produção e os **69 testes do BFF** também passaram.

## Reprodução

Em um ambiente isolado com a exportação aplicada e as contas sintéticas já provisionadas, use o comando `npm run test:e2e:aprendizado` em `frontend` com as [variáveis da homologação existente](sui-392-homologacao-microlearning.md). Use `SUI403_EXPECTED_LESSON_ORIGIN=GERADA` para conferir a procedência na tela e `SUI403_DISMISS_TEST_EMAIL` para incluir a dispensa com uma conta separada provisionada com a mesma senha de teste. Mantenha as credenciais na sessão local. O [roteiro padrão da SUI-392](sui-392-homologacao-microlearning.md) continua utilizável com a própria lição curada de teste.

## Pendências do card

As jornadas de gestor e admin da empresa dependem da oferta autorizada, do progresso e da dispensa em seus contratos de backend. A validação visual da experiência com UX ainda precisa ser registrada para fechar a SUI-403.
