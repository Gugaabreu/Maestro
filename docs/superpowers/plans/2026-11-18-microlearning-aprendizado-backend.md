# Microlearning do Maestro — módulo `aprendizado` (backend) — Plano de Implementação

> **Para executores agênticos:** SUB-SKILL OBRIGATÓRIA: use superpowers:subagent-driven-development (recomendado) ou superpowers:executing-plans para implementar este plano tarefa por tarefa. Os passos usam caixas de marcação (`- [ ]`) para acompanhamento.

**Objetivo:** Construir o módulo `aprendizado` do backend, que oferta lições de microlearning a partir de ocorrências e indicadores já persistidos, entrega as lições em quatro passos, avalia o desafio sem persistir o texto submetido e publica agregados e catálogo de eficácia por perfil.

**Arquitetura:** Nono módulo de primeiro nível do monólito modular, com as quatro camadas do projeto. Os gatilhos são avaliados por leitura de dado já persistido (`metricas::api`, `gatewayia::api`, `governanca::api`), sob demanda, na chamada de `GET /ofertas` — sem eventos de domínio e sem agendador. A geração das lições pelo LLM é um passo offline, disparado por rota administrativa, que lê apenas corpus curado commitado em migration.

**Tech Stack:** Java 25, Spring Boot 4.1.1, Spring Modulith 2.1.1, Maven Wrapper, Spring Security (JWT resource server), Flyway, JDBC via `JdbcTemplate`/`JdbcClient`, JUnit 5, H2 nos testes comuns, PostgreSQL 17 no perfil `postgres-integration`, ArchUnit, JaCoCo.

**Spec:** `docs/product/microlearning-maestro.md` (v1.2). O plano argumenta a partir da especificação — os dois documentos viajam juntos e quem executa lê ambos.

**Escopo deste plano:** backend, contrato OpenAPI, BFF e a jornada do colaborador no navegador — o recorte da [SUI-392](https://icarodias1978-1786100621291.atlassian.net/browse/SUI-392). As cenas do gestor e do administrador (SUI-404, SUI-405) e o componente do mascote (SUI-403) são planos separados, e a demonstração de 24/11 precisa dos quatro cards.

---

## Global Constraints

- Pacote raiz: `espm.qsoftaigovernance.aprendizado`. Quatro camadas obrigatórias: `interfaces`, `application`, `domain`, `infrastructure`. `application` é o único named interface `api` do Modulith; classes das outras camadas são detalhe interno.
- Fluxo de dependência entre camadas: `interfaces → application → domain ← infrastructure`. O domínio não depende de Spring, Jakarta, persistência ou transporte.
- Portas de saída em `application/spi`; serviços de aplicação em `application/internal`; adaptadores em `infrastructure`.
- Dependências modulares declaradas no `@ApplicationModule`: `metricas::api`, `governanca::api`, `gatewayia::api`, `organizacao::api`, `identidade::api`. Nenhuma outra.
- Nomes de domínio, classes e documentação em português. Nomes de tabela e coluna em inglês.
- Migrations Flyway a partir de **V38** (V1–V37 já existem). Numeração sequencial, sem reuso.
- Nenhuma tabela, log, trilha de auditoria ou mensagem de erro pode conter texto de prompt, resposta de modelo ou texto submetido pelo usuário (ADR-007).
- Escopo de autorização nunca vem do cliente: empresa, funcionário e departamento são resolvidos do JWT e dos vínculos persistidos.
- Respostas de leitura retornam `Cache-Control: no-store`.
- Erros usam Problem Detail com `type`, `title`, `status`, `detail`, `codigo`, e `instance` e `traceId` quando disponíveis. Cada módulo tem seu próprio `@RestControllerAdvice` em `interfaces`.
- Gates do build, obrigatórios para integrar na `main`: linhas ≥ 86 %, branches ≥ 90 %, complexidade ciclomática ≤ 10 por método, delta de tolerância zero no Jenkins.
- Métrica em estado `INCONCLUSIVO` nunca é convertida em zero. Ausência de dado não é valor.
- "Período" e "janela de avaliação" significam o mês calendário em curso, início inclusivo e fim exclusivo, calculados em UTC.
- Branch: `feature/SUI-389-microlearning-aprendizado`. Commits no padrão `feat(aprendizado): ...`, `test(aprendizado): ...`, `docs(arquitetura): ...`. Sem commit direto na `main`; merge por PR com aprovação de outro integrante.

## Contexto do projeto para quem não viu o repositório

Padrões observados nos módulos existentes, a serem seguidos:

- **Caso de uso público:** interface em `application`, ex. `ConsultarMetricasMvpUseCase`. Implementação em `application/internal`, ex. `ConsultarMetricasMvpService`.
- **Porta de saída:** interface em `application/spi`, ex. `MetricasMvpRepository`. Adaptador em `infrastructure/persistence`, ex. `MetricasMvpRepositoryJdbc`.
- **Controller:** em `interfaces`, ex. `MetricasController`, com `@RestControllerAdvice` irmão, ex. `MetricasExceptionHandler`.
- **Exceções de aplicação:** classes próprias em `application`, ex. `ConsultaMetricasSegurancaInvalidaException`, traduzidas para Problem Detail no handler.
- **`package-info.java`** de cada módulo declara `@org.springframework.modulith.ApplicationModule(displayName = "...", allowedDependencies = {...})`.
- **Papéis RBAC:** `PLATFORM_ADMIN`, `TENANT_ADMIN`, `MANAGER`, `COLLABORATOR`. `TENANT_USER` é compatibilidade legada e não recebe acesso novo. Rotas sem regra explícita são negadas por padrão. Token ausente ou inválido → `401`; papel sem permissão → `403`; recurso fora do escopo de um `MANAGER` → `404`, para não revelar existência.
- **Base de dados:** 100 % sintética, 18 empresas, empresa de demonstração `C01`. Tabela de consumo consolidado: `ai_usage_logs`. Metadados do gateway: `ai_gateway_usage_metadata`. Eventos de segurança: `security_events`.
- **Métricas disponíveis:** MET-01 a MET-11, com estados `CONCLUSIVO` / `INCONCLUSIVO`. As usadas aqui: MET-03 tokens por chamada, MET-04 taxa de sucesso, MET-07 orçamento consumido.
- **Regra de recorrência existente:** `recorrencia-contexto-v1`, limiar de 10 chamadas por contexto (projeto + aplicação) no mês, em `ConsultarUsoRecorrente` do módulo `metricas`. **É agregada por empresa inteira e exposta apenas a `TENANT_ADMIN`; não existe recorte por colaborador.** Por isso o gatilho automático do `ML-P02` está fora da fase 1.
- **Alertas FinOps:** motor próprio avalia diariamente os dados persistidos, de forma idempotente, e gera alerta de `ORCAMENTO` com severidade de aviso a partir de 70 % e crítica a partir de 90 % do orçamento. Exposto só a `TENANT_ADMIN`; `PLATFORM_ADMIN`, `MANAGER` e `COLLABORATOR` não acessam essa versão do contrato.
- **Agendamento:** existe no backend — o motor de FinOps roda diariamente às `00:10 UTC`, configurável por `FINOPS_ALERTS_CRON` e `FINOPS_ALERTS_TIME_ZONE`. Este plano não usa agendamento, por escolha e não por ausência: a oferta só faz sentido com a pessoa presente.
- **Gateway:** `GerarRespostaIaUseCase` recebe `SolicitacaoIa` e `ContextoUsoIa`, devolve `RespostaIa` com `resultado` em `CONCLUIDA` / `RECUSADA` / `INCOMPLETA`. O adapter envia `store=false`. Entrada limitada a 50.000 caracteres e `maximoTokensSaida` a 4.096 por padrão. Violação de política gera `PoliticaVioladaException` e alerta persistido via `RegistradorAlertaGovernanca`.
- **Comandos:** `./mvnw test` para a suíte comum; `./mvnw verify -Ppostgres-integration` para os testes de esquema no PostgreSQL; `./mvnw verify` roda JaCoCo e os gates.

## Review Focus

Classes de entrada que a especificação pressupõe mas que nenhuma tarefa exercitaria por padrão. Cada linha tem o teste correspondente adicionado à tarefa que possui o código.

1. **Métrica `INCONCLUSIVO` no gatilho por indicador.** MET-04 sem cobertura não é 0 % e não pode ofertar `ML-P02`; MET-03 inconclusivo não pode ofertar `ML-P03`. Converter ausência em zero ofertaria lição a quem não usou IA. → Tarefa 7.
2. **Submissão de desafio em oferta que não aceita submissão.** Oferta `DISPENSADA`, `EXPIRADA` ou já na terceira tentativa deve recusar com erro de domínio, não gravar resultado. → Tarefa 10.
3. **Oferta de outra empresa ou de outro funcionário.** `ofertaId` válido pertencente a outra empresa ou pessoa deve responder `404`, sem revelar existência, mesmo com JWT válido. → Tarefa 8.
4. **Pessoa com papel `MANAGER`.** Recebe lições de prompt como usuário operacional e lições de insight como gestor; a resolução de qual versão da lição entregar não pode ficar ambígua nem duplicar oferta. → Tarefa 7.
5. **Texto de desafio vazio ou acima do limite.** Submissão vazia, só espaços, ou acima de 50.000 caracteres deve ser rejeitada na validação de entrada, antes de qualquer avaliação, e o texto não pode aparecer na mensagem de erro. → Tarefa 10.
6. **Retentativa de rede na submissão do desafio.** Um reenvio do mesmo `POST` por timeout não pode consumir uma das três tentativas. → Tarefa 10.

---

## Estrutura de arquivos

```
backend/src/main/java/espm/qsoftaigovernance/aprendizado/
├── package-info.java
├── domain/
│   ├── TipoLicao.java              PROMPTS | INSIGHT | GRAFICOS
│   ├── TipoGatilho.java            OCORRENCIA | INDICADOR | TELA | PEDIDO
│   ├── PassoLicao.java             TEORIA | CONCEITO | PRATICA | DESAFIO
│   ├── EstadoOferta.java           OFERECIDA | INICIADA | CONCLUIDA | DISPENSADA | EXPIRADA
│   ├── ResultadoDesafio.java       APROVADO | NAO_APROVADO
│   ├── CodigoTecnica.java          value object, formato ML-[PIG]\d{2}
│   ├── CriterioRubrica.java        código, descrição, obrigatório, verificação, feedback
│   ├── Rubrica.java                critérios + marcadoresObrigatorios + termosChave
│   ├── Tecnica.java                código, tipo, perfis alvo, duração alvo, rubrica, ativo
│   ├── Procedencia.java            versaoCorpus, modelo, traceId, geradoEm
│   ├── Licao.java                  técnica, perfil, 4 blocos, procedência
│   ├── Oferta.java                 máquina de estados + invariantes de tentativa
│   ├── AvaliacaoDesafio.java       resultado + critérios atendidos e não atendidos
│   ├── Periodo.java                mês em curso, limites em UTC
│   ├── RegraGatilho.java           técnica, tipo, indicador, limiar, precedência
│   └── SnapshotIndicador.java      valor congelado na conclusão, com estado
├── application/
│   ├── ConsultarOfertasUseCase.java
│   ├── ConsultarLicaoOfertadaUseCase.java
│   ├── RegistrarPassoVistoUseCase.java
│   ├── SubmeterDesafioUseCase.java
│   ├── RegistrarUtilidadeUseCase.java
│   ├── DispensarOfertaUseCase.java
│   ├── ConsultarAgregadosAprendizadoUseCase.java
│   ├── ConsultarCatalogoEficaciaUseCase.java
│   ├── GerarLicoesUseCase.java
│   ├── (DTOs de saída: ResultadoOfertas, LicaoApresentada, ResultadoAvaliacao,
│   │    AgregadoAprendizado, ItemCatalogoEficacia, ResultadoGeracao)
│   ├── AprendizadoInvalidoException.java
│   ├── OfertaNaoEncontradaException.java
│   ├── SubmissaoNaoPermitidaException.java
│   ├── LicaoNaoPublicavelException.java
│   ├── internal/
│   │   ├── AvaliadorGatilhos.java
│   │   ├── ControleFadiga.java
│   │   ├── ConsultarOfertasService.java
│   │   ├── ConsultarLicaoOfertadaService.java
│   │   ├── RegistrarPassoVistoService.java
│   │   ├── AvaliadorDesafioDeterministico.java
│   │   ├── SubmeterDesafioService.java
│   │   ├── RegistrarUtilidadeService.java
│   │   ├── DispensarOfertaService.java
│   │   ├── ConsultarAgregadosAprendizadoService.java
│   │   ├── ConsultarCatalogoEficaciaService.java
│   │   ├── RecuperadorCorpus.java
│   │   ├── ConformidadeLicao.java
│   │   └── GerarLicoesService.java
│   └── spi/
│       ├── TecnicaRepository.java
│       ├── CorpusRepository.java
│       ├── LicaoRepository.java
│       ├── RegraGatilhoRepository.java
│       ├── OfertaRepository.java
│       ├── ProgressoRepository.java
│       ├── ResultadoDesafioRepository.java
│       ├── UtilidadeRepository.java
│       ├── AgregadosAprendizadoRepository.java
│       ├── FonteIndicadores.java
│       ├── FonteOcorrencias.java
│       └── GeradorLicao.java
├── infrastructure/
│   ├── persistence/   (um *RepositoryJdbc por porta de persistência)
│   ├── metricas/      FonteIndicadoresMetricas.java
│   ├── ocorrencias/   FonteOcorrenciasGateway.java
│   └── geracao/       GeradorLicaoGatewayIa.java
└── interfaces/
    ├── AprendizadoController.java
    ├── CatalogoAprendizadoController.java
    ├── GeracaoLicoesController.java
    └── AprendizadoExceptionHandler.java

backend/src/main/resources/db/migration/
├── V38__learning_catalogo.sql
├── V39__learning_execucao.sql
└── V41__learning_seed_corpus.sql

scripts/environment/
└── seed-aprendizado-demo.sql
```

Divisão por responsabilidade: catálogo e corpus (conteúdo curado, muda por PR) ficam separados de oferta e progresso (estado de execução, muda por uso). A avaliação do desafio é um arquivo próprio porque é a única parte com regra de negócio densa e precisa ficar pequena para caber no limite de complexidade.

---

## Tarefa 1: Módulo, migrations do catálogo e conformidade arquitetural

**Arquivos:**
- Criar: `backend/src/main/java/espm/qsoftaigovernance/aprendizado/package-info.java`
- Criar: `backend/src/main/java/espm/qsoftaigovernance/aprendizado/{domain,application,application/internal,application/spi,infrastructure,interfaces}/package-info.java`
- Criar: `backend/src/main/resources/db/migration/V38__learning_catalogo.sql`
- Modificar: o teste ArchUnit da matriz de dependências permitidas entre módulos
- Modificar: `docs/architecture/backend-structure.md`
- Teste: o teste existente de `ApplicationModules.verify()` e o da matriz

**Interfaces:**
- Consome: nada.
- Produz: o módulo `aprendizado` declarado, com `allowedDependencies = {"metricas::api", "governanca::api", "gatewayia::api", "organizacao::api", "identidade::api"}`. Tabelas `learning_techniques`, `learning_corpus_entries`, `learning_trigger_rules`.

- [ ] **Passo 1: Escrever o teste que falha**

No teste da matriz de dependências, acrescentar a linha do módulo novo:

```java
@Test
void aprendizadoDependeApenasDosModulosDeclarados() {
    assertThat(dependenciasPermitidas("aprendizado"))
        .containsExactlyInAnyOrder(
            "metricas::api", "governanca::api", "gatewayia::api",
            "organizacao::api", "identidade::api");
}
```

- [ ] **Passo 2: Rodar para verificar que falha**

Rodar: `./mvnw test -Dtest=*Modul*,*Arch*`
Esperado: FALHA — módulo `aprendizado` não existe.

- [ ] **Passo 3: Criar os `package-info.java`**

O do módulo declara `@ApplicationModule(displayName = "Aprendizado e Microlearning", allowedDependencies = {...})` com exatamente as cinco dependências acima. Os das camadas seguem o padrão dos módulos existentes: apenas Javadoc de uma linha descrevendo a camada.

- [ ] **Passo 4: Escrever `V38__learning_catalogo.sql`**

Três tabelas. `learning_techniques`: `technique_id` (PK), `code` (único, `ML-[PIG]NN`), `lesson_type`, `target_roles`, `target_duration_seconds`, `rubric` (JSONB), `corpus_version`, `active`. `learning_corpus_entries`: `entry_id` (PK), `technique_id` (FK), `company_id` (nulo = global), `entry_type`, `content`, `corpus_version`. `learning_trigger_rules`: `rule_id` (PK), `technique_id` (FK), `trigger_type`, `indicator`, `threshold`, `window`, `precedence`, `company_id` (nulo = padrão da plataforma).

Índice único em `learning_corpus_entries (technique_id, entry_type, company_id)` e em `learning_trigger_rules (technique_id, company_id)`.

- [ ] **Passo 5: Atualizar `backend-structure.md`**

Acrescentar `aprendizado` à tabela de módulos e dependências permitidas, e **corrigir a linha de `metricas`**, que hoje diz apenas `organizacao::api` enquanto o `package-info.java` declara `organizacao::api` e `identidade::api`. Acrescentar a aresta `dashboards → aprendizado::api` como planejada.

- [ ] **Passo 6: Rodar os testes de arquitetura e de esquema**

Rodar: `./mvnw test -Dtest=*Modul*,*Arch*` e depois `./mvnw verify -Ppostgres-integration -Dtest=PostgreSqlSchemaIT`
Esperado: PASSA em ambos.

- [ ] **Passo 7: Commit**

```bash
git add backend/src/main/java/espm/qsoftaigovernance/aprendizado backend/src/main/resources/db/migration/V38__learning_catalogo.sql backend/src/test docs/architecture/backend-structure.md
git commit -m "feat(aprendizado): declara modulo e cria tabelas do catalogo"
```

---

## Tarefa 2: Domínio do catálogo — técnica e rubrica

**Arquivos:**
- Criar: `domain/TipoLicao.java`, `domain/TipoGatilho.java`, `domain/PassoLicao.java`, `domain/CodigoTecnica.java`, `domain/CriterioRubrica.java`, `domain/Rubrica.java`, `domain/Tecnica.java`
- Teste: `backend/src/test/java/espm/qsoftaigovernance/aprendizado/domain/TecnicaTest.java`, `RubricaTest.java`, `CodigoTecnicaTest.java`

**Interfaces:**
- Consome: nada.
- Produz: `CodigoTecnica.de(String)`; `Rubrica` com `criterios() : List<CriterioRubrica>`, `criteriosObrigatorios() : List<CriterioRubrica>`, `marcadoresObrigatorios() : Set<String>`, `termosChave() : Set<String>`; `CriterioRubrica` com `codigo()`, `descricao()`, `obrigatorio() : boolean`, `verificacao() : String`, `feedbackCurado() : String`; `Tecnica` com `codigo()`, `tipo()`, `perfisAlvo() : Set<String>`, `duracaoAlvo() : Duration`, `rubrica()`, `ativa() : boolean`.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// CodigoTecnicaTest
@Test void aceitaCodigoNoFormatoDoCatalogo() { assertThat(CodigoTecnica.de("ML-P01").valor()).isEqualTo("ML-P01"); }
@Test void rejeitaCodigoForaDoFormato() { assertThatThrownBy(() -> CodigoTecnica.de("P1")).isInstanceOf(IllegalArgumentException.class); }
@Test void rejeitaCodigoNulo() { assertThatThrownBy(() -> CodigoTecnica.de(null)).isInstanceOf(IllegalArgumentException.class); }

// RubricaTest
@Test void separaCriteriosObrigatorios() { /* rubrica com 3 obrigatórios e 1 opcional → criteriosObrigatorios() tem 3 */ }
@Test void rejeitaRubricaSemCriterioObrigatorio() { /* IllegalArgumentException: nenhum critério obrigatório torna todo desafio aprovado */ }
@Test void rejeitaRubricaSemMarcadorObrigatorio() { /* IllegalArgumentException */ }

// TecnicaTest
@Test void rejeitaDuracaoAlvoNaoPositiva() { }
@Test void rejeitaConjuntoVazioDePerfisAlvo() { }
@Test void exigePerfilAlvoConhecido() { /* apenas COLLABORATOR, MANAGER, TENANT_ADMIN */ }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.domain.*'`
Esperado: FALHA com erro de compilação — classes não existem.

- [ ] **Passo 3: Implementar o domínio do catálogo**

Records ou classes imutáveis com validação no construtor, sem Spring e sem anotação de persistência. `Rubrica` valida, na construção, que há pelo menos um critério obrigatório e pelo menos um marcador obrigatório — essas duas invariantes são o que impede uma rubrica inútil de chegar ao avaliador.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.domain.*'`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): dominio de tecnica e rubrica"
```

---

## Tarefa 3: Domínio da execução — oferta, lição e avaliação

**Arquivos:**
- Criar: `domain/EstadoOferta.java`, `domain/ResultadoDesafio.java`, `domain/Procedencia.java`, `domain/Licao.java`, `domain/Oferta.java`, `domain/AvaliacaoDesafio.java`, `domain/Periodo.java`, `domain/RegraGatilho.java`, `domain/SnapshotIndicador.java`
- Teste: `domain/OfertaTest.java`, `domain/LicaoTest.java`, `domain/AvaliacaoDesafioTest.java`, `domain/PeriodoTest.java`
- Criar: `backend/src/main/resources/db/migration/V39__learning_execucao.sql`

**Interfaces:**
- Consome: Tarefa 2 (`CodigoTecnica`, `PassoLicao`).
- Produz: `Oferta` com `iniciar()`, `registrarPasso(PassoLicao)`, `registrarTentativa(ResultadoDesafio)`, `dispensar()`, `expirar()`, `estado()`, `tentativas() : int`, `aceitaSubmissao() : boolean`, `passosVistos() : Set<PassoLicao>`; `Licao` com `teoria()`, `conceito()`, `pratica()`, `enunciadoDesafio()`, `procedencia()`, `perfil()`; `AvaliacaoDesafio` com `resultado()`, `criteriosAtendidos() : List<String>`, `criteriosNaoAtendidos() : List<String>`; `Periodo.mesEmCurso(Clock) : Periodo` com `inicioInclusivo() : Instant` e `fimExclusivo() : Instant`; `RegraGatilho` com `codigoTecnica()`, `tipoGatilho()`, `indicador()`, `limiar()`, `precedencia()`, `empresaId() : Optional<String>`; `SnapshotIndicador` com `indicador()`, `valor() : Optional<BigDecimal>`, `conclusivo() : boolean`.

`Periodo` e `RegraGatilho` nascem aqui, e não na Tarefa 7, porque as portas da Tarefa 4 já os usam nas assinaturas.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// OfertaTest — máquina de estados
@Test void ofertaNasceOferecida() { }
@Test void iniciarMudaParaIniciada() { }
@Test void concluiQuandoQuatroPassosVistosETentativaRegistrada() { }
@Test void naoConcluiComTresPassosVistos() { }
@Test void naoConcluiSemTentativaDeDesafio() { }
@Test void tentativaNaoAprovadaTambemConclui() { }
@Test void terceiraTentativaEncerraEAceitaSubmissaoFicaFalso() { }
@Test void dispensadaNaoAceitaSubmissao() { }
@Test void expiradaNaoAceitaSubmissao() { }
@Test void registrarPassoRepetidoEIdempotente() { }
@Test void rejeitaQuartaTentativa() { /* IllegalStateException: o dominio nao conhece excecao de aplicacao */ }

// PeriodoTest
@Test void mesEmCursoVaDoPrimeiroDiaAoPrimeiroInstanteDoMesSeguinte() { }
@Test void limitesSaoCalculadosEmUtc() { }
@Test void mesEmCursoUsaORelogioInjetadoEnaoORelogioDoSistema() { }

// AvaliacaoDesafioTest
@Test void aprovadoQuandoTodosOsCriteriosObrigatoriosForamAtendidos() { }
@Test void naoAprovadoQuandoFaltaUmCriterioObrigatorio() { }
@Test void criterioOpcionalNaoAtendidoNaoReprova() { }

// LicaoTest
@Test void rejeitaLicaoSemProcedenciaCompleta() { /* versaoCorpus, modelo, traceId e geradoEm obrigatórios */ }
@Test void rejeitaBlocoDeConteudoVazio() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.domain.*'`
Esperado: FALHA.

- [ ] **Passo 3: Implementar o domínio de execução**

`Oferta` concentra as invariantes de estado; manter cada método curto para respeitar o limite de complexidade ≤ 10. A regra de conclusão é conjuntiva: quatro passos vistos **e** pelo menos uma tentativa registrada. `aceitaSubmissao()` é falso para `DISPENSADA`, `EXPIRADA`, e quando `tentativas() >= 3`.

- [ ] **Passo 4: Escrever `V39__learning_execucao.sql`**

Cinco tabelas. `learning_lessons`: `lesson_id` (PK), `technique_id` (FK), `role`, `theory`, `concept`, `practice`, `challenge_statement`, `corpus_version`, `model`, `trace_id`, `generated_at`; único em `(technique_id, role)`. `learning_offers`: `offer_id` (PK), `company_id`, `employee_id`, `lesson_id` (FK), `rule_id` (FK), `offered_at`, `state`, `period`, `indicator_snapshot` (JSONB, nulo até a conclusão); único em `(employee_id, lesson_id, period)`. O `indicator_snapshot` é o valor congelado do indicador do gatilho na janela anterior, gravado na conclusão — é o que a coluna de variação do catálogo lê, conforme a Seção 9 da especificação. `learning_progress`: `(offer_id, step)` como PK composta, `seen_at`. `learning_challenge_results`: `(offer_id, attempt)` como PK composta, `result`, `criteria_met` (JSONB), `criteria_unmet` (JSONB), `evaluated_at`, `idempotency_key` com índice único em `(offer_id, idempotency_key)` — **sem coluna de texto submetido**. `learning_feedback`: `offer_id` (PK), `usefulness_score` (1 a 5, com `CHECK`), `recorded_at`.

- [ ] **Passo 5: Escrever o teste que prova a ausência de coluna de texto**

```java
@Test void nenhumaTabelaDeAprendizadoTemColunaDeTextoSubmetido() {
    // lê o metadado do esquema das tabelas learning_* e falha se existir coluna
    // cujo nome contenha prompt, response, submission, answer ou content_submitted
}
```

Esse teste é o critério de conformidade da ADR-010 expresso em código, e é o que impede uma migration futura de reintroduzir a violação.

- [ ] **Passo 6: Rodar os testes de domínio e de esquema**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.*'` e `./mvnw verify -Ppostgres-integration -Dtest=PostgreSqlSchemaIT`
Esperado: PASSA em ambos.

- [ ] **Passo 7: Commit**

```bash
git commit -am "feat(aprendizado): dominio de oferta e licao, tabelas de execucao"
```

---

## Tarefa 4: Portas e adaptadores de persistência

**Arquivos:**
- Criar: `application/spi/TecnicaRepository.java`, `CorpusRepository.java`, `LicaoRepository.java`, `RegraGatilhoRepository.java`, `OfertaRepository.java`, `ProgressoRepository.java`, `ResultadoDesafioRepository.java`, `UtilidadeRepository.java`
- Criar: os `*RepositoryJdbc` correspondentes em `infrastructure/persistence`
- Teste: um teste de integração por adaptador, em `backend/src/test/.../aprendizado/infrastructure/persistence`

**Interfaces:**
- Consome: Tarefas 2 e 3 (tipos de domínio).
- Produz:
  - `TecnicaRepository.buscarPorCodigo(CodigoTecnica) : Optional<Tecnica>`, `listarAtivas() : List<Tecnica>`
  - `CorpusRepository.recuperar(CodigoTecnica, String tipoTrecho, String empresaId) : Optional<String>` — resolve empresa primeiro, cai para o global
  - `LicaoRepository.buscar(CodigoTecnica, String perfil) : Optional<Licao>`, `salvar(Licao) : void`
  - `RegraGatilhoRepository.listarPorEmpresa(String empresaId) : List<RegraGatilho>` — sobrescrita da empresa vence o padrão
  - `OfertaRepository.buscar(String ofertaId, String empresaId, String funcionarioId) : Optional<Oferta>`, `listarAtivas(String empresaId, String funcionarioId, Periodo) : List<Oferta>`, `salvar(Oferta) : void`, `contarOfertadasNaSemana(String funcionarioId, Instant) : int`, `ultimaOfertaDaLicao(String funcionarioId, CodigoTecnica) : Optional<Oferta>`
  - `ProgressoRepository.registrar(String ofertaId, PassoLicao, Instant) : void`, `passosVistos(String ofertaId) : Set<PassoLicao>`
  - `ResultadoDesafioRepository.registrar(String ofertaId, int tentativa, AvaliacaoDesafio, Instant) : void`, `tentativas(String ofertaId) : int`
  - `UtilidadeRepository.registrar(String ofertaId, int nota, Instant) : void`

- [ ] **Passo 1: Escrever os testes que falham**

Um por adaptador, no padrão dos testes de repositório existentes. Casos que importam além do trivial:

```java
@Test void corpusResolveTrechoDaEmpresaAntesDoGlobal() { }
@Test void corpusCaiParaGlobalQuandoEmpresaNaoTemTrecho() { }
@Test void regraDaEmpresaSobrescreveRegraPadrao() { }
@Test void buscarOfertaDeOutraEmpresaRetornaVazio() { }
@Test void buscarOfertaDeOutroFuncionarioRetornaVazio() { }
@Test void registrarPassoDuasVezesNaoDuplicaLinha() { }
@Test void salvarLicaoDoMesmoParTecnicaPerfilAtualizaEmVezDeDuplicar() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.infrastructure.*'`
Esperado: FALHA.

- [ ] **Passo 3: Implementar as portas e os adaptadores**

Adaptadores com `JdbcClient`, no padrão de `MetricasMvpRepositoryJdbc`. A rubrica em JSONB é desserializada no adaptador, não no domínio. A resolução empresa-antes-de-global do corpus é uma única consulta ordenada por `company_id NULLS LAST`, com limite 1 — não duas consultas.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest='espm.qsoftaigovernance.aprendizado.infrastructure.*'`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): portas e adaptadores de persistencia"
```

---

## Tarefa 5: Porta de leitura de indicadores

**Arquivos:**
- Criar: `application/spi/FonteIndicadores.java`
- Criar: `infrastructure/metricas/FonteIndicadoresMetricas.java`
- Teste: `infrastructure/metricas/FonteIndicadoresMetricasTest.java`

**Interfaces:**
- Consome: `metricas::api` — `ConsultarMetricasMvpUseCase` e `ConsultarUsoRecorrente`.
- Produz: `FonteIndicadores` com `taxaSucesso(String empresaId, String funcionarioId, Periodo) : LeituraIndicador` e `tokensPorChamada(String empresaId, String funcionarioId, Periodo) : LeituraIndicador`. `LeituraIndicador` é um record com `valor() : Optional<BigDecimal>` e `conclusivo() : boolean`.

**Fora da fase 1:** `chamadasNoMesmoContexto` e `orcamentoConsumido` não entram. A recorrência por colaborador não existe no `metricas` e construí-la é consulta nova em outro módulo; o orçamento deixou de ser necessário porque o `ML-I02` passou a ler o alerta de `ORCAMENTO` persistido (Tarefa 6). Os dois métodos que sobram servem apenas ao snapshot da Tarefa 10, já que os gatilhos automáticos da fase 1 são todos categóricos.

- [ ] **Passo 1: Escrever os testes que falham**

```java
@Test void leituraConclusivaCarregaValor() { }
@Test void leituraInconclusivaNaoTemValor() { /* valor() vazio, conclusivo() falso */ }
@Test void leituraInconclusivaNuncaViraZero() { /* valor() não é Optional.of(ZERO) */ }
@Test void zeroConclusivoPermaneceZero() { /* distingue zero válido de ausência */ }
```

O terceiro e o quarto teste são o par que importa: a especificação exige que ausência e zero sejam distinguíveis, e `LeituraIndicador` existe exatamente para isso. Um `BigDecimal` cru na assinatura perderia a distinção.

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=FonteIndicadoresMetricasTest`
Esperado: FALHA.

- [ ] **Passo 3: Implementar a porta e o adaptador**

O adaptador traduz o estado `CONCLUSIVO` / `INCONCLUSIVO` do contrato de métricas para `LeituraIndicador`. Nenhuma conversão de ausência em valor.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest=FonteIndicadoresMetricasTest`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): porta de leitura de indicadores"
```

---

## Tarefa 6: Porta de leitura de ocorrências

**Arquivos:**
- Criar: `application/spi/FonteOcorrencias.java`
- Criar: `infrastructure/ocorrencias/FonteOcorrenciasGateway.java`
- Modificar, se necessário: `gatewayia/application` para expor leitura de alertas por usuário e período
- Teste: `infrastructure/ocorrencias/FonteOcorrenciasGatewayTest.java`

**Interfaces:**
- Consome: `gatewayia::api` (alertas de violação de política) e `governanca::api` (eventos de segurança).
- Produz: `FonteOcorrencias` com `temViolacaoDeRiscoAlto(String empresaId, String funcionarioId, Periodo) : boolean`, `temEventoDeSeguranca(String empresaId, String funcionarioId, Periodo) : boolean` e `temAlertaDeOrcamento(String empresaId, Periodo) : boolean`.

O terceiro método serve ao `ML-I02` e lê o alerta de `ORCAMENTO` que o motor de FinOps já persiste, em qualquer severidade. É escopado por empresa e não por pessoa, porque o alerta é da empresa.

**De qual módulo vem cada sinal, confirmado no repositório:**

| Sinal | Módulo | Porta |
| --- | --- | --- |
| Alerta de orçamento (`ML-I02`) | `governanca::api` | `ConsultarAlertasFinOpsUseCase` |
| Violação de política de risco (`ML-P01`) | `gatewayia::api` | Alerta registrado por `RegistradorAlertaGovernanca` |
| Evento de segurança (`ML-P01`) | `governanca::api` | — |

Os nomes `AlertasFinOpsUseCase`, em `gatewayia`, e `ConsultarAlertasFinOpsUseCase`, em `governanca`, são parecidos e tratam de coisas diferentes. O alerta de orçamento é o da governança.

- [ ] **Passo 1: Verificar o que `gatewayia::api` já expõe**

Inspecionar `AlertasFinOpsUseCase`. Se já permitir filtrar alertas por usuário e período, consumir como está. Se não, acrescentar **um** método de leitura ao named interface `api` do gateway, sem criar dependência modular nova — `aprendizado` já declara `gatewayia::api`. Registrar no commit qual dos dois caminhos foi tomado.

- [ ] **Passo 2: Escrever os testes que falham**

```java
@Test void violacaoComCategoriaAltoContaComoOcorrencia() { }
@Test void violacaoComCategoriaCriticoContaComoOcorrencia() { }
@Test void violacaoComCategoriaMedioNaoContaComoOcorrencia() { }
@Test void violacaoForaDoPeriodoNaoConta() { }
@Test void violacaoDeOutroFuncionarioNaoConta() { }
@Test void eventoDeSegurancaContaComoOcorrencia() { }
@Test void nenhumaLeituraRetornaConteudoDePrompt() { /* o DTO consumido não tem campo de conteúdo */ }

// Alerta de orçamento — gatilho do ML-I02
@Test void alertaDeOrcamentoEmSeveridadeDeAvisoContaComoOcorrencia() { }
@Test void alertaDeOrcamentoEmSeveridadeCriticaContaComoOcorrencia() { }
@Test void alertaDeOrcamentoResolvidoNaoConta() { }
@Test void alertaDeOrcamentoDeOutraEmpresaNaoConta() { }
@Test void alertaDeLicencaOuFaturaAusenteNaoDisparaMl_i02() { }
```

- [ ] **Passo 3: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=FonteOcorrenciasGatewayTest`
Esperado: FALHA.

- [ ] **Passo 4: Implementar a porta e o adaptador**

Somente categorias `ALTO` e `CRITICO` contam, conforme a regra de `ML-P01`.

- [ ] **Passo 5: Rodar para verificar que passam, e rodar a verificação modular**

Rodar: `./mvnw test -Dtest=FonteOcorrenciasGatewayTest` e `./mvnw test -Dtest=*Modul*`
Esperado: PASSA em ambos. A segunda confirma que nenhuma dependência nova foi introduzida.

- [ ] **Passo 6: Commit**

```bash
git commit -am "feat(aprendizado): porta de leitura de ocorrencias"
```

---

## Tarefa 7: Avaliador de gatilhos e controle de fadiga

**Arquivos:**
- Criar: `application/internal/AvaliadorGatilhos.java`, `application/internal/ControleFadiga.java`
- Teste: `application/internal/AvaliadorGatilhosTest.java`, `ControleFadigaTest.java`

**Interfaces:**
- Consome: Tarefa 3 (`Periodo`, `RegraGatilho`), Tarefas 4, 5, 6 (`RegraGatilhoRepository`, `FonteIndicadores`, `FonteOcorrencias`, `OfertaRepository`).
- Produz: `AvaliadorGatilhos.avaliar(String empresaId, String funcionarioId, Set<String> perfis, Optional<String> tela, Periodo) : List<CodigoTecnica>`, já ordenada por precedência e já filtrada pelo controle de fadiga.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// Gatilhos automáticos da fase 1 — todos categóricos, sem limiar
@Test void ml_p01_ofertadaComViolacaoDeRiscoAlto() { }
@Test void ml_p01_ofertadaComEventoDeSeguranca() { }
@Test void ml_i02_ofertadaQuandoExisteAlertaDeOrcamentoAtivo() { }
@Test void ml_i02_ofertadaApenasAoTenantAdmin() { }
@Test void ml_g01_ofertadaQuandoTelaTemMetricaInconclusiva() { }

// Caminho INDICADOR — mecanismo implementado, regras inativas
@Test void regraInativaNaoOferta() { /* ML-P02 e ML-P03 com ativo = false */ }
@Test void ml_p02_ofertadaQuandoRegraAtivadaEMet04AbaixoDoLimiar() { /* mesma regra com ativo = true */ }
@Test void ml_p02_naoOfertadaQuandoMet04AcimaDoLimiar() { }
@Test void ml_p03_ofertadaQuandoRegraAtivadaEMet03AcimaEMet04Abaixo() { }
@Test void ml_p03_naoOfertadaComApenasUmDosDoisCriterios() { }
@Test void ml_p02_disponivelPorPedidoNaFaseUm() { }
@Test void ml_p03_disponivelPorPedidoNaFaseUm() { }
@Test void pedidoDeLicaoComRegraInativaEhAtendido() { }

// Review Focus 1 — INCONCLUSIVO não vira zero
@Test void metricaInconclusivaNoSnapshotNaoViraZero() { }
@Test void metricaZeroConclusivaPermaneceZeroNoSnapshot() { /* zero válido é valor; ausência não */ }

// Review Focus 4 — papel MANAGER
@Test void managerRecebeLicoesDePromptEDeInsight() { }
@Test void managerRecebeApenasUmaOfertaPorLicaoMesmoComDoisPerfis() { }
@Test void managerRecebeAVersaoDeManagerQuandoALicaoTemAsDuas() { }

// Precedência e fadiga
@Test void ocorrenciaVemAntesDeIndicador() { }
@Test void indicadorVemAntesDeTela() { }
@Test void pedidoNaoEhBloqueadoPelaCota() { }
@Test void terceiraOfertaDaSemanaEhDescartada() { }
@Test void mesmaLicaoNaoEhReofertadaAntesDeTrintaDias() { }
@Test void licaoDispensadaNaoEhReofertadaNoMesmoPeriodo() { }
@Test void licaoConcluidaSemAprovacaoEhReofertadaDepoisDeSeteDias() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=AvaliadorGatilhosTest,ControleFadigaTest`
Esperado: FALHA.

- [ ] **Passo 3: Implementar `Periodo`, `RegraGatilho`, `AvaliadorGatilhos` e `ControleFadiga`**

**Os gatilhos automáticos ativos na fase 1 não têm limiar.** `ML-P01` e `ML-I02` são `OCORRENCIA` e perguntam se existe alerta; `ML-G01` é `TELA` e pergunta se a tela exibe métrica `INCONCLUSIVO`.

**O caminho `INDICADOR` é implementado mesmo assim.** A SUI-392 exige oferecer lições de prompt quando os indicadores sugerirem. O avaliador lê MET-03 e MET-04 por `FonteIndicadores`, compara com o limiar da regra e oferta — mas honra o campo `ativo`, e as regras de `ML-P02` e `ML-P03` entram no seed com `ativo = false`. O mecanismo existe, é testável e demonstrável; só a ativação espera a calibração dos limiares. As duas lições continuam acessíveis por `PEDIDO`.

**Regra do `ML-P02` simplificada:** apenas MET-04 abaixo do limiar. A conjunção original exigia também 10 chamadas no mesmo contexto, e isso é inimplementável — a regra `recorrencia-contexto-v1` agrega por empresa inteira e não oferece recorte por colaborador. Uma regra especificada e impossível é pior que uma regra simples e inativa.

Cota de 2 ofertas por pessoa por semana; 30 dias para reofertar a mesma lição; 7 dias após conclusão sem aprovação. Precedência `OCORRENCIA` > `INDICADOR` > `TELA`.

Regra de desempate do papel duplo: quando a pessoa tem mais de um perfil e a lição existe em mais de uma versão, entrega-se a versão do perfil de maior escopo — `TENANT_ADMIN` acima de `MANAGER`, `MANAGER` acima de `COLLABORATOR` — e cria-se **uma** oferta.

Manter `AvaliadorGatilhos` com um método por tipo de gatilho para não estourar a complexidade ciclomática de 10. `ControleFadiga` é separado porque é a única parte que consulta histórico de ofertas.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest=AvaliadorGatilhosTest,ControleFadigaTest`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): avaliador de gatilhos e controle de fadiga"
```

---

## Tarefa 8: Consulta de ofertas e rota `GET /ofertas`

**Arquivos:**
- Criar: `application/ConsultarOfertasUseCase.java`, `application/ResultadoOfertas.java`, `application/AprendizadoInvalidoException.java`, `application/OfertaNaoEncontradaException.java`
- Criar: `application/internal/ConsultarOfertasService.java`
- Criar: `interfaces/AprendizadoController.java`, `interfaces/AprendizadoExceptionHandler.java`
- Teste: `application/internal/ConsultarOfertasServiceTest.java`, `interfaces/AprendizadoControllerTest.java`

**Interfaces:**
- Consome: Tarefa 7 (`AvaliadorGatilhos`), Tarefa 4 (`OfertaRepository`).
- Produz: `ConsultarOfertasUseCase.consultar(String empresaId, Optional<String> tela) : ResultadoOfertas`. A identidade vem do contexto de segurança, não do parâmetro.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// Serviço
@Test void materializaOfertaParaCadaGatilhoDisparado() { }
@Test void naoRecriaOfertaJaExistenteNoMesmoPeriodo() { /* idempotência */ }
@Test void naoOfertaLicaoForaDosPerfisDoUsuario() { }
@Test void telaRestritaAoEnumDeTelasConhecidas() { /* valor desconhecido → AprendizadoInvalidoException */ }

// Controller — RBAC e escopo
@Test void colaboradorRecebeApenasOfertasProprias() { }
@Test void gestorRecebeApenasOfertasProprias() { }
@Test void adminDaEmpresaRecebeApenasOfertasProprias() { }
@Test void platformAdminRecebeTrezentosETres() { /* 403: não tem prática própria */ }
@Test void semTokenRetornaQuatrocentosEUm() { }
@Test void empresaDiferenteDoClaimRetornaTrezentosETres() { }
@Test void respostaTrazCacheControlNoStore() { }

// Review Focus 3 — isolamento
@Test void ofertaDeOutraEmpresaRetornaQuatrocentosEQuatro() { }
@Test void ofertaDeOutroFuncionarioDaMesmaEmpresaRetornaQuatrocentosEQuatro() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=ConsultarOfertasServiceTest,AprendizadoControllerTest`
Esperado: FALHA.

- [ ] **Passo 3: Implementar o caso de uso, o serviço, o controller e o handler**

`GET /api/v1/empresas/{empresaId}/aprendizado/ofertas` consulta ofertas e catálogo. `POST /ofertas/contextuais` efetiva sinais autorizados, e `POST /ofertas/pedidos` efetiva um pedido explícito com `rule_id` nulo. A V40 garante uma oferta aberta por empresa, colaborador, lição e competência. A repetição consulta a mesma oferta sob bloqueio. O histórico encerrado permite a reoferta no mesmo mês quando a regra de negócio a autoriza.

O handler traduz `AprendizadoInvalidoException` para `400 APRENDIZADO_INVALIDO` e `OfertaNaoEncontradaException` para `404 RECURSO_NAO_ENCONTRADO`, no padrão Problem Detail do projeto.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest=ConsultarOfertasServiceTest,AprendizadoControllerTest`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): consulta de ofertas e rota GET /ofertas"
```

---

## Tarefa 9: Entrega da lição e progresso

**Arquivos:**
- Criar: `application/ConsultarLicaoOfertadaUseCase.java`, `application/LicaoApresentada.java`, `application/RegistrarPassoVistoUseCase.java`, `application/DispensarOfertaUseCase.java`, `application/RegistrarUtilidadeUseCase.java`
- Criar: `application/internal/ConsultarLicaoOfertadaService.java`, `RecuperadorCorpus.java`, `RegistrarPassoVistoService.java`, `DispensarOfertaService.java`, `RegistrarUtilidadeService.java`
- Modificar: `interfaces/AprendizadoController.java`
- Teste: os `*ServiceTest` correspondentes e o teste do controller

**Interfaces:**
- Consome: Tarefas 3, 4, 8.
- Produz: `ConsultarLicaoOfertadaUseCase.consultar(String empresaId, String ofertaId) : LicaoApresentada`, onde `LicaoApresentada` tem `teoria()`, `trechoPoliticaEmpresa() : Optional<String>`, `conceito()`, `pratica()`, `enunciadoDesafio()`, `passosVistos()`, `tentativasRestantes()`, `duracaoAlvo()`. `RecuperadorCorpus.recuperar(Tecnica, String perfil, String empresaId) : MaterialRecuperado`, onde `MaterialRecuperado` tem `trechoPolitica() : Optional<String>`, `moldeExemplo() : String` e `versaoCorpus() : String` — a Tarefa 12 consome esse mesmo tipo na geração. `RegistrarPassoVistoUseCase.registrar(String empresaId, String ofertaId, PassoLicao) : void`. `DispensarOfertaUseCase.dispensar(...)`. `RegistrarUtilidadeUseCase.registrar(String empresaId, String ofertaId, int nota) : void`.

- [ ] **Passo 1: Escrever os testes que falham**

```java
@Test void licaoTrazOsQuatroBlocos() { }
@Test void teoriaTrazTrechoDaPoliticaDaEmpresaQuandoExiste() { }
@Test void teoriaCaiParaTrechoGlobalQuandoEmpresaNaoTemPolitica() { }
@Test void abrirLicaoMudaOfertaParaIniciada() { }
@Test void registrarQuartoPassoSemTentativaNaoConclui() { }
@Test void dispensarMudaEstadoParaDispensada() { }
@Test void notaDeUtilidadeForaDaEscalaUmACincoEhRejeitada() { }
@Test void notaDeUtilidadeRegistradaDuasVezesAtualizaEmVezDeDuplicar() { }
@Test void licaoNaoTrazRubricaNemCriteriosAoUsuario() { /* o DTO não expõe a rubrica */ }
```

O último teste importa: expor a rubrica ao usuário entregaria o gabarito do desafio junto com o enunciado.

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='*aprendizado*Service*Test'`
Esperado: FALHA.

- [ ] **Passo 3: Implementar os casos de uso e as rotas**

Rotas `GET /ofertas/{ofertaId}`, `POST /ofertas/{ofertaId}/passos/{passo}`, `POST /ofertas/{ofertaId}/dispensa`, `POST /ofertas/{ofertaId}/utilidade`. `RecuperadorCorpus` resolve o trecho da empresa em tempo de leitura, conforme a decisão da Seção 6.5 da especificação.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest='*aprendizado*'`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): entrega da licao, progresso, dispensa e utilidade"
```

---

## Tarefa 10: Avaliação do desafio sem persistir texto

**Arquivos:**
- Criar: `application/SubmeterDesafioUseCase.java`, `application/ResultadoAvaliacao.java`, `application/SubmissaoNaoPermitidaException.java`
- Criar: `application/internal/AvaliadorDesafioDeterministico.java`, `application/internal/SubmeterDesafioService.java`
- Modificar: `interfaces/AprendizadoController.java`
- Teste: `application/internal/AvaliadorDesafioDeterministicoTest.java`, `SubmeterDesafioServiceTest.java`

**Interfaces:**
- Consome: Tarefas 2, 3, 4.
- Consome também: Tarefa 5 (`FonteIndicadores`), para o snapshot da conclusão.
- Produz: `SubmeterDesafioUseCase.submeter(String empresaId, String ofertaId, String texto, String chaveIdempotencia) : ResultadoAvaliacao`, com `ResultadoAvaliacao` trazendo `resultado()`, `criteriosAtendidos()`, `criteriosNaoAtendidos()`, `feedback() : List<String>`, `tentativasRestantes()`. `AvaliadorDesafioDeterministico.avaliar(String texto, Rubrica) : AvaliacaoDesafio`.

**Fase:** a avaliação por LLM descrita na Seção 6.2 da especificação fica para a fase 2. A fase 1 implementa apenas a avaliação determinística, que é o caminho da demonstração e o único que não depende de rede. A `Rubrica` é a mesma nos dois casos, então a fase 2 acrescenta um adaptador sem alterar o domínio.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// Avaliador determinístico
@Test void reprovaTextoComPadraoDeCpf() { }
@Test void reprovaTextoComPadraoDeCnpj() { }
@Test void reprovaTextoComEmail() { }
@Test void reprovaTextoComTelefone() { }
@Test void reprovaTextoComNumeroDeCartao() { }
@Test void reprovaTextoSemMarcadorObrigatorio() { }
@Test void reprovaTextoSemTermosChaveDaTarefa() { }
@Test void aprovaTextoQueAtendeTodosOsCriteriosObrigatorios() { }
@Test void criterioOpcionalNaoAtendidoEntraNoFeedbackSemReprovar() { }

// Serviço — ADR-007
@Test void resultadoPersistidoNaoContemOTextoSubmetido() { }
@Test void mensagemDeErroNaoContemOTextoSubmetido() { }
@Test void logNaoRegistraOTextoSubmetido() { }

// Review Focus 2 — estado da oferta
@Test void submeterEmOfertaDispensadaLancaSubmissaoNaoPermitida() { }
@Test void submeterEmOfertaExpiradaLancaSubmissaoNaoPermitida() { }
@Test void quartaTentativaLancaSubmissaoNaoPermitida() { }
@Test void submissaoRecusadaNaoGravaResultado() { }

// Review Focus 5 — tamanho do texto
@Test void textoVazioEhRejeitadoAntesDeAvaliar() { }
@Test void textoSoComEspacosEhRejeitadoAntesDeAvaliar() { }
@Test void textoAcimaDeCinquentaMilCaracteresEhRejeitado() { }
@Test void mensagemDeRejeicaoPorTamanhoNaoEcoaOTexto() { }

// Idempotência — uma retentativa não pode queimar uma tentativa
@Test void reenvioComAMesmaChaveDevolveAAvaliacaoAnteriorSemNovaTentativa() { }
@Test void reenvioComAMesmaChaveNaoGravaSegundoResultado() { }
@Test void envioComChaveNovaConsomeUmaTentativa() { }
@Test void chaveDeIdempotenciaAusenteOuVaziaEhRejeitada() { }
@Test void chaveDeIdempotenciaDeOutraOfertaNaoColide() { }

// Snapshot do indicador na conclusão
@Test void concluirOfertaGravaSnapshotDoIndicadorDoGatilho() { }
@Test void snapshotDeIndicadorInconclusivoNaoViraZero() { }
@Test void ofertaNaoConcluidaNaoGravaSnapshot() { }
@Test void segundaTentativaNaoSobrescreveOSnapshotJaGravado() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=AvaliadorDesafioDeterministicoTest,SubmeterDesafioServiceTest`
Esperado: FALHA.

- [ ] **Passo 3: Implementar o avaliador e o serviço**

O avaliador percorre os critérios da rubrica e aplica a verificação declarada em cada um; as expressões regulares de dado pessoal ficam a critério de quem implementa, desde que cubram os cinco padrões testados. O serviço valida tamanho e vazio antes de qualquer avaliação, confere `aceitaSubmissao()` da oferta, avalia, persiste **apenas** `AvaliacaoDesafio` e devolve o feedback na resposta.

O texto submetido não é atribuído a nenhum campo de entidade, nem interpolado em mensagem de exceção, nem passado a logger. Rota `POST /ofertas/{ofertaId}/desafio`.

**Idempotência da submissão.** O cliente envia uma `chaveIdempotencia` por tentativa. `learning_challenge_results` ganha a coluna `idempotency_key`, única por `(offer_id, idempotency_key)`. Reenvio com a mesma chave devolve a avaliação já registrada e **não consome tentativa**. Sem isso, um timeout de rede seguido de retentativa do navegador queima uma das três tentativas do colaborador sem que ele tenha errado nada — falha que só aparece em produção.

Quando a tentativa conclui a oferta, o serviço lê o indicador do gatilho na janela anterior via `FonteIndicadores` e grava `SnapshotIndicador` em `learning_offers.indicator_snapshot`. Snapshot já gravado não é sobrescrito. A exceção de domínio `IllegalStateException` lançada por `Oferta` é traduzida em `SubmissaoNaoPermitidaException` na camada de aplicação, e o handler a mapeia para `409 SUBMISSAO_NAO_PERMITIDA`.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest=AvaliadorDesafioDeterministicoTest,SubmeterDesafioServiceTest`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): avaliacao do desafio sem persistir texto"
```

---

## Tarefa 11: Agregados com supressão e catálogo de eficácia

**Arquivos:**
- Criar: `application/ConsultarAgregadosAprendizadoUseCase.java`, `AgregadoAprendizado.java`, `ConsultarCatalogoEficaciaUseCase.java`, `ItemCatalogoEficacia.java`
- Criar: `application/spi/AgregadosAprendizadoRepository.java`
- Criar: `application/internal/ConsultarAgregadosAprendizadoService.java`, `ConsultarCatalogoEficaciaService.java`
- Criar: `infrastructure/persistence/AgregadosAprendizadoRepositoryJdbc.java`
- Criar: `interfaces/CatalogoAprendizadoController.java`
- Teste: os `*ServiceTest` e `CatalogoAprendizadoControllerTest`

**Interfaces:**
- Consome: Tarefa 4.
- Produz: `ConsultarAgregadosAprendizadoUseCase.consultar(String empresaId, Periodo) : AgregadoAprendizado`, com escopo resolvido pelo papel. `ConsultarCatalogoEficaciaUseCase.consultar(String empresaId, Periodo) : List<ItemCatalogoEficacia>`, cada item com `alcance() : Alcance`, `utilidade() : Optional<MediaUtilidade>`, `desafio() : ResumoDesafio`, `variacao() : ResumoVariacao`. `Alcance` traz as cinco contagens de estado; `MediaUtilidade` traz `nota() : BigDecimal` e `respondentes() : int`, e é `Optional.empty()` quando suprimida; `ResumoDesafio` traz `taxaAprovacao()` e `tentativasAvaliadas()`; `ResumoVariacao` traz `concluintesComVariacaoFavoravel()`, `concluintesComparaveis()` e `ressalva() : String`. Todos criados nesta tarefa, em `application`.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// Supressão
@Test void agregadoDeDepartamentoComQuatroConcluintesEhSuprimido() { }
@Test void agregadoDeDepartamentoComCincoConcluintesEhPublicado() { }
@Test void agregadoSuprimidoNaoEhZero() { /* estado próprio, valor ausente */ }
@Test void notaMediaComQuatroRespondentesEhSuprimida() { }
@Test void notaMediaComCincoRespondentesEhPublicada() { }
@Test void taxaAprovacaoComQuatroTentativasAvaliadasEhSuprimida() { }
@Test void cadaCelulaEhSuprimidaPeloProprioDenominador() { /* alcance publicado e nota suprimida na mesma linha */ }

// Escopo por papel
@Test void gestorVeApenasODepartamentoGerenciado() { }
@Test void gestorQuePedeOutroDepartamentoRecebeTrezentosETres() { }
@Test void adminDaEmpresaVeAEmpresaInteira() { }
@Test void colaboradorRecebeTrezentosETresNosAgregados() { }
@Test void platformAdminRecebeTrezentosETresNaFaseUm() { }

// Catálogo
@Test void catalogoTrazAsQuatroColunasSeparadas() { }
@Test void catalogoNaoProduzIndiceUnicoDeEficacia() { /* nenhum campo combina as medidas */ }
@Test void catalogoNaoExpoeRespostaIndividual() { }
@Test void catalogoSoEhAcessivelAoAdminDaEmpresa() { }
@Test void variacaoUsaSnapshotGravadoNaConclusao() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='*Agregados*Test,*CatalogoEficacia*Test,CatalogoAprendizadoControllerTest'`
Esperado: FALHA.

- [ ] **Passo 3: Implementar os agregados, o catálogo e as rotas**

Piso de supressão: **cinco, aplicado ao denominador de cada estatística publicada** — cinco concluintes para o agregado departamental, cinco respondentes para a nota média, cinco tentativas avaliadas para a taxa de aprovação. Cada célula é avaliada de forma independente, então uma linha pode ter alcance publicado e nota suprimida. Supressão devolve estado próprio, nunca zero. Rotas `GET /agregados` e `GET /catalogo`. O `PLATFORM_ADMIN` recebe `403` nos agregados na fase 1, conforme o faseamento da Seção 7.7 da especificação.

A coluna de variação lê o snapshot gravado na conclusão da oferta, não recalcula o período anterior.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest='*aprendizado*'`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): agregados com supressao e catalogo de eficacia"
```

---

## Tarefa 12: Geração offline das lições

**Arquivos:**
- Criar: `application/GerarLicoesUseCase.java`, `ResultadoGeracao.java`, `LicaoNaoPublicavelException.java`
- Criar: `application/spi/GeradorLicao.java`
- Criar: `application/internal/GerarLicoesService.java`, `ConformidadeLicao.java`
- Criar: `infrastructure/geracao/GeradorLicaoGatewayIa.java`
- Criar: `interfaces/GeracaoLicoesController.java`
- Teste: `GerarLicoesServiceTest.java`, `ConformidadeLicaoTest.java`, `GeradorLicaoGatewayIaTest.java`

**Interfaces:**
- Consome: Tarefas 2, 3, 4; `gatewayia::api` (`GerarRespostaIaUseCase`).
- Consome também: Tarefa 9 (`RecuperadorCorpus`, `MaterialRecuperado`).
- Produz: `GerarLicoesUseCase.gerar() : ResultadoGeracao`, com `publicadas() : int`, `reprovadas() : List<ReprovacaoLicao>` e, em cada reprovação, o código da técnica, o perfil e o motivo. `GeradorLicao.gerar(Tecnica, String perfil, MaterialRecuperado) : LicaoGerada`, onde `LicaoGerada` traz os quatro blocos de texto e a `Procedencia`; `ConformidadeLicao.verificar(LicaoGerada, Rubrica) : Optional<String>`, vazio quando conforme e com o motivo quando reprovada. `LicaoGerada`, `ReprovacaoLicao` e `ResultadoGeracao` são criados nesta tarefa.

- [ ] **Passo 1: Escrever os testes que falham**

```java
// Conformidade — porta de publicação
@Test void licaoSemProcedenciaCompletaNaoEhPublicada() { }
@Test void licaoCujoEnunciadoNaoTrazTodosOsMarcadoresObrigatoriosNaoEhPublicada() { }
@Test void licaoConformeEhPublicada() { }
@Test void reprovacaoInformaOMotivo() { }

// Serviço
@Test void geraDezesseteLicoesParaAsNoveTecnicasEOsPerfisAlvo() { }
@Test void geracaoLeApenasCorpusCommitado() { /* nenhuma leitura fora de learning_corpus_entries e learning_techniques */ }
@Test void materialEnviadoAoLlmNaoContemConteudoDePromptDeUsuario() { }
@Test void falhaDoProvedorNaoDeixaLicaoParcialPersistida() { }
@Test void resultadoRecusadoOuIncompletoDoGatewayNaoPublica() { }

// Atribuição do consumo — tenant de plataforma
@Test void contextoUsoIaDaGeracaoUsaOTenantDePlataformaMaestro() { }
@Test void contextoUsoIaDaGeracaoUsaOUsuarioTecnicoDaPlataforma() { }
@Test void nenhumTenantDeNegocioRecebeMetadadoDaGeracao() { }
@Test void geracaoFalhaComMensagemClaraQuandoOModeloNaoEstaAutorizadoParaOTenant() { }

// Rota
@Test void apenasPlatformAdminDisparaAGeracao() { }
@Test void tenantAdminRecebeTrezentosETres() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest='*GerarLicoes*,*Conformidade*,*GeradorLicao*'`
Esperado: FALHA.

- [ ] **Passo 3: Implementar a geração**

`GeradorLicaoGatewayIa` monta a `SolicitacaoIa` com o prompt pedagógico, passando os trechos recuperados e os marcadores obrigatórios como restrição. O `ContextoUsoIa` usa o **tenant de plataforma `MAESTRO` e o usuário técnico dele**, lidos de propriedade de configuração — nunca uma empresa de negócio. É a decisão da Seção 8.3 da especificação, e o contrato do gateway não admite alternativa: `tenantId` e `usuarioId` são obrigatórios, e o modelo precisa estar `AUTORIZADO` no catálogo daquele tenant, ou a chamada é recusada antes do provedor.

`ConformidadeLicao` é a porta de publicação: procedência completa e todos os marcadores obrigatórios presentes no enunciado. Reprovada não é persistida. Rota `POST /geracao`, restrita a `PLATFORM_ADMIN`.

Nos testes, `GeradorLicao` é substituído por duplo. Nenhum teste chama a OpenAI.

- [ ] **Passo 4: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest='*aprendizado*'`
Esperado: PASSA.

- [ ] **Passo 5: Commit**

```bash
git commit -am "feat(aprendizado): geracao offline das licoes com porta de conformidade"
```

---

## Tarefa 13: Seed do corpus e fixture de demonstração

**Arquivos:**
- Criar: `backend/src/main/resources/db/migration/V41__learning_seed_corpus.sql`
- Criar: `scripts/environment/seed-aprendizado-demo.sql`
- Teste: `backend/src/test/.../aprendizado/SeedCorpusTest.java`

**Interfaces:**
- Consome: Tarefas 1 e 3 (esquema).
- Produz: nove técnicas com rubricas, os trechos globais de corpus, as regras de gatilho e o tenant de plataforma, carregados por migration. Histórico sintético da empresa `C01` em script separado.

- [ ] **Passo 1: Escrever os testes que falham**

```java
@Test void seedCarregaAsNoveTecnicasDoCatalogo() { /* ML-P01..P03, ML-I01..I03, ML-G01..G03 */ }
@Test void todaTecnicaTemRubricaComPeloMenosUmCriterioObrigatorio() { }
@Test void todaTecnicaTemPeloMenosUmMarcadorObrigatorio() { }
@Test void todaTecnicaTemPeloMenosUmPerfilAlvo() { }
@Test void todaTecnicaTemTrechoGlobalDePoliticaEMoldeDeExemplo() { }
@Test void seedCarregaUmaRegraDeGatilhoPorTecnica() { }
@Test void regrasDeMl_p02EMl_p03NascemInativas() { /* ativo = false ate calibracao */ }
@Test void regrasDeMl_p01Ml_i02EMl_g01NascemAtivas() { }
@Test void nenhumaRegraAtivaDependeDeLimiarNaoCalibrado() { }
@Test void scriptDeDemonstracaoNaoEstaEmDbMigration() { /* fixture não é migration de produção */ }

// Tenant de plataforma
@Test void seedCriaOTenantDePlataformaMaestro() { }
@Test void seedCriaOUsuarioTecnicoVinculadoAoTenantMaestro() { }
@Test void seedAutorizaGpt4oMiniNoCatalogoDoTenantMaestro() { }
@Test void tenantMaestroNaoTemOrcamentoDefinido() { }
@Test void tenantMaestroNaoTemPoliticaDeCustoRestritiva() { }
@Test void tenantMaestroNaoEhUmaDasDezoitoEmpresasSinteticas() { }
```

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `./mvnw test -Dtest=SeedCorpusTest`
Esperado: FALHA.

- [ ] **Passo 3: Escrever a migration de seed**

Conteúdo curado das nove técnicas, revisado pela equipe em PR antes deste commit — a migration é o que torna a revisão auditável, conforme a Seção 8.1 da especificação. O rascunho produzido com apoio de IA não entra sem revisão.

A mesma migration cria o **tenant de plataforma `MAESTRO`**, o usuário técnico dele e a entrada `AUTORIZADO` de OpenAI + `gpt-4o-mini` no catálogo desse tenant, conforme a Seção 8.3 da especificação. Sem essas três linhas a Tarefa 12 é recusada pelo gateway antes de chegar ao provedor. Nenhum orçamento e nenhuma política restritiva de custo ou de tokens de saída para esse tenant.

As regras de gatilho de `ML-P02` e `ML-P03` entram com `ativo = false`. Os valores 85 % e 1 200 vão no seed como propostas registradas, não como limiares em vigor.

- [ ] **Passo 4: Escrever a fixture de demonstração**

`scripts/environment/seed-aprendizado-demo.sql`, junto das fixtures de demonstração existentes e **fora** de `db/migration`. Semeia ofertas, progresso, resultados e notas da empresa `C01` em volume que respeite os pisos de supressão: pelo menos 5 concluintes por departamento exibido e 5 respondentes por lição exibida. Toca somente tabelas `learning_*`; não altera `ai_usage_logs` nem qualquer indicador do MVP.

- [ ] **Passo 5: Rodar para verificar que passam**

Rodar: `./mvnw test -Dtest=SeedCorpusTest` e `./mvnw verify -Ppostgres-integration`
Esperado: PASSA em ambos.

- [ ] **Passo 6: Commit**

```bash
git commit -am "feat(aprendizado): seed do corpus curado e fixture de demonstracao"
```

---

## Tarefa 14: ADR-010 e fechamento dos gates

**Arquivos:**
- Criar: `docs/architecture/adr/ADR-010-modulo-aprendizado.md`
- Modificar: `docs/architecture/adr/README.md`
- Modificar: `docs/architecture/c4/03-modulos-backend.md`

**Interfaces:**
- Consome: todas as tarefas anteriores.
- Produz: a decisão arquitetural registrada e o build verde sob os gates.

- [ ] **Passo 1: Escrever o ADR-010**

A partir de `ADR-000-modelo.md`, com as onze seções obrigatórias. Conteúdo conforme a Seção 11 da especificação: decisão principal, as três alternativas rejeitadas com seus motivos, critérios de conformidade e relação com o C4. Status `Proposto` até a aprovação no Pull Request.

- [ ] **Passo 2: Atualizar o índice de ADRs e o diagrama de módulos**

Acrescentar a linha do ADR-010 ao índice. Acrescentar o nono módulo e as novas arestas ao diagrama de módulos do backend, com os mesmos nomes usados no código.

- [ ] **Passo 3: Rodar a verificação completa**

Rodar: `./mvnw verify`
Esperado: PASSA, com JaCoCo em linhas ≥ 86 % e branches ≥ 90 %, e complexidade máxima ≤ 10.

Se a cobertura ficar abaixo do gate, a correção é cortar escopo da fase 1 — não reduzir teste. O Jenkins aplica delta de tolerância zero e nada entra na `main` abaixo do gate.

- [ ] **Passo 4: Rodar a suíte de integração no PostgreSQL**

Rodar: `./mvnw verify -Ppostgres-integration`
Esperado: PASSA.

- [ ] **Passo 5: Commit e abertura do Pull Request**

```bash
git add docs/architecture
git commit -m "docs(arquitetura): registra ADR-010 do modulo de aprendizado"
git push -u origin feature/SUI-389-microlearning-aprendizado
```

Abrir PR vinculado à SUI-389, solicitando revisão de pelo menos outro integrante, conforme a convenção do projeto.

---

## Tarefa 15: Contrato OpenAPI

**Arquivos:**
- Criar: `backend/src/main/resources/static/openapi/aprendizado-v1.yaml`
- Criar: `docs/api/aprendizado.md`
- Teste: `interfaces/AprendizadoOpenApiTest.java`

**Interfaces:**
- Consome: Tarefas 8 a 12 (rotas publicadas).
- Produz: o contrato que o BFF e o frontend consomem.

- [ ] **Passo 1: Escrever o teste que falha**

```java
@Test void todaRotaDeAprendizadoEstaNoOpenApi() { /* compara rotas mapeadas com os paths do YAML */ }
@Test void todoCodigoDeErroDocumentadoExisteNoHandler() { }
@Test void nenhumSchemaExpoeTextoSubmetidoOuRubrica() { }
```

O terceiro teste importa: o contrato é público e não pode vazar o gabarito do desafio nem sugerir que o texto é armazenado.

- [ ] **Passo 2: Rodar para verificar que falha**

Rodar: `./mvnw test -Dtest=AprendizadoOpenApiTest`
Esperado: FALHA.

- [ ] **Passo 3: Escrever o YAML e o documento de API**

No padrão de `oportunidades-recorrencia-v1.yaml`. O `docs/api/aprendizado.md` descreve operações, perfis, estados e erros, como os demais contratos do projeto.

- [ ] **Passo 4: Rodar para verificar que passa, e commitar**

```bash
git commit -am "docs(aprendizado): contrato OpenAPI da jornada"
```

---

## Tarefa 16: BFF

**Arquivos:**
- Criar: `bff/src/domain/aprendizado/`, `bff/src/application/aprendizado/`, `bff/src/infrastructure/aprendizado/`
- Teste: `bff/test/aprendizado.test.js`

**Interfaces:**
- Consome: Tarefa 15 (contrato).
- Produz: `/api/bff/aprendizado/*`, lista fechada de operações.

- [ ] **Passo 1: Escrever os testes que falham**

```js
test('encaminha o bearer sem reescrever o escopo')
test('rejeita operacao fora da lista fechada')
test('resolve o destino pela sessao, nunca por parametro do cliente')
test('mapeia indisponibilidade do backend para 503 UPSTREAM_UNAVAILABLE')
test('mapeia falha interna do backend para 502 DASHBOARD_ERROR')
test('propaga a chave de idempotencia da submissao sem alterar')
test('nao registra em log o texto submetido no desafio')
```

A lista fechada é critério de aceite da SUI-392: o BFF encaminha só as operações nomeadas, nunca um proxy genérico. O último teste fecha a ADR-007 também no BFF — não adianta o backend não gravar se o BFF registra.

- [ ] **Passo 2: Rodar para verificar que falham**

Rodar: `cd bff && node --test`
Esperado: FALHA.

- [ ] **Passo 3: Implementar as rotas**

No padrão das rotas de dashboard existentes: sem acesso a banco, encaminhando o Bearer, com o backend como autoridade de RBAC e isolamento.

- [ ] **Passo 4: Rodar para verificar que passam, e commitar**

```bash
git commit -am "feat(bff): rotas da jornada de aprendizado"
```

---

## Tarefa 17: Jornada no navegador

**Arquivos:**
- Criar: `frontend/e2e/aprendizado.spec.ts`
- Criar: `scripts/environment/conta-sintetica-aprendizado.sql`

**Interfaces:**
- Consome: Tarefas 13 e 16 (conteúdo semeado e BFF).
- Produz: a evidência que a Definition of Done da SUI-392 exige.

- [ ] **Passo 1: Escrever o cenário que falha**

```ts
test('colaborador percorre teoria, conceito, pratica e desafio e recebe o resultado por criterio')
test('desafio reprovado mostra quais criterios faltaram e permite nova tentativa')
test('oferta dispensada sai da lista')
test('nota de utilidade e registrada ao concluir')
```

- [ ] **Passo 2: Rodar para verificar que falha**

Rodar: `cd frontend && npx playwright test aprendizado`
Esperado: FALHA.

- [ ] **Passo 3: Preparar a conta sintética e implementar o cenário**

A conta vive em `scripts/environment`, junto das fixtures de demonstração. Usa a empresa `C01` e um colaborador com ocorrência de segurança no período, para que `ML-P01` seja ofertada automaticamente.

- [ ] **Passo 4: Rodar para verificar que passa, e commitar**

```bash
git commit -am "test(aprendizado): jornada do colaborador no navegador"
```

---

## Ordem de execução

As tarefas não precisam rodar na ordem numérica. Esta ordem fecha primeiro o que a apresentação mostra, de modo que, se o tempo acabar, o que estiver pronto seja o que a banca vê:

| Fase | Tarefas | Resultado ao fim |
| --- | --- | --- |
| A — núcleo | 1 a 4 | Módulo, tabelas e persistência |
| B — jornada | 5 a 11 | Oferta, lição, desafio e agregados funcionando |
| C — conteúdo | 13 | Corpus semeado; já dá para ver lição real |
| D — ponta a ponta | 15, 16, 17 | Contrato, BFF e jornada no navegador — **a cena da demonstração** |
| E — geração | 12 | Variantes por IA; entra na demo se validada até 21/11 |
| F — fechamento | 14 | ADR, C4 e gates |

A fase E é a única cuja ausência já tem contingência decidida: sem ela, a demonstração usa as lições curadas e identifica a origem na tela.

## Próximos planos

- **Frontend além da jornada:** dica contextual que não cria oferta, tela de catálogo de eficácia para o administrador, cenas do gestor e do administrador (SUI-404 e SUI-405), componente do mascote (SUI-403), respeitando as pendências de acessibilidade das SUI-312 e SUI-313.
