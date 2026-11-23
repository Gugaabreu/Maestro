# SUI-403 — Homologação do mascote nos painéis do Maestro

Em 22/11/2026, a candidata local da branch `SUI277-SUI403` sobre `9b92a1d3` foi homologada com frontend, BFF, backend e PostgreSQL 16 isolados. O Flyway aplicou as migrations até a V46 e a [exportação da SUI-391](../../scripts/environment/seed-variantes-aprendizado-demo.sql) forneceu a variante real `GERADA` da ML-P01. As duas contas sintéticas tinham sua própria ocorrência de segurança elegível. A extensão para gestor e administrador acrescenta a V47, que ativa os dois gatilhos de painel.

## Entrada e comportamento

No painel do colaborador, o botão **Aprender com o Maestro** abre o balão do Batuta. Uma oferta nova mostra **Entender**. Uma oferta em andamento mostra **Retomar lição**. **Agora não** grava a dispensa. O link **Ver catálogo e histórico** mantém o acesso às lições por pedido.

O mesmo componente de lição atende o modal e a rota de catálogo. O servidor registra a teoria quando a pessoa aceita a oferta, armazena o progresso e confirma a dispensa. Ao fechar o modal, o foco volta ao mascote e a lista é consultada novamente. Enquanto uma ação está sendo gravada, o modal preserva a jornada aberta.

## Painéis de gestor e administrador

O mesmo mascote é montado nos três painéis e envia a tela correspondente ao papel autenticado:

| Painel | Tela enviada | Contexto | Gatilho automático |
| --- | --- | --- | --- |
| Colaborador | `PAINEL_COLABORADOR` | Somente `tela` | `ML-P01` por ocorrência de segurança |
| Gestor | `PAINEL_GESTOR` | `tela`, `from` e `to` do período exibido | `ML-G01` por indicador inconclusivo no período |
| Administrador da empresa | `PAINEL_ADMIN` | Somente `tela` | `ML-I02` por alerta de orçamento ativo na competência |

A tela divergente do papel devolve `403`. Tela desconhecida, datas fora do primeiro dia do mês, janela fora de 1 a 6 meses, fim futuro ou campos extras devolvem `400`. O administrador da plataforma não recebe o mascote. Os painéis de gestor e administrador não exibem o link do catálogo, porque o catálogo por pedido continua restrito ao colaborador.

## Evidências

| Cenário em Edge | Resultado observado |
| --- | --- |
| Aceite e conclusão da ML-P01 pelo mascote | O modal exibiu a origem gerada. O PostgreSQL guardou quatro etapas, um desafio reprovado seguido de um aprovado, nota 5 e estado `CONCLUIDA`. |
| Dispensa e recarga do painel | O backend respondeu HTTP 204. A sugestão deixou de aparecer após a recarga. O banco registrou `DISPENSADA`, com zero etapas. |
| Viewport estreita e teclado | A abertura por Enter, o balão acima dos filtros sem sobreposição, o modal contido na largura de 390 px e o retorno do foco com Esc foram verificados no mesmo fluxo. O restante do percurso foi executado em 1280 px. |

O Playwright concluiu **2 testes** em 39,1 s. O banco registrou zero chamadas ao gateway de IA. A suíte do frontend passou com **198 testes** (`npm test -- --run`). O build de produção e os **71 testes do BFF** também passaram.

## Cobertura automatizada dos três painéis

A validação de 22/11/2026 foi estendida para as jornadas de gestor e administrador com testes automatizados:

| Camada | Verificação |
| --- | --- |
| Backend | Aceite de `PAINEL_GESTOR` e `PAINEL_ADMIN`, negativa de tela fora do perfil, janelas válidas e inválidas, `PLATFORM_ADMIN` sem jornada, gatilhos `ML-G01` e `ML-I02` e migração V47 idempotente. |
| BFF | Validação do contexto por painel e rejeição de corpo com campos extras, datas inválidas ou janela invertida. |
| Frontend | Uma instância por painel, tela correta enviada, janela do gestor derivada do período exibido, ausência do link de catálogo em gestor e admin, imagem com texto alternativo, largura em viewport estreita e nenhuma gravação em `localStorage` ou `sessionStorage`. |

## Reprodução

Em um ambiente isolado com a exportação aplicada e as contas sintéticas já provisionadas, use o comando `npm run test:e2e:aprendizado` em `frontend` com as [variáveis da homologação existente](sui-392-homologacao-microlearning.md). Use `SUI403_EXPECTED_LESSON_ORIGIN=GERADA` para conferir a procedência na tela e `SUI403_DISMISS_TEST_EMAIL` para incluir a dispensa com uma conta separada provisionada com a mesma senha de teste. Mantenha as credenciais na sessão local. O [roteiro padrão da SUI-392](sui-392-homologacao-microlearning.md) continua utilizável com a própria lição curada de teste.

## Aceite humano

A sessão visual de UX foi revisada por Rodrigo Neiland em 23/11/2026 no ambiente
local de demonstração. Foram conferidos posição, contraste, texto do balão e
percurso por teclado nas jornadas de colaborador, gestor e administrador.

| Data | Revisor | Perfil/cena | Decisão |
| --- | --- | --- | --- |
| 23/11/2026 | Rodrigo Neiland | Mascote nos painéis de colaborador, gestor e admin da empresa | Aprovado para apresentação |
