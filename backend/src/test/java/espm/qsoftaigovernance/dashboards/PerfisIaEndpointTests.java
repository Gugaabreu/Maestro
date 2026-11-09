package espm.qsoftaigovernance.dashboards;

import espm.qsoftaigovernance.dashboards.application.internal.ConsultarPerfisIaService;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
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
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, full_name, password_hash, active, access_role)
                VALUES ('PLATFORM-SUI377', NULL, 'platform-sui377@example.com', 'Admin global', 'fixture', TRUE, 'PLATFORM_ADMIN')
                """);
        jdbc.update("INSERT INTO department_managers VALUES ('GESTOR', 'C01', 'C01-DEP')");
        jdbc.update("INSERT INTO demo_tenants VALUES ('C01', CURRENT_TIMESTAMP)");

        snapshot("C01-COL", "C01-DEP", "2025-03-01", null);
        snapshot("C01-COL", "C01-DEP", "2025-04-01", "P01");
        for (int n = 1; n < 30; n++) {
            var pessoa = "PESSOA-" + n;
            criarPessoa("C01", "C01-DEP", pessoa, null);
            snapshot(pessoa, "C01-DEP", "2025-04-01", "P01");
        }
        criarPessoa("C01", "C01-OUT", "COLEGA", null);
        snapshot("COLEGA", "C01-OUT", "2025-04-01", "P02");
        snapshot("COLEGA", "C01-OUT", "2025-02-01", "P02");
        criarPessoa("C01", "C01-OUT", "TRANSFERIDO", null);
        snapshot("TRANSFERIDO", "C01-DEP", "2025-04-01", "P02");
    }

    @Test
    void devolveSomenteProprioHistoricoESeparaIneligibilidadeDeAusencia() throws Exception {
        var jwt = token("C01-COL", "C01", PapelAcesso.COLLABORATOR);
        var antes = json.readTree(get("C01", "me" + MARCO, jwt).body());
        assertThat(antes.path("employee_id").asString()).isEqualTo("C01-COL");
        assertThat(antes.at("/resultado/profile_status").asString()).isEqualTo("INSUFFICIENT_HISTORY");
        assertThat(antes.at("/resultado/tokens_per_request_3m").isNull()).isTrue();
        var resposta = get("C01", "me" + ABRIL, jwt);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        var depois = json.readTree(resposta.body());
        assertThat(depois.at("/resultado/profile_id").asString()).isEqualTo("P01");
        assertThat(depois.at("/resultado/distinct_tools_3m").asInt()).isEqualTo(2);
        assertThat(depois.at("/resultado/success_rate_3m").asDouble()).isZero();
        assertThat(json.readTree(get("C01", "me", jwt).body()).path("resultado").isNull()).isTrue();
    }

    @Test
    void agregaDepartamentoVigenteSemIdentidadesEAplicaSupressao() throws Exception {
        var jwt = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var resposta = json.readTree(get("C01", AGREGADO + ABRIL, jwt).body());
        assertThat(resposta.path("department_id").asString()).isEqualTo("C01-DEP");
        assertThat(resposta.at("/distribution/0/eligible_count").asInt()).isEqualTo(30);
        assertThat(resposta.at("/distribution/1/profile_count").asInt()).isZero();
        assertThat(resposta.toString()).doesNotContain("employee_id", "TRANSFERIDO", "COLEGA");
        var suprimida = json.readTree(get("C01", AGREGADO + MARCO, jwt).body()).path("distribution");
        assertThat(suprimida.size()).isOne();
        assertThat(suprimida.get(0).path("eligible_count").isNull()).isTrue();
        assertThat(suprimida.get(0).path("profile_id").isNull()).isTrue();
    }

    @Test
    void separaDepartamentoSemElegiveisDeMesSemPublicacao() throws Exception {
        var jwt = token("GESTOR", "C01", PapelAcesso.MANAGER);
        var semCoorte = json.readTree(get("C01", AGREGADO + "?period=2025-02-01", jwt).body());
        assertThat(semCoorte.at("/distribution/0/sample_decision").asString())
                .isEqualTo("INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION");
        assertThat(semCoorte.at("/distribution/0/eligible_count").isNull()).isTrue();
        var semPublicacao = json.readTree(get("C01", AGREGADO + "?period=2025-01-01", jwt).body());
        assertThat(semPublicacao.path("distribution").isNull()).isTrue();
        assertThat(semPublicacao.path("model_version").isNull()).isTrue();
    }

    @Test
    void administradorConsultaAgregadoEPlataformaAudita() throws Exception {
        var admin = token("ADMIN", "C01", PapelAcesso.TENANT_ADMIN);
        var resposta = json.readTree(get("C01", AGREGADO + ABRIL, admin).body());
        assertThat(resposta.has("department_id")).isFalse();
        assertThat(resposta.at("/distribution/1/profile_count").asInt()).isEqualTo(2);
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
        assertThatThrownBy(() -> snapshot("OUTRA-COL", "C01-DEP", "2025-04-01", "P02"))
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

    private void snapshot(String pessoa, String departamento, String periodo, String perfil) {
        jdbc.update("""
                INSERT INTO ai_usage_profile_snapshots VALUES
                ('C01', ?, ?, ?, 'sui376-kmeans-1.0.0', ?, 'FIVE_OR_MORE_REQUESTS', ?, ?, ?, ?)
                """, pessoa, departamento, LocalDate.parse(periodo), perfil == null ? "INSUFFICIENT_HISTORY" : "ELIGIBLE",
                perfil, perfil == null ? null : 100, perfil == null ? null : 2, perfil == null ? null : 0);
    }

    private String token(String id, String empresa, PapelAcesso papel) {
        return tokens.emitirAccessToken(id, empresa, papel, clock.instant()).valor();
    }

    private HttpResponse<String> get(String empresa, String rota, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/v1/empresas/" + empresa + "/perfis-ia/" + rota));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
