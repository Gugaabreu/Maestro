package espm.qsoftaigovernance.governanca;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.governanca.application.AvaliarAlertasFinOpsUseCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.YearMonth;
import java.util.Locale;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:finops_alerts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1", "finops.alertas.agendamento-habilitado=false"
})
@ActiveProfiles("test")
@Import(AlertasFinOpsEndpointTests.ClockConfiguration.class)
class AlertasFinOpsEndpointTests {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Instant AGORA = Instant.parse("2026-09-25T12:00:00Z");
    private static final LocalDate HOJE = LocalDate.ofInstant(AGORA, ZoneOffset.UTC);
    private static final YearMonth PERIODO = YearMonth.from(HOJE);

    @Value("${local.server.port}") int porta;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired JsonMapper json;
    @Autowired AvaliarAlertasFinOpsUseCase avaliador;

    private String prefixo;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void preparar() throws Exception {
        prefixo = "FIN-" + UUID.randomUUID().toString().substring(0, 8);
        prepararEmpresa("A");
        prepararEmpresa("B");
        prepararDadosFinOps();
        tokenA = token("A");
        tokenB = token("B");
        avaliador.avaliarEmpresa(id("A-C"));
    }

    @AfterEach
    void limpar() {
        for (var grupo : new String[]{"A", "B"}) {
            var empresa = id(grupo + "-C");
            jdbc.update("DELETE FROM finops_alerts WHERE company_id = ?", empresa);
            jdbc.update("DELETE FROM ai_billing WHERE company_id = ?", empresa);
            jdbc.update("DELETE FROM ai_budgets WHERE company_id = ?", empresa);
            jdbc.update("DELETE FROM ai_licenses WHERE company_id = ?", empresa);
            jdbc.update("DELETE FROM authentication_login_events WHERE email_normalized = ?", email(grupo));
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", id(grupo + "-ADMIN"));
            jdbc.update("DELETE FROM auth_users WHERE user_id = ?", id(grupo + "-ADMIN"));
            jdbc.update("DELETE FROM employees WHERE employee_id = ?", id(grupo + "-ADMIN"));
            jdbc.update("DELETE FROM job_roles WHERE company_id = ?", empresa);
            jdbc.update("DELETE FROM departments WHERE department_id = ?", id(grupo + "-D"));
            jdbc.update("DELETE FROM companies WHERE company_id = ?", empresa);
        }
        jdbc.update("DELETE FROM ai_tools WHERE ai_tool_id IN (?, ?)", id("TOOL-BUDGET"), id("TOOL-LICENSE"));
    }

    @Test
    void listaAsTresCategoriasComRegrasEIsolamentoDoTenant() throws Exception {
        var resposta = enviar("GET", "/api/v1/finops/alertas?status=ATIVO", tokenA, null);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        var corpo = json.readTree(resposta.body());
        assertThat(corpo.get("totalElementos").longValue()).isEqualTo(3);
        assertThat(corpo.at("/totaisPorStatus/ativos").longValue()).isEqualTo(3);
        assertThat(corpo.get("itens").valueStream().map(item -> item.get("categoria").asString()).toList())
                .containsExactlyInAnyOrder("ORCAMENTO", "LICENCA", "FATURA_AUSENTE");
        var orcamento = corpo.get("itens").valueStream()
                .filter(item -> "ORCAMENTO".equals(item.get("categoria").asString())).findFirst().orElseThrow();
        assertThat(orcamento.get("severidade").asString()).isEqualTo("AVISO");
        assertThat(orcamento.get("causa").asString()).contains("70.00%");

        var alertaId = corpo.get("itens").get(0).get("id").asString();
        var foraDoTenant = enviar("GET", "/api/v1/finops/alertas/" + alertaId, tokenB, null);
        assertThat(foraDoTenant.statusCode()).isEqualTo(404);
        assertThat(json.readTree(foraDoTenant.body()).get("codigo").asString())
                .isEqualTo("ALERTA_NAO_ENCONTRADO");
    }

    @Test
    void escalaOrcamentoEmNoventaPorcentoSemDuplicarAlerta() throws Exception {
        jdbc.update("UPDATE ai_billing SET total_cost = 900.0000 WHERE billing_id = ?", id("BILL"));
        avaliador.avaliarEmpresa(id("A-C"));
        avaliador.avaliarEmpresa(id("A-C"));

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM finops_alerts WHERE company_id = ? AND category = 'ORCAMENTO'
                """, Long.class, id("A-C"))).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT severity FROM finops_alerts WHERE company_id = ? AND category = 'ORCAMENTO'
                """, String.class, id("A-C"))).isEqualTo("CRITICO");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM finops_alert_history h JOIN finops_alerts a ON a.alert_id = h.alert_id
                WHERE a.company_id = ? AND a.category = 'ORCAMENTO' AND h.event_type = 'SEVERIDADE_ALTERADA'
                """, Long.class, id("A-C"))).isEqualTo(1);
    }

    @Test
    void resolveDeFormaIdempotenteEPreservaHistorico() throws Exception {
        var idAlerta = jdbc.queryForObject("""
                SELECT alert_id FROM finops_alerts WHERE company_id = ? AND category = 'LICENCA'
                """, String.class, id("A-C"));
        var primeira = enviar("PATCH", "/api/v1/finops/alertas/" + idAlerta + "/resolucao", tokenA, null);
        var segunda = enviar("PATCH", "/api/v1/finops/alertas/" + idAlerta + "/resolucao", tokenA, null);
        assertThat(primeira.statusCode()).isEqualTo(200);
        assertThat(segunda.statusCode()).isEqualTo(200);
        var resolvidoEm = json.readTree(primeira.body()).get("resolvidoEm").asString();
        assertThat(json.readTree(segunda.body()).get("resolvidoEm").asString()).isEqualTo(resolvidoEm);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM finops_alert_history WHERE alert_id = ? AND event_type = 'RESOLVIDO'
                """, Long.class, idAlerta)).isEqualTo(1);
    }

    @Test
    void rejeitaFiltrosIdECorpoInvalidos() throws Exception {
        var filtro = enviar("GET", "/api/v1/finops/alertas?periodoInicio=2026-01", tokenA, null);
        assertThat(filtro.statusCode()).isEqualTo(400);
        assertThat(json.readTree(filtro.body()).get("codigo").asString()).isEqualTo("CONSULTA_ALERTAS_INVALIDA");

        var id = enviar("GET", "/api/v1/finops/alertas/nao-e-uuid", tokenA, null);
        assertThat(id.statusCode()).isEqualTo(400);
        assertThat(json.readTree(id.body()).get("codigo").asString()).isEqualTo("ALERTA_ID_INVALIDO");

        var alertaId = jdbc.queryForObject("SELECT alert_id FROM finops_alerts WHERE company_id = ? LIMIT 1",
                String.class, id("A-C"));
        var corpo = enviar("PATCH", "/api/v1/finops/alertas/" + alertaId + "/resolucao", tokenA, "{}");
        assertThat(corpo.statusCode()).isEqualTo(415);
    }

    @Test
    void revogaAcessoQuandoAdministradorDoTenantPerdeOPerfil() throws Exception {
        jdbc.update("UPDATE auth_users SET access_role = 'COLLABORATOR' WHERE user_id = ?", id("A-ADMIN"));

        var resposta = enviar("GET", "/api/v1/finops/alertas", tokenA, null);

        assertThat(resposta.statusCode()).isEqualTo(403);
    }

    private void prepararEmpresa(String grupo) {
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                """, id(grupo + "-C"), "Empresa " + grupo);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Financeiro', 'financeiro')
                """, id(grupo + "-D"), id(grupo + "-C"));
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                       hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Senior', DATE '2025-01-01', 'CC-FIN', TRUE)
                """, id(grupo + "-ADMIN"), id(grupo + "-C"), id(grupo + "-D"), paraEmpresa(jdbc, id(grupo + "-C")));
        jdbc.update("""
                INSERT INTO auth_users
                    (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
                VALUES (?, ?, ?, ?, TRUE, 'TENANT_ADMIN', 'Administrador do tenant')
                """, id(grupo + "-ADMIN"), id(grupo + "-C"), email(grupo), "hash-controlado");
    }

    private void prepararDadosFinOps() {
        jdbc.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES (?, 'Ferramenta por consumo', 'Provider Current', 'Assistente', 'usage'),
                       (?, 'Ferramenta licenciada', 'Provider Missing', 'Assistente', 'subscription')
                """, id("TOOL-BUDGET"), id("TOOL-LICENSE"));
        jdbc.update("""
                INSERT INTO ai_budgets (company_id, cost_center, budget_year, budget_month, budget_amount)
                VALUES (?, 'CC-FIN', ?, ?, 1000.0000)
                """, id("A-C"), PERIODO.getYear(), PERIODO.getMonthValue());
        jdbc.update("""
                INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id,
                                        usage_quantity, total_cost, currency, cost_center)
                VALUES (?, ?, ?, 'Provider Current', ?, 1.0000, 700.0000, 'BRL', 'CC-FIN')
                """, id("BILL"), id("A-C"), PERIODO.atDay(1), id("TOOL-BUDGET"));
        jdbc.update("""
                INSERT INTO ai_licenses (company_id, employee_id, ai_tool_id, license_type,
                                         assigned_date, expiration_date, license_status)
                VALUES (?, ?, ?, 'mensal', ?, ?, 'active')
                """, id("A-C"), id("A-ADMIN"), id("TOOL-LICENSE"), HOJE.minusMonths(1), HOJE.plusDays(3));
    }

    private String token(String grupo) {
        var agoraReal = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("https://qsoft.local")
                .subject(id(grupo + "-ADMIN")).issuedAt(agoraReal).expiresAt(agoraReal.plusSeconds(300))
                .claim("company_id", id(grupo + "-C")).claim("token_use", "access")
                .claim("roles", List.of("TENANT_ADMIN")).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
    }

    private HttpResponse<String> enviar(String metodo, String caminho, String token, String corpo) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (corpo != null) builder.header("Content-Type", "application/json")
                .method(metodo, HttpRequest.BodyPublishers.ofString(corpo));
        else builder.method(metodo, HttpRequest.BodyPublishers.noBody());
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String id(String sufixo) { return prefixo + "-" + sufixo; }
    private String email(String grupo) { return (prefixo + "-" + grupo + "@example.com").toLowerCase(Locale.ROOT); }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {
        @Bean @Primary Clock fixedClock() { return Clock.fixed(AGORA, ZoneOffset.UTC); }
    }
}
