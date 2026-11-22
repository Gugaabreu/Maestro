package espm.qsoftaigovernance.dashboards;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarPerfisIaService;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarRecomendacoesIaService;
import espm.qsoftaigovernance.dashboards.application.internal.PublicarRecomendacoesIaLote;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
import espm.qsoftaigovernance.metricas.application.ConsultarEvidenciaFinOpsLote;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.LocalDate;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui377;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1"
})
@ActiveProfiles({"test", "homologacao"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PerfisIaEndpointTests {
    private static final String ABRIL = "?period=2025-04-01";
    private static final String MARCO = "?period=2025-03-01";
    private static final String AGREGADO = "distribuicao";
    private final HttpClient http = HttpClient.newHttpClient();
    @Value("${local.server.port}") private int porta;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private JsonMapper json;
    @Autowired private TokenProvider tokens;
    @Autowired private Clock clock;
    @Autowired private PerfisIaRepository repository;
    @Autowired private PublicarRecomendacoesIaLote recomendacoes;

    @BeforeAll
    void dados() {
        for (String empresa : new String[]{"C01", "OUTRA"}) {
            jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Pequena', 50)", empresa, empresa);
            var departamento = empresa + "-DEP";
            criarDepartamento(empresa, departamento);
            criarPessoa(empresa, departamento, empresa + "-COL", PapelAcesso.COLLABORATOR);
        }
        criarDepartamento("C01", "C01-OUT");
        criarPessoa("C01", "C01-DEP", "GESTOR", PapelAcesso.MANAGER);
        criarPessoa("C01", "C01-DEP", "ADMIN", PapelAcesso.TENANT_ADMIN);
        for (var empresa : new String[]{"C02", "C05", "C09"}) {
            jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Pequena', 50)", empresa, empresa);
            criarDepartamento(empresa, empresa + "-DEP");
            criarPessoa(empresa, empresa + "-DEP", empresa + "-ADMIN", PapelAcesso.TENANT_ADMIN);
        }
        jdbc.update("INSERT INTO demo_tenants VALUES ('C05', CURRENT_TIMESTAMP), ('C09', CURRENT_TIMESTAMP)");
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, full_name, password_hash, active, access_role)
                VALUES ('PLATFORM-SUI377', NULL, 'platform-sui377@example.com', 'Admin global', 'fixture', TRUE, 'PLATFORM_ADMIN')
                """);
        jdbc.update("INSERT INTO department_managers VALUES ('GESTOR', 'C01', 'C01-DEP')");
        jdbc.update("INSERT INTO demo_tenants VALUES ('C01', CURRENT_TIMESTAMP)");

        snapshot("C01-COL", "C01-DEP", "2025-03-01", null);
        snapshot("C01-COL", "C01-DEP", "2025-04-01", "BL");
        for (int n = 1; n < 30; n++) {
            var pessoa = "PESSOA-" + n;
            criarPessoa("C01", "C01-DEP", pessoa, null);
            snapshot(pessoa, "C01-DEP", "2025-04-01", "BL");
        }
        criarPessoa("C01", "C01-OUT", "COLEGA", PapelAcesso.COLLABORATOR);
        snapshot("COLEGA", "C01-OUT", "2025-04-01", "ER");
        snapshot("COLEGA", "C01-OUT", "2025-02-01", "ER");
        criarPessoa("C01", "C01-OUT", "TRANSFERIDO", null);
        snapshot("TRANSFERIDO", "C01-DEP", "2025-04-01", "ER");
        // Fronteiras de abril: 100 tokens e 10 dias ficam do lado breve e livre (Flauta).
        jdbc.update("""
                INSERT INTO ai_usage_profile_axis_cuts
                    (company_id, period, model_version, feature, boundary, cut_source, eligible_count)
                VALUES ('C01', DATE '2025-04-01', ?, 'tokens_per_request_3m', 250, 'COHORT_NATURAL_BREAK', 32),
                       ('C01', DATE '2025-04-01', ?, 'active_days_3m', 12.5, 'COHORT_NATURAL_BREAK', 32)
                """, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
        jdbc.update("INSERT INTO ai_tools VALUES ('SUI315', 'Ferramenta piloto', 'Provedor', 'Teste', 'Plano')");
        jdbc.update("""
                INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                VALUES ('C01', 'SUI315', 'Aprovado', DATE '2024-01-01')
                """);
        for (var depto : new String[]{"C01-DEP", "C01-OUT"}) {
            jdbc.update("""
                    INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id)
                    SELECT approved_ai_tool_id, company_id, ? FROM approved_ai_tools
                    WHERE company_id = 'C01' AND ai_tool_id = 'SUI315'
                    """, depto);
        }
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                VALUES ('SUI315-M', 'SUI315', 'Modelo piloto', 'Teste')
                """);
        faturamento("SUI315-ABR", "2025-04-01", null, "USD");
        faturamento("SUI315-OUT", "2025-10-01", "SUI315-M", "USD");
        faturamento("SUI315-NOV", "2025-11-01", null, "BRL");
    }

    @Test
    void publicaOrdemPersonalizadaEReferenciaSemMlSemDuplicar() throws Exception {
        var periodo = LocalDate.parse("2025-04-01");
        recomendacoes.publicar(periodo);
        assertThat(recomendacoes.publicar(periodo)).isZero();
        var flauta = json.readTree(getRecomendacoes("C01", "me" + ABRIL, token("C01-COL", "C01", PapelAcesso.COLLABORATOR)).body());
        var violoncelo = json.readTree(getRecomendacoes("C01", "me" + ABRIL, token("COLEGA", "C01", PapelAcesso.COLLABORATOR)).body());
        // Os eixos não medem ferramentas: nenhum perfil recebe o catálogo como primeira ação.
        assertThat(flauta.at("/acoes/0/regra_id").asString()).isEqualTo("REVISAR_USO_PROPRIO");
        assertThat(flauta.at("/acoes/0/profile_id").asString()).isEqualTo("BL");
        assertThat(flauta.at("/acoes/0/model_version").asString()).isEqualTo(ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
        assertThat(flauta.at("/acoes/1/regra_id").asString()).isEqualTo("EXPLORAR_CATALOGO_APROVADO");
        assertThat(flauta.at("/acoes/1/justificativa").asString()).contains("Há ferramentas aprovadas para sua área");
        assertThat(flauta.at("/acoes/0/evidencias").toString()).contains("active_days_3m")
                .doesNotContain("distinct_tools_3m", "success_rate_3m");
        assertThat(violoncelo.at("/acoes/0/regra_id").asString()).isEqualTo("REVISAR_USO_PROPRIO");
        assertThat(violoncelo.at("/acoes/0/profile_id").asString()).isEqualTo("ER");
        var persistido = jdbc.queryForObject("""
                SELECT s.payload FROM ai_recommendation_snapshots s
                JOIN ai_recommendation_batches b ON b.publication_id = s.publication_id
                WHERE s.scope_id = 'C01-COL' AND s.scope_type = 'PESSOAL' AND b.period = DATE '2025-04-01'
                ORDER BY s.publication_id DESC LIMIT 1
                """, String.class);
        assertThat(json.readTree(persistido).at("/referenciaSemMl/0").asString()).isEqualTo("REVISAR_USO_PROPRIO");
        assertThat(flauta.has("referenciaSemMl")).isFalse();
    }

    @Test
    void revalidaCatalogoSemExcluirHistorico() throws Exception {
        var periodo = LocalDate.parse("2025-04-01");
        recomendacoes.publicar(periodo);
        var token = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        jdbc.update("UPDATE approved_ai_tools SET approval_status = 'Bloqueado' WHERE ai_tool_id = 'SUI315'");
        try {
            var resposta = json.readTree(getRecomendacoes("C01", "me" + ABRIL, token).body());
            assertThat(resposta.path("acoes").size()).isOne();
            assertThat(resposta.at("/acoes/0/regra_id").asString()).isEqualTo("REVISAR_USO_PROPRIO");
            assertThat(resposta.at("/acoes/0/prioridade").asInt()).isOne();
            var gerente = json.readTree(getRecomendacoes("C01", "agregadas" + ABRIL,
                    token("GESTOR", "C01", PapelAcesso.MANAGER)).body());
            assertThat(gerente.path("estado_ml").asString()).isEqualTo("SEM_ACAO_ELEGIVEL");
            assertThat(gerente.path("acoes").size()).isZero();
            assertThat(recomendacoes.publicar(periodo)).isPositive();
            assertThat(recomendacoes.publicar(periodo)).isZero();
        } finally {
            jdbc.update("UPDATE approved_ai_tools SET approval_status = 'Aprovado' WHERE ai_tool_id = 'SUI315'");
        }
        var aposReaprovacao = json.readTree(getRecomendacoes("C01", "me" + ABRIL, token).body());
        assertThat(aposReaprovacao.path("acoes").size()).isOne();
        assertThat(recomendacoes.publicar(periodo)).isPositive();
        assertThat(json.readTree(getRecomendacoes("C01", "me" + ABRIL, token).body())
                .at("/acoes/1/regra_id").asString()).isEqualTo("EXPLORAR_CATALOGO_APROVADO");
    }

    @Test
    void transfereColaboradorSemExporCoorteAntigaNemOferecerCatalogoDeOutraArea() throws Exception {
        recomendacoes.publicar(LocalDate.parse("2025-04-01"));
        var gestor = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var pessoal = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        assertThat(json.readTree(getRecomendacoes("C01", "agregadas" + ABRIL, gestor).body())
                .path("estado_ml").asString()).isEqualTo("DISPONIVEL");
        jdbc.update("UPDATE employees SET department_id = 'C01-OUT' WHERE company_id = 'C01' AND employee_id = 'C01-COL'");
        try {
            var agregado = json.readTree(getRecomendacoes("C01", "agregadas" + ABRIL, gestor).body());
            assertThat(agregado.path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
            assertThat(agregado.path("acoes").size()).isZero();
            var proprio = json.readTree(getRecomendacoes("C01", "me" + ABRIL, pessoal).body());
            assertThat(proprio.path("acoes").size()).isOne();
            assertThat(proprio.at("/acoes/0/regra_id").asString()).isEqualTo("REVISAR_USO_PROPRIO");
        } finally {
            jdbc.update("UPDATE employees SET department_id = 'C01-DEP' WHERE company_id = 'C01' AND employee_id = 'C01-COL'");
        }
    }

    @Test
    void perfilInferidoComBaixoVolumeNaoGeraRecomendacao() throws Exception {
        var periodo = LocalDate.parse("2025-05-01");
        jdbc.update("""
                INSERT INTO ai_usage_profile_snapshots (
                    company_id, employee_id, department_id, period, model_version,
                    profile_status, usage_evidence_band, profile_id,
                    tokens_per_request_3m, active_days_3m
                ) VALUES
                ('C01', 'C01-COL', 'C01-DEP', ?, ?, 'ELIGIBLE',
                 'LOW_VOLUME_2_TO_4_REQUESTS', 'BL', 100, 2)
                """, periodo, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
        recomendacoes.publicar(periodo);
        var jwt = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var resposta = json.readTree(getRecomendacoes("C01", "me?period=2025-05-01", jwt).body());
        assertThat(resposta.path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
        assertThat(resposta.path("acoes").size()).isZero();
        assertThat(json.readTree(get("C01", "me?period=2025-05-01", jwt).body())
                .at("/resultado/profile_id").asString()).isEqualTo("BL");
    }

    @Test
    void rotinaOperacionalExigeTenantSinteticoEPeriodoCompleto() {
        var periodo = LocalDate.parse("2025-04-01");
        assertThatThrownBy(() -> recomendacoes.publicar(periodo.plusDays(1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> recomendacoes.publicar(LocalDate.now(clock).withDayOfMonth(1)))
                .isInstanceOf(IllegalArgumentException.class);
        var semTenant = mock(RecomendacoesIaRepository.class);
        var finOps = mock(ConsultarEvidenciaFinOpsLote.class);
        var ambiente = new MockEnvironment();
        ambiente.setActiveProfiles("homologacao");
        var lote = new PublicarRecomendacoesIaLote(repository, semTenant, finOps, ambiente, clock);
        assertThatThrownBy(() -> lote.publicar(periodo)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(finOps);
    }

    @Test
    void separaFinOpsPositivoZeroInconclusivoECoorteSuprimida() throws Exception {
        recomendacoes.publicar(LocalDate.parse("2025-04-01"));
        recomendacoes.publicar(LocalDate.parse("2025-03-01"));
        recomendacoes.publicar(LocalDate.parse("2025-10-01"));
        recomendacoes.publicar(LocalDate.parse("2025-11-01"));
        var admin = token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN);
        var gestor = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var pessoal = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var resultado = json.readTree(getRecomendacoes("C01", "agregadas" + ABRIL, admin).body());
        assertThat(resultado.at("/acoes/0/origem").asString()).isEqualTo("ML");
        assertThat(resultado.at("/acoes/0/evidencias/0/chave").asString()).isEqualTo("eligible_count");
        assertThat(resultado.at("/acoes/0/evidencias/0/valor").asInt()).isEqualTo(32);
        assertThat(resultado.at("/acoes/1/origem").asString()).isEqualTo("DETERMINISTICA");
        assertThat(resultado.at("/acoes/1/evidencias/0/chave").asString()).isEqualTo("MET-08");
        assertThat(resultado.at("/acoes/1/evidencias/0/valor").asInt()).isEqualTo(100);
        var zero = json.readTree(getRecomendacoes("C01", "agregadas?period=2025-10-01", admin).body());
        assertThat(zero.path("estado_finops").asString()).isEqualTo("CONCLUSIVO");
        assertThat(zero.path("acoes").size()).isZero();
        var inconclusivo = json.readTree(getRecomendacoes("C01", "agregadas?period=2025-11-01", admin).body());
        assertThat(inconclusivo.path("estado_finops").asString()).isEqualTo("INCONCLUSIVO");
        assertThat(inconclusivo.path("acoes").size()).isZero();
        var gerente = json.readTree(getRecomendacoes("C01", "agregadas" + MARCO, gestor).body());
        assertThat(gerente.path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
        assertThat(gerente.has("estado_finops")).isFalse();
        assertThat(gerente.path("acoes").size()).isZero();
        assertThat(json.readTree(getRecomendacoes("C01", "me" + MARCO, pessoal).body())
                .path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
        assertThat(json.readTree(getRecomendacoes("C01", "me?period=2025-01-01", pessoal).body())
                .path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
    }

    @Test
    void recusaRecomendacoesDeModeloAnteriorMesmoQuandoPerfisCoincidem() throws Exception {
        recomendacoes.publicar(LocalDate.parse("2025-04-01"));
        var lote = jdbc.queryForObject("""
                SELECT MAX(publication_id) FROM ai_recommendation_batches
                WHERE company_id = 'C01' AND period = DATE '2025-04-01'
                """, Long.class);
        var alterarVersao = """
                UPDATE ai_recommendation_snapshots SET payload = REPLACE(payload, ?, ?)
                WHERE publication_id = ?
                """;
        jdbc.update(alterarVersao, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION, ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION, lote);
        try {
            var pessoal = json.readTree(getRecomendacoes("C01", "me" + ABRIL,
                    token("C01-COL", "C01", PapelAcesso.COLLABORATOR)).body());
            assertThat(pessoal.path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
            assertThat(pessoal.path("acoes").size()).isZero();
            var empresa = json.readTree(getRecomendacoes("C01", "agregadas" + ABRIL,
                    token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN)).body());
            assertThat(empresa.path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
            assertThat(empresa.path("acoes").size()).isOne();
            assertThat(empresa.at("/acoes/0/origem").asString()).isEqualTo("DETERMINISTICA");
        } finally {
            jdbc.update(alterarVersao, ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION, lote);
        }
    }

    @Test
    void bloqueiaTrocaDeEscopoNaApiDeRecomendacoes() throws Exception {
        var pessoal = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var gestor = token("GESTOR", "C01", PapelAcesso.MANAGER);
        assertThat(getRecomendacoes("C01", "me" + ABRIL, null).statusCode()).isEqualTo(401);
        assertThat(getRecomendacoes("OUTRA", "me" + ABRIL, pessoal).statusCode()).isEqualTo(403);
        assertThat(getRecomendacoes("C01", "me" + ABRIL, gestor).statusCode()).isEqualTo(403);
        assertThat(getRecomendacoes("C01", "agregadas" + ABRIL, pessoal).statusCode()).isEqualTo(403);
        assertThat(getRecomendacoes("C01", "agregadas" + ABRIL + "&departmentId=C01-OUT", gestor).statusCode()).isEqualTo(400);
        var plataforma = token("PLATFORM-SUI377", null, PapelAcesso.PLATFORM_ADMIN);
        assertThat(json.readTree(getRecomendacoes("OUTRA", "agregadas" + ABRIL, plataforma).body())
                .path("estado_ml").asString()).isEqualTo("INDISPONIVEL");
    }

    @Test
    void migrationAceitaGeracaoPorEixosEBarraMisturaDeFeatures() {
        var junho = "2025-06-01";
        try {
            snapshotEixos("C01-COL", junho, "ER", 900, 20, null, null);
            snapshotEixos("COLEGA", junho, "BL", 120, 3, null, null);
            snapshotKmeans("C01-COL", "C01-DEP", junho, "P01");
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM ai_usage_profile_snapshots
                    WHERE employee_id = 'C01-COL' AND period = DATE '2025-06-01'
                    """, Integer.class)).isEqualTo(2);

            assertThatThrownBy(() -> snapshotEixos("PESSOA-1", junho, "EL", 900, 20, 2, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> snapshotEixos("PESSOA-2", junho, "EL", 900, 20, null, 0.9))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> snapshotEixos("PESSOA-3", junho, "BR", 900, null, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> snapshotEixos("PESSOA-4", junho, "BR", 900, -1, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> snapshotEixos("PESSOA-5", junho, "XX", 900, 20, null, null))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO ai_usage_profile_snapshots (
                        company_id, employee_id, department_id, period, model_version, profile_status,
                        usage_evidence_band, profile_id, tokens_per_request_3m, distinct_tools_3m,
                        success_rate_3m, active_days_3m
                    ) VALUES ('C01', 'PESSOA-6', 'C01-DEP', DATE '2025-06-01', 'sui376-kmeans-1.0.0',
                              'ELIGIBLE', 'FIVE_OR_MORE_REQUESTS', 'P01', 100, 2, 0.5, 10)
                    """)).isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO ai_usage_profile_snapshots (
                        company_id, employee_id, department_id, period, model_version, profile_status,
                        usage_evidence_band, profile_id, active_days_3m
                    ) VALUES ('C01', 'PESSOA-7', 'C01-DEP', DATE '2025-06-01', ?,
                              'INSUFFICIENT_HISTORY', 'ONE_REQUEST', NULL, 4)
                    """, ConsultarPerfisIaUseCase.AXES_MODEL_VERSION)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.update("DELETE FROM ai_usage_profile_snapshots WHERE period = DATE '2025-06-01'");
        }
    }

    @Test
    void geracaoKmeansAnteriorContinuaNoBancoMasNaoEhMaisServida() throws Exception {
        var pessoal = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var gestor = token("GESTOR", "C01", PapelAcesso.MANAGER);
        snapshotKmeans("C01-COL", "C01-DEP", "2025-04-01", "P02");
        for (int n = 1; n < 30; n++) snapshotKmeans("PESSOA-" + n, "C01-DEP", "2025-04-01", "P02");
        try {
            var proprio = json.readTree(get("C01", "me" + ABRIL, pessoal).body()).path("resultado");
            assertThat(proprio.path("model_version").asString()).isEqualTo(ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
            assertThat(proprio.path("profile_id").asString()).isEqualTo("BL");
            assertThat(proprio.path("distinct_tools_3m").isNull()).isTrue();

            var agregado = json.readTree(get("C01", AGREGADO + ABRIL, gestor).body());
            assertThat(agregado.path("model_version").asString()).isEqualTo(ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
            assertThat(agregado.path("distribution").size()).isEqualTo(4);
            assertThat(agregado.at("/distribution/0/eligible_count").asInt()).isEqualTo(30);
            assertThat(agregado.at("/majority/profile_id").asString()).isEqualTo("BL");
            assertThat(agregado.toString()).doesNotContain("\"P01\"", "\"P02\"");
        } finally {
            jdbc.update("DELETE FROM ai_usage_profile_snapshots WHERE model_version = ?",
                    ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION);
        }
    }

    private void snapshotEixos(String pessoa, String periodo, String perfil, Integer tokens, Integer dias,
                               Integer ferramentas, Double sucesso) {
        var departamento = jdbc.queryForObject(
                "SELECT department_id FROM employees WHERE company_id = 'C01' AND employee_id = ?", String.class, pessoa);
        jdbc.update("""
                INSERT INTO ai_usage_profile_snapshots (
                    company_id, employee_id, department_id, period, model_version, profile_status,
                    usage_evidence_band, profile_id, tokens_per_request_3m, distinct_tools_3m,
                    success_rate_3m, active_days_3m
                ) VALUES ('C01', ?, ?, ?, ?, 'ELIGIBLE', 'FIVE_OR_MORE_REQUESTS', ?, ?, ?, ?, ?)
                """, pessoa, departamento, LocalDate.parse(periodo), ConsultarPerfisIaUseCase.AXES_MODEL_VERSION,
                perfil, tokens, ferramentas, sucesso, dias);
    }

    private void faturamento(String id, String mes, String modelo, String moeda) {
        jdbc.update("""
                INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id, model_id,
                                        usage_quantity, total_cost, currency)
                VALUES (?, 'C01', ?, 'Provedor', 'SUI315', ?, 1, 100, ?)
                """, id, LocalDate.parse(mes), modelo, moeda);
    }

    @Test
    void devolveSomenteProprioHistoricoESeparaIneligibilidadeDeAusencia() throws Exception {
        var jwt = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var antes = json.readTree(get("C01", "me" + MARCO, jwt).body());
        assertThat(antes.path("employee_id").asString()).isEqualTo("C01-COL");
        assertThat(antes.at("/resultado/profile_status").asString()).isEqualTo("INSUFFICIENT_HISTORY");
        assertThat(antes.at("/resultado/tokens_per_request_3m").isNull()).isTrue();
        assertThat(antes.at("/resultado/tokens_per_request_3m_boundary").isNull()).isTrue();
        var resposta = get("C01", "me" + ABRIL, jwt);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        var depois = json.readTree(resposta.body());
        assertThat(depois.at("/resultado/model_version").asString()).isEqualTo(ConsultarPerfisIaUseCase.AXES_MODEL_VERSION);
        assertThat(depois.at("/resultado/profile_id").asString()).isEqualTo("BL");
        assertThat(depois.at("/resultado/profile_instrument").asString()).isEqualTo("Flauta");
        assertThat(depois.at("/resultado/profile_name").asString()).isEqualTo("pedidos mais curtos; uso concentrado em menos dias");
        assertThat(depois.at("/resultado/active_days_3m").asInt()).isEqualTo(10);
        assertThat(depois.at("/resultado/tokens_per_request_3m_boundary").asDouble()).isEqualTo(250.0);
        assertThat(depois.at("/resultado/active_days_3m_boundary").asDouble()).isEqualTo(12.5);
        assertThat(depois.at("/resultado/distinct_tools_3m").isNull()).isTrue();
        assertThat(depois.at("/resultado/success_rate_3m").isNull()).isTrue();
        assertThat(json.readTree(get("C01", "me", jwt).body()).path("resultado").isNull()).isTrue();
    }

    @Test
    void agregaDepartamentoVigenteSemIdentidadesEAplicaSupressao() throws Exception {
        var jwt = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var resposta = json.readTree(get("C01", AGREGADO + ABRIL, jwt).body());
        assertThat(resposta.path("department_id").asString()).isEqualTo("C01-DEP");
        assertThat(resposta.at("/distribution/0/eligible_count").asInt()).isEqualTo(30);
        assertThat(resposta.at("/distribution/1/profile_count").asInt()).isZero();
        assertThat(resposta.at("/majority/status").asString()).isEqualTo("DISPONIVEL");
        assertThat(resposta.at("/majority/profile_id").asString()).isEqualTo("BL");
        assertThat(resposta.at("/majority/profile_share").asDouble()).isEqualTo(1.0);
        assertThat(resposta.path("distribution").size()).isEqualTo(4);
        assertThat(resposta.at("/majority/rule_id").asString()).isEqualTo("REVISAR_USO_EQUIPE");
        assertThat(resposta.toString()).doesNotContain("employee_id", "TRANSFERIDO", "COLEGA");
        var respostaSuprimida = json.readTree(get("C01", AGREGADO + MARCO, jwt).body());
        var suprimida = respostaSuprimida.path("distribution");
        assertThat(suprimida.size()).isOne();
        assertThat(suprimida.get(0).path("eligible_count").isNull()).isTrue();
        assertThat(suprimida.get(0).path("profile_id").isNull()).isTrue();
        assertThat(respostaSuprimida.at("/majority/status").asString()).isEqualTo("SEM_PERFIS_ELEGIVEIS");
    }

    @Test
    void separaDepartamentoSemElegiveisDeMesSemPublicacao() throws Exception {
        var jwt = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var semCoorte = json.readTree(get("C01", AGREGADO + "?period=2025-02-01", jwt).body());
        assertThat(semCoorte.at("/distribution/0/sample_decision").asString())
                .isEqualTo("INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION");
        assertThat(semCoorte.at("/distribution/0/eligible_count").isNull()).isTrue();
        assertThat(semCoorte.at("/majority/status").asString()).isEqualTo("SEM_PERFIS_ELEGIVEIS");
        var semPublicacao = json.readTree(get("C01", AGREGADO + "?period=2025-01-01", jwt).body());
        assertThat(semPublicacao.path("distribution").isNull()).isTrue();
        assertThat(semPublicacao.path("model_version").isNull()).isTrue();
        assertThat(semPublicacao.has("majority")).isFalse();
    }

    @Test
    void administradorConsultaAgregadoEPlataformaAudita() throws Exception {
        var admin = token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN);
        var resposta = json.readTree(get("C01", AGREGADO + ABRIL, admin).body());
        assertThat(resposta.has("department_id")).isFalse();
        assertThat(resposta.has("majority")).isFalse();
        assertThat(resposta.path("distribution").size()).isEqualTo(4);
        assertThat(resposta.at("/distribution/3/profile_id").asString()).isEqualTo("ER");
        assertThat(resposta.at("/distribution/3/profile_count").asInt()).isEqualTo(2);
        var global = token("PLATFORM-SUI377", null, PapelAcesso.PLATFORM_ADMIN);
        assertThat(get("C01", AGREGADO + ABRIL, global).statusCode()).isEqualTo(200);
        assertThat(get("OUTRA", AGREGADO + ABRIL, global).body()).contains("\"distribution\":null");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = 'PLATFORM-SUI377' AND target_company_id = 'C01' AND result = 'SUCCESS'
                """, Integer.class)).isOne();
    }

    @Test
    void rejeitaSelecaoDeTerceirosEAcessoDiretoForaDoEscopo() throws Exception {
        var colaborador = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var gestor = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var admin = token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN);
        assertThat(get("C01", "me" + ABRIL, null).statusCode()).isEqualTo(401);
        assertThat(get("OUTRA", "me" + ABRIL, colaborador).statusCode()).isEqualTo(403);
        assertThat(get("C01", "me" + ABRIL, gestor).statusCode()).isEqualTo(403);
        assertThat(get("C01", AGREGADO + ABRIL, colaborador).statusCode()).isEqualTo(403);
        assertThat(get("OUTRA", AGREGADO + ABRIL, admin).statusCode()).isEqualTo(403);
        assertThat(get("C01", "me" + ABRIL + "&employeeId=COLEGA", colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C01", AGREGADO + ABRIL + "&departmentId=C01-OUT", gestor).statusCode()).isEqualTo(400);
        assertThat(get("C01", "me?period=2099-01-01", colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C01", "me?period=2025-04-05", colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C01", "me?period=0000-01-01", colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C".repeat(65), "me" + ABRIL, colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C01", "me?employeeId=COLEGA", colaborador).statusCode()).isEqualTo(400);
        assertThat(get("C01", "me" + ABRIL + "&period=2025-03-01", colaborador).statusCode()).isEqualTo(400);
        assertThatThrownBy(() -> snapshot("OUTRA-COL", "C01-DEP", "2025-04-01", "ER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ambienteSemHomologacaoMantemInferenciaIndisponivelMesmoComLotePresente() {
        var periodo = LocalDate.parse("2025-04-01");
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaMetricas("C01")).thenReturn(new EscopoEmpresaUseCase.ContextoMetricas("C01-COL", null));
        var ambiente = new MockEnvironment();
        ambiente.setActiveProfiles("dev");
        var service = new ConsultarPerfisIaService(repository, escopo, (usuario, empresa, origem) -> { }, ambiente);
        assertThat(repository.consultar("C01", "C01-COL", periodo)).isPresent();
        assertThat(service.consultarProprio("C01", periodo).resultado()).isNull();
        var snapshots = mock(RecomendacoesIaRepository.class);
        var finOps = mock(ConsultarEvidenciaFinOpsLote.class);
        var lote = new PublicarRecomendacoesIaLote(repository, snapshots, finOps, ambiente, clock);
        assertThatThrownBy(() -> lote.publicar(periodo)).isInstanceOf(IllegalStateException.class);
        var consulta = new ConsultarRecomendacoesIaService(snapshots, repository, escopo,
                (usuario, empresa, origem) -> { }, ambiente, clock);
        assertThat(consulta.consultar("C01", periodo, true).estadoMl().name()).isEqualTo("INDISPONIVEL");
        verifyNoInteractions(snapshots, finOps);
    }

    @Test
    void diagnosticoAplicaEscopoECalculaTresCenariosDaBaseImportada() throws Exception {
        var rota = "PROC-001/diagnostico";
        var admin = token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN);
        var resposta = get("C01", "processos", rota, admin);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        var repeticao = json.readTree(resposta.body());
        assertThat(repeticao.path("estado").asString()).isEqualTo("REPETICAO_PREDOMINANTE");
        assertThat(repeticao.at("/evidencias/casosComRepeticao").asInt()).isEqualTo(17);
        assertThat(repeticao.at("/fonte/versao").asString()).isEqualTo("1.1.0");
        assertThat(repeticao.hasNonNull("proposta")).isTrue();
        assertThat(resposta.body()).doesNotContain("CASE-001", "EVT-C01");

        var excecao = json.readTree(get("C05", "processos", rota,
                token("C05-ADMIN", "C05", PapelAcesso.TENANT_ADMIN)).body());
        assertThat(excecao.path("estado").asString()).isEqualTo("REPETICAO_PARCIAL_COM_EXCECOES");
        assertThat(excecao.at("/evidencias/casosComRotaExcepcional").asInt()).isEqualTo(4);
        var semAmostra = json.readTree(get("C09", "processos", rota,
                token("C09-ADMIN", "C09", PapelAcesso.TENANT_ADMIN)).body());
        assertThat(semAmostra.path("estado").asString()).isEqualTo("AMOSTRA_INSUFICIENTE");
        assertThat(semAmostra.at("/evidencias/casos").asInt()).isEqualTo(3);
        assertThat(semAmostra.at("/evidencias/casosComRepeticao").isNull()).isTrue();
        assertThat(semAmostra.path("proposta").isNull()).isTrue();

        assertThat(get("C05", "processos", rota, admin).statusCode()).isEqualTo(403);
        assertThat(get("C01", "processos", rota, null).statusCode()).isEqualTo(401);
        assertThat(get("C01", "processos", rota, token("GESTOR", "C01", PapelAcesso.MANAGER)).statusCode()).isEqualTo(403);
        assertThat(get("C01", "processos", rota, token("C01-COL", "C01", PapelAcesso.COLLABORATOR)).statusCode()).isEqualTo(403);
        assertThat(get("C01", "processos", rota, token("PLATFORM-SUI377", null, PapelAcesso.PLATFORM_ADMIN))
                .statusCode()).isEqualTo(403);
        assertThat(get("C01", "processos", rota + "?companyId=C05", admin).statusCode()).isEqualTo(400);
        assertThat(json.readTree(get("C01", "processos", "PROC-002/diagnostico", admin).body()).path("estado").asString())
                .isEqualTo("INDISPONIVEL");
        assertThat(json.readTree(get("C02", "processos", rota,
                token("C02-ADMIN", "C02", PapelAcesso.TENANT_ADMIN)).body()).path("estado").asString())
                .isEqualTo("INDISPONIVEL");
    }

    private void criarDepartamento(String empresa, String departamento) {
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES (?, ?, ?, ?)",
                departamento, empresa, departamento, departamento.toLowerCase(java.util.Locale.ROOT));
    }

    private void criarPessoa(String empresa, String departamento, String pessoa, PapelAcesso papel) {
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2024-01-01', TRUE)
                """, pessoa, empresa, departamento, paraEmpresa(jdbc, empresa));
        if (papel != null) {
            jdbc.update("""
                    INSERT INTO auth_users (user_id, company_id, email_normalized, full_name, password_hash, active, access_role)
                    VALUES (?, ?, ?, ?, 'fixture', TRUE, ?)
                    """, pessoa, empresa, pessoa.toLowerCase(java.util.Locale.ROOT) + "@example.com", pessoa, papel.name());
        }
    }

    /** Fixture principal: geração por eixos, a versão servida pela API. */
    private void snapshot(String pessoa, String departamento, String periodo, String perfil) {
        jdbc.update("""
                INSERT INTO ai_usage_profile_snapshots (
                    company_id, employee_id, department_id, period, model_version,
                    profile_status, usage_evidence_band, profile_id,
                    tokens_per_request_3m, active_days_3m
                ) VALUES
                ('C01', ?, ?, ?, ?, ?, 'FIVE_OR_MORE_REQUESTS', ?, ?, ?)
                """, pessoa, departamento, LocalDate.parse(periodo), ConsultarPerfisIaUseCase.AXES_MODEL_VERSION,
                perfil == null ? "INSUFFICIENT_HISTORY" : "ELIGIBLE",
                perfil, perfil == null ? null : 100, perfil == null ? null : 10);
    }

    /** Geração k-means anterior: continua no banco, mas não é mais servida. */
    private void snapshotKmeans(String pessoa, String departamento, String periodo, String perfil) {
        jdbc.update("""
                INSERT INTO ai_usage_profile_snapshots (
                    company_id, employee_id, department_id, period, model_version,
                    profile_status, usage_evidence_band, profile_id,
                    tokens_per_request_3m, distinct_tools_3m, success_rate_3m
                ) VALUES
                ('C01', ?, ?, ?, ?, 'ELIGIBLE', 'FIVE_OR_MORE_REQUESTS', ?, 100, 2, 0)
                """, pessoa, departamento, LocalDate.parse(periodo), ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION, perfil);
    }

    private String token(String id, String empresa, PapelAcesso papel) {
        return tokens.emitirAccessToken(id, empresa, papel, clock.instant()).valor();
    }

    private HttpResponse<String> get(String empresa, String rota, String token) throws Exception {
        return get(empresa, "perfis-ia", rota, token);
    }

    private HttpResponse<String> getRecomendacoes(String empresa, String rota, String token) throws Exception {
        return get(empresa, "recomendacoes-ia", rota, token);
    }

    private HttpResponse<String> get(String empresa, String recurso, String rota, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/v1/empresas/" + empresa + "/" + recurso + "/" + rota));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
