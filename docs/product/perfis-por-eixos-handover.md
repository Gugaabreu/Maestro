# Perfis por eixos (4 perfis) — estado da implementação

Documento de passagem. Descreve o que foi decidido, o que está pronto, o que
foi verificado e o que falta. Escrito em 2026-11-20.

## O que mudou e por quê

O produto tinha 2 perfis (P01 e P02) vindos de um k-means sobre três features:
`tokens_per_request_3m`, `distinct_tools_3m` e `success_rate_3m`. A proposta
original era chegar a 8 perfis. **Os 8 não se sustentam nos dados** e foram
descartados com evidência:

- O `candidate_report.csv` da SUI-376 já mostrava que todo k-means com 4 ou 5
  grupos produz um grupo degenerado de 6 a 11 pessoas.
- Com 3 eixos cortados, 4 dos 8 perfis ficam abaixo de 30 pessoas — o mínimo
  que o próprio pipeline exige (`if selected.smallest_group < 30: raise`).
- Na C01, que é a única empresa destravada, 2 dos 8 perfis ficavam vazios e 90%
  das pessoas caíam em apenas dois.

A `success_rate_3m` foi removida do modelo: ela é ruído. Acompanhando as mesmas
pessoas entre a primeira e a segunda metade do período, 49,6% trocam de lado —
praticamente cara ou coroa. Os centróides confirmam (P01 = 0,9536 e P02 =
0,9493, indistinguíveis).

**Decisão: 4 perfis, 2 eixos.**

| Sigla | Instrumento | Significado |
| --- | --- | --- |
| ER | Violoncelo | pedidos mais longos; uso distribuído em mais dias |
| EL | Harpa | pedidos mais longos; uso concentrado em menos dias |
| BR | Violino | pedidos mais curtos; uso distribuído em mais dias |
| BL | Flauta | pedidos mais curtos; uso concentrado em menos dias |

Eixos: `tokens_per_request_3m` (E/B) e `active_days_3m` (R/L). São o par menos
redundante entre as features estáveis (Spearman -0,238).

Corte: **quebra natural (KMeans 1D) dentro de cada empresa e período**, com
queda para o corte de referência do desenvolvimento quando a coorte tem menos
de 30 elegíveis. Um corte global fixo apodrece — na C01 o menor perfil cai de
33 pessoas em 2025-08 para 8 em 2026-07 por deriva da população. O corte na
mediana foi descartado porque força 50/50, o que seria distribuição forçada.

Consequência do corte por empresa: **o perfil é relativo à própria empresa**.
A pessoa pode mudar de perfil porque a empresa mudou em volta. Na prática é
estável: 6,8% trocam entre períodos consecutivos.

Os nomes são instrumentos justamente para não sugerir hierarquia. Nenhum perfil
vale mais que outro, conforme o princípio já escrito em
`docs/product/perfil-continuo-uso-ia.md`.

## O que está pronto

### Pipeline — `sprints/Sprint4/SUI-376/profile_pipeline.py`

Modo novo, aditivo. O k-means continua intacto e publicável.

- `AXES_MODEL_VERSION = "sui376-eixos-2.0.0"`
- Comandos novos: `train-axes` e `score-axes`
- Correção de uma linha em `feature_matrix`: `to_numpy(dtype=float, copy=True)`.
  Sem isso a função quebra com qualquer conjunto de 2 features do mesmo tipo
  (pandas 3 devolve array somente-leitura). Os conjuntos antigos têm 3+, por
  isso nunca apareceu.
- Artefatos em `SUI-376/output/`: `model_axes.joblib`, `axes_cuts.csv`,
  `axes_assignments.csv` e os três JSON.

### Banco — `backend/src/main/resources/db/migration/V41__permitir_perfis_por_eixos.sql`

Recria `ai_usage_profile_snapshots` com `active_days_3m` e as 4 siglas novas.
Recriar foi necessário porque a V34 criou as três CHECK **sem nome**, e apagar
restrição anônima não é portável entre PostgreSQL e H2. As restrições agora têm
nome. Nenhuma FK aponta para a tabela, então a recriação é segura. As linhas
existentes são copiadas antes da troca.

A CHECK nova garante que cada linha pertence a exatamente uma geração: ou às
features do k-means, ou às do modelo por eixos, ou a nenhuma quando não há
perfil.

### Publicação — `sprints/Sprint4/SUI-377/publicar_perfis_eixos.py`

Espelha o `publicar_perfis.py`: mesma transação, mesma recusa a substituir
atribuições já publicadas, mesma verificação de hash do artefato.

### Java — 5 arquivos em `backend/.../dashboards/`

- `ConsultarPerfisIaUseCase`: `AXES_MODEL_VERSION`, `perfisPublicados()`,
  `nomeDoPerfil()`, `instrumentoDoPerfil()`; `Inferencia` ganhou `activeDays`
- `PerfisIaRepositoryJdbc`: lê `active_days_3m`
- `ConsultarPerfisIaService`: `distribuir()` e `perfilPredominante()` genéricos
- `CatalogoRecomendacoesPiloto`: 4 orientações, evidências só com as features
  que existem, contagem de grupos pela geração
- `PerfisIaController`: `nome()` passou a consultar o catálogo único (antes
  lançava exceção para qualquer perfil fora de P01/P02); resposta ganhou
  `profile_instrument` e `active_days_3m`

### BFF — `bff/src/infrastructure/metricsApiClient.js`

O BFF validava os perfis por conta própria e rejeitava tudo fora de P01/P02.
Pior: exigia que o perfil predominante tivesse mais de 50%, o que com 4 perfis
quase nunca acontece. A regra foi generalizada para **mais de 1/N** — com dois
perfis continua sendo mais de metade, com quatro é mais de um quarto. Os campos
novos só entram quando o backend os envia, então uma resposta da geração
anterior continua válida sem alteração.

## O que foi verificado

| Camada | Como | Resultado |
| --- | --- | --- |
| Reprodução do k-means | retreino contra o artefato publicado | ARI 1,0; 462/251 idênticos |
| Pipeline | `python -m unittest discover -s tests` | 23 testes passando |
| Estabilidade dos eixos | semente, subamostra, escalador | escalador 100%, onde o k-means falha |
| Migration | PostgreSQL 16 real | 5 inserções válidas aceitas, 10 inválidas barradas, dados preservados |
| Publicação | ponta a ponta no PostgreSQL | 4 perfis gravados, trava de imutabilidade funcionando |
| BFF | `npm test` | 59 testes passando (51 antigos + 8 novos) |

## Atualização de 2026-11-21

### Verificado nesta rodada

| Camada | Como | Resultado |
| --- | --- | --- |
| Backend | `mvn test` completo | 976 testes passando (965 antigos + 11 novos) |
| Migration no H2 | Flyway nos testes, modo PostgreSQL | V38 aplicada; CHECK barra 7 misturas inválidas |
| Ensaio da virada | `MODEL_VERSION` trocado numa **cópia** do backend | nenhuma rota quebra; recomendação agregada funciona com 4 grupos |
| BFF | `npm test` | 62 testes passando (3 novos) |
| Frontend | `vitest run` + `tsc -b` | 167 testes passando (161 antigos + 6 novos); tipos sem erro |
| Tela do colaborador | navegador, API de mentira, desktop e 375 px | 4 perfis, tema por instrumento, mapa 2×2, sem rolagem lateral |

### O que mudou nesta rodada

- **Backend:** `ConsultarPerfisIaService.distribuir` e `perfilPredominante` ganharam
  uma sobrecarga que recebe a versão do modelo. As antigas delegam com
  `MODEL_VERSION`, então o comportamento não mudou. Testes novos em
  `PerfisPorEixosTests` (9) e `PerfisIaEndpointTests` (2).
- **BFF de recomendações (`projectAiRecommendations.js`):** era um bloqueio
  escondido. Aceitava só P01/P02 e só as evidências do k-means; depois da virada,
  as recomendações sumiriam da tela. Agora aceita as duas gerações e recusa
  misturar features ou perfis de gerações diferentes.
- **Frontend:**
  - `services/aiProfiles.ts` é o catálogo único de títulos e instrumentos.
  - Página do colaborador: título com o instrumento, tema de cor por
    instrumento, cartão "Frequência de uso" (dias com uso) e o aviso de que o
    perfil é relativo à empresa.
  - Gráfico: para os 4 perfis, vira um mapa 2×2 com o quadrante da pessoa. Os
    cortes mudam por empresa e mês e não chegam ao frontend, então o mapa mostra
    o quadrante, não uma escala.
  - Painel do gestor e do admin: instrumento nos grupos e no predominante, texto
    do resumo pessoal por eixos e texto de empate que não supõe 2 perfis.
  - Recomendações: rótulos de `active_days_3m` e das participações dos 4 perfis.

**Correção do que foi dito antes:** `CatalogoRecomendacoesPiloto.agregado` **não**
precisa de ajuste. Ele compara o número de grupos com os perfis da versão ativa,
então segue certo depois da virada. O ensaio confirmou.

## A chave foi virada (2026-11-21)

`ConsultarPerfisIaUseCase.MODEL_VERSION` agora é `AXES_MODEL_VERSION`
(`sui376-eixos-2.0.0`). A geração anterior ganhou o nome
`KMEANS_MODEL_VERSION`; as linhas dela continuam no banco, mas a API não as
serve mais.

- **Testes do backend migrados.** O fixture principal de `PerfisIaEndpointTests`
  grava a geração por eixos (P01 virou BL e P02 virou ER), e um helper
  `snapshotKmeans` cobre a geração antiga. O teste da chave foi invertido: agora
  verifica que as linhas do k-means **não** aparecem na API.
  `PerfilPredominanteTests` passou a usar a versão k-means explicitamente.
- **Mudança de comportamento:** nenhum perfil por eixos recebe "Explorar o
  catálogo" como primeira ação, porque os eixos não medem ferramentas. O catálogo
  vem em segundo lugar para todos.
- **OpenAPI (`perfis-ia-v1.yaml`):** siglas BL/BR/EL/ER, `profile_instrument` e
  `active_days_3m`. As features do k-means foram marcadas como nulas na geração
  por eixos.

## Ambiente Docker atualizado (2026-11-21)

- **Backup antes de mexer:** `backups/antes-perfis-eixos-2026-11-21.sql`. São só
  os dados de `ai_usage_profile_snapshots`, `ai_recommendation_batches` e
  `ai_recommendation_snapshots`.
- **Backend reconstruído** (`docker compose --env-file backend/.env up -d --build --no-deps backend`).
  A V38 rodou no Postgres 17 do Docker, e as 4.838 linhas do k-means foram
  preservadas.
- **Perfis por eixos gravados:** `publicar_perfis_eixos.py --through-period 2026-07-01`,
  4.838 linhas de 2025-06 a 2026-07. Em 2026-07: Violino 111, Violoncelo 63,
  Flauta 56, Harpa 44 e 89 sem perfil.
- **Recomendações republicadas para 2026-07** (publicação 3, 348 snapshots, 277
  ligados ao modelo por eixos). Foi uma execução avulsa do backend com
  `MAESTRO_RECOMMENDATIONS_PUBLISH=true`. Esse container não encerra sozinho
  (o mesmo acontece com `initial-data`); pare-o quando aparecer
  "Publicação SUI-315 concluída".
- **BFF reconstruído** com o código que aceita os 4 perfis.

## Novo design da página do colaborador

A referência foi a prévia feita no Lovable. Lá havia 8 perfis em 3 eixos; aqui
ficaram os 4 perfis e os 2 eixos que os dados sustentam. Os instrumentos batem
com os da referência: Harpa = E·L, Violoncelo = E·R, Violino = B·R e Flauta = B·L.

- Uma paleta só, a da referência (azul-petróleo, laranja "flame", amarelo "sun"
  e teal), com fundo papel. A cor não muda por perfil, para não sugerir
  hierarquia.
- "Oi, Ana! Você é… **Violino**", com hashtags e a ilustração do instrumento sob
  o holofote. As ilustrações vieram do projeto Lovable e estão em
  `pages/collaborator/maestro/InstrumentIllustration.tsx`.
- "Seu jeito de tocar" com os 2 eixos. O marcador mostra **o lado**, não uma
  escala, porque os cortes são por empresa e mês e não chegam ao frontend.
- Também na página: ritmo dos últimos 30 dias da janela, orquestra de
  ferramentas (descritiva, fora do cálculo do perfil), timbre, duetos e
  contraste. Sem perfil, a página mostra o palco "quase lá no palco".
- Ficaram de fora, porque os dados não existem: o "% da empresa toca este
  instrumento" (o colaborador não acessa a distribuição) e a trilha de
  microlearning.
- Saíram os componentes de gráfico antigos (mapa 2×2, cluster, ritmo semanal,
  ToolShare). Os indicadores que não entram no perfil foram para "Outros
  indicadores da janela".

## Fronteiras dos eixos (2026-11-21)

Cada eixo da tela do colaborador mostra **a fronteira da empresa** e a que
distância a pessoa está dela ("Você está 2% acima").

- **Banco:** a V39 cria `ai_usage_profile_axis_cuts`, com um corte por empresa,
  mês, versão e eixo. O valor fica na escala original (tokens e dias), já sem a
  transformação `log1p` do pipeline.
- **Publicação:** `publicar_perfis_eixos.py` passou a gravar os cortes de
  `SUI-376/output/axes_cuts.csv` na mesma transação dos perfis, com a mesma trava
  contra substituição. Meses sem ninguém elegível não têm corte.
- **API:** a resposta pessoal ganhou `tokens_per_request_3m_boundary` e
  `active_days_3m_boundary`. Os dois vêm nulos sem perfil ou sem corte
  publicado. O BFF valida e repassa esses campos.
- **Tela:** a fronteira fica no meio da régua, e o marcador se afasta dela em
  escala logarítmica (a do modelo): quatro vezes ou um quarto da fronteira já
  ficam na ponta. O marcador cai sempre do lado em que a pessoa foi
  classificada.
- **Docker:** V39 aplicada e 24 cortes gravados (2025-08 a 2026-07). Em
  2026-07, a fronteira é de 717,8 tokens por pedido e 43,6 dias.
- O cartão do instrumento passou de laranja para `--m-teal`.

## Ciclo de atualização da SUI-401 (2026-11-23)

O banco local não tinha eventos C01 de agosto a outubro de 2026; havia dados até
julho e uma fixture separada de novembro, que não cobre três meses completos.
Foi criada uma fixture sintética determinística e aditiva para a janela
**01/08/2026 a 31/10/2026**, sem remover ou atualizar eventos existentes.

- `scripts/environment/sui401-profile-refresh-demo.sql` gera 12.501 eventos;
  `Apply-Sui401ProfileDemo.ps1` aplica a carga no PostgreSQL local.
- `sprints/Sprint5/SUI-401/exportar_painel_c01.sql` extrai o painel agregado;
  `registrar_procedencia_painel.py` vincula o painel à janela completa por hash.
- `profile_pipeline.py score-axes-refresh` valida a procedência e aplica a
  versão ativa `sui376-eixos-2.0.0`; não retreina nem altera as features.
- A inferência gerou 363 linhas, 336 elegíveis e 27 vínculos inativos sem perfil.
  Os cortes naturais foram calculados com 336 pessoas e a distribuição ficou
  ER 80, EL 85, BR 85 e BL 86.
- `publicar_perfis_eixos.py --refresh-dir` publicou 363 snapshots e dois cortes
  em uma transação. Julho foi preservado. Reaplicar fixture e publicação
  retornou `INSERT 0 0`.
- Entre as 274 pessoas perfiladas em julho e outubro, 209 mudaram de sigla. A
  variação é da carga sintética construída para cobrir os quatro perfis; não é
  uma medição de comportamento real. Outubro não tem histórico insuficiente;
  julho conserva quatro registros nesse estado.
- Há quatro testes novos da SUI-401 e treze testes do pipeline por eixos
  passaram. O passo a passo e os limites estão em `sprints/Sprint5/SUI-401/`.

## O que falta

1. **Decisão de produto (opcional):** se algum instrumento deve voltar a receber
   o catálogo como primeira ação.
2. **Republicar recomendações de outros meses**, se quiser sugestões além de
   2026-07. A SUI-401 atualizou os snapshots de perfil, não o lote de
   recomendações da SUI-315.
3. **Commitar.** As mudanças da SUI-401 estão no working tree; ainda não há
   commit nem pull request.

## Armadilhas

- **A pasta `sprints/` não está no git.** De todos os arquivos dentro dela, só
  um é rastreado. Não está no `.gitignore` — nunca foi adicionada, provavelmente
  porque tem 257 MB de CSV e bancos. O pipeline e o script de publicação ficam
  fora do histórico. Se for versionar, versione só o código e os JSON pequenos,
  com regra de ignorar os dados pesados.
- **Os arquivos do repositório usam CRLF.** Gravar com LF faz o git acusar o
  arquivo inteiro como reescrito.
- Dois `INSERT INTO ai_usage_profile_snapshots` em `PerfisIaEndpointTests`
  dependiam da ordem das colunas e foram corrigidos para listar as colunas.
- A trava de empresa (`DEMO_COMPANY = "C01"` mais o perfil `homologacao`) foi
  mantida de propósito. O modelo classifica as outras empresas; é a API que se
  recusa a mostrar. Abrir isso é decisão de produto separada.
