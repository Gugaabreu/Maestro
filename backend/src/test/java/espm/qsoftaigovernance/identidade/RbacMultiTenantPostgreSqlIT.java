package espm.qsoftaigovernance.identidade;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
class RbacMultiTenantPostgreSqlIT {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TokenProvider tokens;

    @Autowired
    private Clock clock;

    @Autowired
    private JsonMapper json;

    private final String prefixo = "PG-RBAC-" + UUID.randomUUID().toString().substring(0, 8);

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM ai_usage_logs WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM approved_ai_tool_departments WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM approved_ai_tools WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_models WHERE ai_tool_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_tools WHERE ai_tool_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM authentication_login_events WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM department_primary_managers WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM department_managers WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM auth_users WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM employees WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM job_roles WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM departments WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM companies WHERE company_id LIKE ?", prefixo + "%");
    }

    @Test
    void postgresAceitaManagerEImpedeDoisPrincipaisNoMesmoDepartamento() {
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 2)
                """, id("C"), "Empresa " + prefixo);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Engenharia', 'engenharia')
                """, id("D"), id("C"));
        for (var gerente : new String[]{"M1", "M2"}) {
            jdbc.update("""
                    INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                           hire_date, cost_center, active)
                    VALUES (?, ?, ?, ?, 'Sênior', DATE '2026-01-01', 'CC-1', TRUE)
                    """, id(gerente), id("C"), id("D"), paraEmpresa(jdbc, id("C")));
            jdbc.update("""
                    INSERT INTO auth_users (
                        user_id, company_id, email_normalized, password_hash, active, access_role
                    ) VALUES (?, ?, ?, 'hash-controlado', TRUE, 'MANAGER')
                    """, id(gerente), id("C"), (prefixo + gerente + "@example.com").toLowerCase());
            jdbc.update("""
                    INSERT INTO department_managers (manager_id, company_id, department_id)
                    VALUES (?, ?, ?)
                    """, id(gerente), id("C"), id("D"));
        }
        jdbc.update("""
                INSERT INTO department_primary_managers (company_id, department_id, manager_id)
                VALUES (?, ?, ?)
                """, id("C"), id("D"), id("M1"));

        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO department_primary_managers (company_id, department_id, manager_id)
                VALUES (?, ?, ?)
                """, id("C"), id("D"), id("M2")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("""
                SELECT manager_id FROM department_primary_managers
                WHERE company_id = ? AND department_id = ?
                """, String.class, id("C"), id("D"))).isEqualTo(id("M1"));
    }

    @Test
    void fluxoHttpNoPostgresAplicaEscopoDaEmpresaEDepartamento() throws Exception {
        inserirEmpresaComGerente("A");
        inserirEmpresaComGerente("B");
        var token = tokens.emitirAccessToken(
                id("A-M"), id("A-C"), PapelAcesso.MANAGER, clock.instant()
        ).valor();

        var proprioDepartamento = get(
                "/api/v1/empresas/" + id("A-C") + "/departamentos/" + id("A-D") + "/funcionarios",
                token
        );
        var outraEmpresa = get(
                "/api/v1/empresas/" + id("B-C") + "/departamentos/" + id("B-D") + "/funcionarios",
                token
        );

        assertThat(proprioDepartamento.statusCode()).isEqualTo(200);
        assertThat(outraEmpresa.statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = ? AND event_type = 'AUTHORIZATION' AND result = 'DENIED'
                """, Integer.class, id("A-M"))).isOne();
    }

    @Test
    void detalhesGerenciaisMantemEscopoAgrupamentosEZeroNoPostgres() throws Exception {
        inserirEmpresaComGerente("A");
        inserirEmpresaComGerente("B");
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Outro departamento', 'outro departamento')
                """, id("A-D2"), id("A-C"));
        inserirModelo("T1", "M1", "Ferramenta aprovada", "Modelo A");
        inserirModelo("T2", "M2", "Ferramenta sem aprovação", "Modelo B");
        var aprovacao = jdbc.queryForObject("""
                INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                VALUES (?, ?, 'Aprovado', DATE '2026-07-01')
                RETURNING approved_ai_tool_id
                """, Long.class, id("A-C"), id("T1"));
        jdbc.update("""
                INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id)
                VALUES (?, ?, ?)
                """, aprovacao, id("A-C"), id("A-D"));

        inserirUso("U0", "A", "A-D", "T1", "M1", "2026-07-01T00:00", 1, 0, 0);
        inserirUso("U1", "A", "A-D", "T1", "M1", "2026-07-05T10:15", 2, 8, 12);
        inserirUso("U2", "A", "A-D", "T2", "M2", "2026-07-05T10:55", 4, 10, 20);
        inserirUso("U3", "A", "A-D2", "T1", "M1", "2026-07-05T10:15", 90, 50, 50);
        inserirUso("U4", "B", "B-D", "T1", "M1", "2026-07-05T10:15", 99, 50, 50);
        inserirUso("U5", "A", "A-D", "T1", "M1", "2026-09-01T00:00", 99, 50, 50);

        var resposta = get(detalhes("A") + "?inicio=2026-07&fim=2026-08&departamentoId=" + id("A-D2"),
                tokenGerente());
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(json.readTree(resposta.body())).isEqualTo(json.readTree("""
                {
                  "departamentoId": "%s",
                  "porHora": [
                    {"dia":"2026-07-01","hora":0,"tokens":0,"registrosSemTokens":0},
                    {"dia":"2026-07-05","hora":10,"tokens":50,"registrosSemTokens":0}
                  ],
                  "modelos": [
                    {"ferramentaId":"%s","ferramentaNome":"Ferramenta sem aprovação",
                     "modeloId":"%s","modeloNome":"Modelo B","chamadas":4},
                    {"ferramentaId":"%s","ferramentaNome":"Ferramenta aprovada",
                     "modeloId":"%s","modeloNome":"Modelo A","chamadas":3}
                  ],
                  "chamadasMensais": [{"mes":"2026-07","chamadas":7}],
                  "foraPolitica": [
                    {"mes":"2026-07","tokensForaPolitica":30,"chamadas":7,
                     "chamadasForaPolitica":4,"classificacaoCompleta":false},
                    {"mes":"2026-08","tokensForaPolitica":0,"chamadas":0,
                     "chamadasForaPolitica":0,"classificacaoCompleta":true}
                  ]
                }
                """.formatted(id("A-D"), id("T2"), id("M2"), id("T1"), id("M1"))));
    }

    @Test
    void detalhesGerenciaisBloqueiamAcessoDiretoEValidamPeriodo() throws Exception {
        inserirEmpresaComGerente("A");
        inserirEmpresaComGerente("B");
        var caminho = detalhes("A");
        var periodo = "?inicio=2026-01&fim=2026-06";
        var token = tokenGerente();

        assertThat(get(caminho + periodo, null).statusCode()).isEqualTo(401);
        for (var papel : List.of(PapelAcesso.COLLABORATOR, PapelAcesso.TENANT_ADMIN, PapelAcesso.PLATFORM_ADMIN)) {
            var empresa = papel == PapelAcesso.PLATFORM_ADMIN ? null : id("A-C");
            var outroPapel = tokens.emitirAccessToken(id("A-M"), empresa, papel, clock.instant()).valor();
            assertThat(get(caminho + periodo, outroPapel).statusCode()).as("papel %s", papel).isEqualTo(403);
        }
        assertThat(get(caminho + periodo, token).statusCode()).isEqualTo(200);
        assertThat(get(caminho + "?inicio=2026-01", token).statusCode()).isEqualTo(400);
        assertThat(get(caminho + "?inicio=2026-13&fim=2026-06", token).statusCode()).isEqualTo(400);

        // O advice específico de métricas ainda não inclui esta rota.
        var negativasAnteriores = negativasDoGerente();
        var foraDaEmpresa = get(detalhes("B") + periodo, token);
        assertThat(foraDaEmpresa.statusCode()).isEqualTo(500);
        assertThat(json.readTree(foraDaEmpresa.body()).path("codigo").asText()).isEqualTo("ERRO_INTERNO");
        assertThat(json.readTree(foraDaEmpresa.body()).has("departamentoId")).isFalse();
        assertThat(negativasDoGerente()).isEqualTo(negativasAnteriores + 1);
        for (var intervalo : List.of("?inicio=2026-01&fim=2026-07", "?inicio=2026-02&fim=2026-01")) {
            var invalido = get(caminho + intervalo, token);
            assertThat(invalido.statusCode()).isEqualTo(500);
            assertThat(json.readTree(invalido.body()).path("codigo").asText()).isEqualTo("ERRO_INTERNO");
        }
    }

    private int negativasDoGerente() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = ? AND event_type = 'AUTHORIZATION' AND result = 'DENIED'
                """, Integer.class, id("A-M"));
    }

    private String detalhes(String grupo) {
        return "/api/v1/empresas/" + id(grupo + "-C") + "/gerencia/detalhes-uso";
    }

    private String tokenGerente() {
        return tokens.emitirAccessToken(id("A-M"), id("A-C"), PapelAcesso.MANAGER, clock.instant()).valor();
    }

    private void inserirModelo(String ferramenta, String modelo, String nomeFerramenta, String nomeModelo) {
        jdbc.update("INSERT INTO ai_tools VALUES (?, ?, ?, 'IA', 'Uso')",
                id(ferramenta), nomeFerramenta, prefixo);
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, ?, 'Família', 0, 0)",
                id(modelo), id(ferramenta), nomeModelo);
    }

    private void inserirUso(String uso, String grupo, String departamento, String ferramenta, String modelo,
                             String quando, int chamadas, long entrada, long saida) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                                           ai_tool_id, model_id, application, request_count,
                                           input_tokens, output_tokens, latency_ms, request_status, cost_center)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'Teste', ?, ?, ?, 100, 'success', 'CC-1')
                """, id(uso), LocalDateTime.parse(quando), id(grupo + "-M"), id(grupo + "-C"), id(departamento),
                id(ferramenta), id(modelo), chamadas, entrada, saida);
    }

    private void inserirEmpresaComGerente(String grupo) {
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                """, id(grupo + "-C"), "Empresa " + prefixo + grupo);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, ?, ?)
                """, id(grupo + "-D"), id(grupo + "-C"), "Departamento " + grupo,
                ("departamento " + grupo).toLowerCase());
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                       hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Sênior', DATE '2026-01-01', 'CC-1', TRUE)
                """, id(grupo + "-M"), id(grupo + "-C"), id(grupo + "-D"), paraEmpresa(jdbc, id(grupo + "-C")));
        jdbc.update("""
                INSERT INTO auth_users (
                    user_id, company_id, email_normalized, password_hash, active, access_role
                ) VALUES (?, ?, ?, 'hash-controlado', TRUE, 'MANAGER')
                """, id(grupo + "-M"), id(grupo + "-C"),
                (prefixo + grupo + "@example.com").toLowerCase());
        jdbc.update("""
                INSERT INTO department_managers (manager_id, company_id, department_id)
                VALUES (?, ?, ?)
                """, id(grupo + "-M"), id(grupo + "-C"), id(grupo + "-D"));
    }

    private HttpResponse<String> get(String caminho, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private String id(String sufixo) {
        return prefixo + "-" + sufixo;
    }
}
