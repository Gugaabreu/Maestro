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

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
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

    private final String prefixo = "PG-RBAC-" + UUID.randomUUID().toString().substring(0, 8);

    @AfterEach
    void limpar() {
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
        var requisicao = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .header("Accept", "application/json")
                .GET()
                .build();
        return HTTP.send(requisicao, HttpResponse.BodyHandlers.ofString());
    }

    private String id(String sufixo) {
        return prefixo + "-" + sufixo;
    }
}
