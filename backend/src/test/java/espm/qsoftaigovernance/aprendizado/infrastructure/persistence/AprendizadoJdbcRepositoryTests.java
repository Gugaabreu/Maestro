package espm.qsoftaigovernance.aprendizado.infrastructure.persistence;

import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Pessoa;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.aprendizado.domain.Oferta;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.CONCLUIDA;
import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.EXPIRADA;
import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.INICIADA;
import static espm.qsoftaigovernance.aprendizado.domain.Oferta.Estado.OFERECIDA;
import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:aprendizado_jdbc;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "finops.alertas.agendamento-habilitado=false"
})
@ActiveProfiles("test")
@Transactional
class AprendizadoJdbcRepositoryTests {
    private static final String EMPRESA = "EMP-APRENDIZADO-JDBC";
    private static final String COLABORADOR = "COLABORADOR-JDBC";
    private static final String COMPETENCIA = "2026-11";
    private static final Instant INICIO = Instant.parse("2026-11-01T00:00:00Z");
    private static final String VERSAO_INICIAL = "jdbc-v1";
    private static final String RUBRICA = """
            {"marcadoresObrigatorios":["[DADO_FICTICIO]"],"termosChave":["classificar"],
             "criterios":[{"codigo":"MARCADOR","obrigatorio":true,
                          "verificacao":{"tipo":"PRESENCA_DE_MARCADOR","marcadores":["[DADO_FICTICIO]"]},
                          "feedback":"Informe o marcador."}]}
            """;

    @Autowired
    private AprendizadoRepository repositorio;

    @Autowired
    private espm.qsoftaigovernance.aprendizado.application.spi.CatalogoEficaciaRepository catalogoEficacia;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void consultaCatalogoDeEficaciaSemExporRegistrosIndividuais() {
        var pessoa = cadastrarColaborador();
        var licao = publicarLicao(cadastrarTecnica(VERSAO_INICIAL, true), VERSAO_INICIAL);
        repositorio.inserir(pessoa, novaOferta(licao, OFERECIDA, INICIO, COMPETENCIA));

        var itens = catalogoEficacia.consultar(EMPRESA, null,
                java.time.LocalDate.of(2026, 10, 31), java.time.LocalDate.of(2026, 12, 2));

        assertThat(itens).hasSize(1);
        assertThat(itens.getFirst().codigo()).isNotBlank();
        assertThat(itens.getFirst().oferecida()).isTrue();
        assertThat(itens.getFirst().iniciada()).isFalse();
        assertThat(itens.getFirst().concluida()).isFalse();
        assertThat(itens.getFirst().sucessoAntes()).isNull();
    }

    @Test
    void consultaContabilizaConclusaoNoPeriodoMesmoQuandoOfertaFoiAnterior() {
        var pessoa = cadastrarColaborador();
        var departamentoOriginal = EMPRESA + "-DEP";
        var departamentoAtual = EMPRESA + "-DEP-ATUAL";
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Operações atuais', 'operações atuais')
                """, departamentoAtual, EMPRESA);
        jdbc.update("""
                INSERT INTO employee_membership_history
                    (company_id, employee_id, department_id, active, valid_from, valid_to)
                VALUES (?, ?, ?, TRUE, TIMESTAMP '2025-01-01 00:00:00', TIMESTAMP '2026-11-20 00:00:00'),
                       (?, ?, ?, TRUE, TIMESTAMP '2026-11-20 00:00:00', NULL)
                """, EMPRESA, COLABORADOR, departamentoOriginal,
                EMPRESA, COLABORADOR, departamentoAtual);
        jdbc.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES ('TOOL-EFICACIA', 'Ferramenta eficácia', 'Teste', 'Assistente', 'Corporativa')
                """);
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family,
                    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens)
                VALUES ('MODEL-EFICACIA', 'TOOL-EFICACIA', 'Modelo eficácia', 'Teste', 0, 0)
                """);
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                    ai_tool_id, model_id, application, request_count, input_tokens, output_tokens,
                    latency_ms, request_status, cost_center)
                VALUES
                  ('USO-EFICACIA-ANTERIOR', TIMESTAMP '2026-10-15 10:00:00', ?, ?, ?,
                   'TOOL-EFICACIA', 'MODEL-EFICACIA', 'Teste', 2, 150, 50, 100, 'error', 'TESTE'),
                  ('USO-EFICACIA-ATUAL-ORIGINAL', TIMESTAMP '2026-11-10 10:00:00', ?, ?, ?,
                   'TOOL-EFICACIA', 'MODEL-EFICACIA', 'Teste', 2, 80, 20, 100, 'success', 'TESTE'),
                  ('USO-EFICACIA-OUTRO-DEP', TIMESTAMP '2026-11-20 10:00:00', ?, ?, ?,
                   'TOOL-EFICACIA', 'MODEL-EFICACIA', 'Teste', 100, 10000, 10000, 100, 'error', 'TESTE')
                """, COLABORADOR, EMPRESA, departamentoOriginal,
                COLABORADOR, EMPRESA, departamentoOriginal,
                COLABORADOR, EMPRESA, departamentoAtual);
        var licao = publicarLicao(cadastrarTecnica(VERSAO_INICIAL, true), VERSAO_INICIAL);
        var oferta = novaOferta(licao, INICIADA, Instant.parse("2026-10-01T00:00:00Z"), "2026-10");
        repositorio.inserir(pessoa, oferta);
        repositorio.registrarPasso(oferta.id(), Oferta.Passo.TEORIA, Instant.parse("2026-10-02T00:00:00Z"));
        repositorio.registrarTentativa(oferta.id(), new AprendizadoRepository.Tentativa(
                1, "periodo-conclusao", true, java.util.List.of("DADO"), java.util.List.of(),
                Instant.parse("2026-11-15T00:00:00Z")));
        repositorio.atualizarEstado(pessoa, oferta.id(), CONCLUIDA);

        var itens = catalogoEficacia.consultar(EMPRESA, departamentoOriginal,
                java.time.LocalDate.of(2026, 11, 1), java.time.LocalDate.of(2026, 12, 1));
        var itensDepartamentoAtual = catalogoEficacia.consultar(EMPRESA, departamentoAtual,
                java.time.LocalDate.of(2026, 11, 1), java.time.LocalDate.of(2026, 12, 1));

        assertThat(itens).hasSize(1);
        assertThat(itens.getFirst().oferecida()).isFalse();
        assertThat(itens.getFirst().iniciada()).isFalse();
        assertThat(itens.getFirst().concluida()).isTrue();
        assertThat(itens.getFirst().sucessoAntes()).isEqualByComparingTo("0.00");
        assertThat(itens.getFirst().sucessoDepois()).isEqualByComparingTo("100.00");
        assertThat(itens.getFirst().tokensAntes()).isEqualByComparingTo("100.00");
        assertThat(itens.getFirst().tokensDepois()).isEqualByComparingTo("50.00");
        assertThat(itensDepartamentoAtual).isEmpty();
    }

    @Test
    void impedeDuasOfertasAbertasDaMesmaLicaoNaCompetencia() {
        var pessoa = cadastrarColaborador();
        var licao = publicarLicao(cadastrarTecnica(VERSAO_INICIAL, true), VERSAO_INICIAL);
        var original = novaOferta(licao, OFERECIDA, INICIO, COMPETENCIA);
        repositorio.inserir(pessoa, original);

        var inicioDuplicado = novaOferta(licao, INICIADA, INICIO, COMPETENCIA);
        assertThatThrownBy(() -> repositorio.inserir(pessoa, inicioDuplicado))
                .isInstanceOf(DataIntegrityViolationException.class);

        repositorio.atualizarEstado(pessoa, original.id(), INICIADA);
        var ofertaDuplicada = novaOferta(licao, OFERECIDA, INICIO, COMPETENCIA);
        assertThatThrownBy(() -> repositorio.inserir(pessoa, ofertaDuplicada))
                .isInstanceOf(DataIntegrityViolationException.class);

        var outroMes = novaOferta(licao, OFERECIDA, Instant.parse("2026-12-01T00:00:00Z"), "2026-12");
        repositorio.inserir(pessoa, outroMes);

        assertThat(repositorio.ofertas(pessoa)).extracting(publicacao -> publicacao.oferta().id())
                .containsExactly(outroMes.id(), original.id());
    }

    @Test
    void preservaOfertasConcluidasEExpiradasAoReofertarNaMesmaCompetencia() {
        var pessoa = cadastrarColaborador();
        var licao = publicarLicao(cadastrarTecnica(VERSAO_INICIAL, true), VERSAO_INICIAL);
        var primeira = novaOferta(licao, INICIADA, INICIO, COMPETENCIA);
        repositorio.inserir(pessoa, primeira);
        repositorio.atualizarEstado(pessoa, primeira.id(), CONCLUIDA);

        var segunda = novaOferta(licao, OFERECIDA, Instant.parse("2026-11-08T00:00:00Z"), COMPETENCIA);
        repositorio.inserir(pessoa, segunda);
        repositorio.atualizarEstado(pessoa, segunda.id(), EXPIRADA);

        var terceira = novaOferta(licao, OFERECIDA, Instant.parse("2026-11-15T00:00:00Z"), COMPETENCIA);
        repositorio.inserir(pessoa, terceira);

        assertThat(repositorio.ofertas(pessoa)).extracting(publicacao -> publicacao.oferta().estado())
                .containsExactly(OFERECIDA, EXPIRADA, CONCLUIDA);
        assertThat(repositorio.ofertas(pessoa)).extracting(publicacao -> publicacao.oferta().id())
                .containsExactly(terceira.id(), segunda.id(), primeira.id());
    }

    @Test
    void permiteHistoricoDeVersoesComUmUnicoCodigoAtivo() {
        var publicada = cadastrarTecnica(VERSAO_INICIAL, true);
        var licaoInicial = publicarLicao(publicada, VERSAO_INICIAL);
        assertThatThrownBy(() -> cadastrarTecnica("jdbc-v2", true))
                .isInstanceOf(DataIntegrityViolationException.class);

        var seguinte = cadastrarTecnica("jdbc-v2", false);
        var licaoSeguinte = publicarLicao(seguinte, "jdbc-v2");
        cadastrarTecnica("jdbc-v3", false);
        assertThatThrownBy(() -> alterarAtivacao(seguinte, true))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repositorio.catalogo("COLLABORATOR"))
                .filteredOn(licao -> "ML-P97".equals(licao.codigo()))
                .extracting(Licao::id)
                .containsExactly(licaoInicial);

        alterarAtivacao(publicada, false);
        alterarAtivacao(seguinte, true);
        assertThat(repositorio.catalogo("COLLABORATOR"))
                .filteredOn(licao -> "ML-P97".equals(licao.codigo()))
                .extracting(Licao::id)
                .containsExactly(licaoSeguinte);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_techniques WHERE code = 'ML-P97'", Integer.class))
                .isEqualTo(3);
    }

    @Test
    void aceitaRegraAutomaticaERecusaPersistirPedidoComoGatilho() {
        var tecnica = cadastrarTecnica(VERSAO_INICIAL, true);

        assertThatThrownBy(() -> cadastrarRegra(tecnica, "PEDIDO"))
                .isInstanceOf(DataIntegrityViolationException.class);
        cadastrarRegra(tecnica, "OCORRENCIA");

        assertThat(repositorio.regras(EMPRESA))
                .filteredOn(regra -> tecnica.equals(regra.tecnicaId()))
                .extracting(Regra::tipo)
                .containsExactly("OCORRENCIA");
    }

    private Pessoa cadastrarColaborador() {
        String departamento = EMPRESA + "-DEP";
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, 'Empresa de teste', 'Tecnologia', 'Pequena', 1)
                """, EMPRESA);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Operações', 'operações')
                """, departamento, EMPRESA);
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date,
                    cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2025-01-01', 'TESTE', TRUE)
                """, COLABORADOR, EMPRESA, departamento, paraEmpresa(jdbc, EMPRESA));
        return new Pessoa(EMPRESA, COLABORADOR);
    }

    private UUID cadastrarTecnica(String versao, boolean ativa) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO learning_techniques (technique_id, code, title, lesson_type, target_roles,
                    target_duration_seconds, rubric, corpus_version, active)
                VALUES (?, 'ML-P97', 'Classificar itens fictícios', 'PROMPTS', CAST('["COLLABORATOR"]' AS JSONB),
                    90, CAST(? AS JSONB), ?, ?)
                """, id, RUBRICA, versao, ativa);
        return id;
    }

    private UUID publicarLicao(UUID tecnica, String versao) {
        var id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO learning_lessons (lesson_id, technique_id, role, theory, concept, practice,
                    challenge_statement, corpus_version, origin)
                VALUES (?, ?, 'COLLABORATOR', 'Teoria de teste', 'Conceito de teste', 'Prática de teste',
                    'Peça para classificar [DADO_FICTICIO].', ?, 'CURADA')
                """, id, tecnica, versao);
        return id;
    }

    private void alterarAtivacao(UUID tecnica, boolean ativa) {
        jdbc.update("UPDATE learning_techniques SET active = ? WHERE technique_id = ?", ativa, tecnica);
    }

    private void cadastrarRegra(UUID tecnica, String gatilho) {
        jdbc.update("""
                INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
                VALUES (?, ?, ?, TRUE, CAST('[]' AS JSONB), 1)
                """, UUID.randomUUID(), tecnica, gatilho);
    }

    private static Oferta novaOferta(UUID licao, Oferta.Estado estado, Instant instante, String periodo) {
        return new Oferta(UUID.randomUUID(), licao, null, estado, instante, periodo);
    }
}
