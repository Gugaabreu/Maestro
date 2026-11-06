package espm.qsoftaigovernance.identidade;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_auth_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.plataforma@example.com",
        "auth.bootstrap-admin.password=senha-global-segura",
        "auth.login-protection.max-failed-attempts=5",
        "auth.login-protection.failure-window=PT15M",
        "auth.login-protection.lock-duration=PT15M"
})
@ActiveProfiles("test")
class AutenticacaoEndpointTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SENHA = "senha-valida";
    private static final String EMAIL_ADMIN_GLOBAL = "admin.plataforma@example.com";
    private static final String SENHA_ADMIN_GLOBAL = "senha-global-segura";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper json;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    private String prefixo;

    @BeforeEach
    void prepararUsuario() {
        prefixo = "AUTH-" + UUID.randomUUID().toString().substring(0, 12);
        jdbcTemplate.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, 'Empresa Auth', 'Tecnologia', 'Pequena', 1)
                """, empresaId());
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES (?, ?, 'Engenharia', 'engenharia')
                """, departamentoId(), empresaId());
        jdbcTemplate.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                       hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', NULL, TRUE)
                """, usuarioId(), empresaId(), departamentoId(), paraEmpresa(jdbcTemplate, empresaId()));
        jdbcTemplate.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active)
                VALUES (?, ?, ?, ?, TRUE)
                """, usuarioId(), empresaId(), email(), passwordEncoder.encode(SENHA));
    }

    @AfterEach
    void removerUsuario() {
        jdbcTemplate.update("""
                DELETE FROM authentication_login_events
                WHERE company_id = ? OR target_company_id = ? OR email_normalized IN (?, ?, ?)
                """, empresaId(), empresaId(), email(), "inexistente@example.com", EMAIL_ADMIN_GLOBAL);
        jdbcTemplate.update("DELETE FROM refresh_tokens WHERE user_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM ranking_metric_weights WHERE company_id = ?", empresaId());
        jdbcTemplate.update("DELETE FROM department_primary_managers WHERE manager_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM department_managers WHERE manager_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM auth_users WHERE user_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM employees WHERE employee_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM job_roles WHERE company_id = ?", empresaId());
        jdbcTemplate.update("DELETE FROM departments WHERE department_id = ?", outroDepartamentoId());
        jdbcTemplate.update("DELETE FROM departments WHERE department_id = ?", departamentoId());
        jdbcTemplate.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    void loginValidoEmiteTokensComExpiracaoEJwtUtilizavel() throws Exception {
        var resposta = login(email().toUpperCase(Locale.ROOT), SENHA);

        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        var corpo = json.readTree(resposta.body());
        var accessToken = corpo.get("accessToken").asString();
        var refreshToken = corpo.get("refreshToken").asString();
        assertThat(accessToken).isNotBlank();
        assertThat(refreshToken).isNotBlank().isNotEqualTo(accessToken);
        assertThat(corpo.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(Instant.parse(corpo.get("accessTokenExpiresAt").asString())).isAfter(Instant.now());
        assertThat(Instant.parse(corpo.get("refreshTokenExpiresAt").asString()))
                .isAfter(Instant.parse(corpo.get("accessTokenExpiresAt").asString()));

        var jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(usuarioId());
        assertThat(jwt.getIssuer().toString()).isEqualTo("https://qsoft.local");
        assertThat(jwt.getClaimAsString("company_id")).isEqualTo(empresaId());
        assertThat(jwt.getClaimAsString("token_use")).isEqualTo("access");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("COLLABORATOR");

        var hashPersistido = jdbcTemplate.queryForObject(
                "SELECT token_hash FROM refresh_tokens WHERE user_id = ?", String.class, usuarioId());
        assertThat(hashPersistido).hasSize(64).doesNotContain(refreshToken);
        assertThat(acessarEndpointProtegido(accessToken).statusCode()).isEqualTo(200);
        assertThat(acessarEndpointProtegido(null).statusCode()).isEqualTo(401);
    }

    @Test
    void requisicaoNaoAutenticadaPreservaTraceIdSemExporDetalhesInternos() throws Exception {
        var traceId = "trace-401-001";
        var uri = URI.create("http://127.0.0.1:" + porta + "/api/v1/consumos-ia"
                + "?empresaId=" + empresaId()
                + "&inicio=2026-01-01T00:00:00&fim=2026-01-02T00:00:00");
        var request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("X-Trace-Id", traceId)
                .GET()
                .build();

        var resposta = HTTP.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(resposta.statusCode()).isEqualTo(401);
        assertThat(resposta.headers().firstValue("X-Trace-Id")).contains(traceId);
        assertThat(resposta.body()).doesNotContain("stackTrace", "Exception", "Bearer");
    }

    @Test
    void metricasAplicamEscopoDoColaboradorEAuditamAdministradorDaPlataforma() throws Exception {
        var caminho = "/api/v1/empresas/" + empresaId() + "/metricas"
                + "?inicio=2026-07-01T00:00:00&fim=2026-08-01T00:00:00";
        var tokenColaborador = corpo(login(email(), SENHA)).get("accessToken").asString();
        var tokenPlataforma = corpo(login(EMAIL_ADMIN_GLOBAL, SENHA_ADMIN_GLOBAL))
                .get("accessToken").asString();

        assertThat(get(caminho, null).statusCode()).isEqualTo(401);
        assertThat(get(caminho, tokenColaborador).statusCode()).isEqualTo(200);
        assertThat(get(caminho + "&departamentoId=OUTRO", tokenColaborador).statusCode()).isEqualTo(403);
        assertThat(get(caminho.replace(empresaId(), "OUTRA-EMPRESA"), tokenColaborador).statusCode()).isEqualTo(403);

        var resposta = get(caminho, tokenPlataforma);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        assertThat(resposta.body()).contains("MET-01", "MET-10", "MET-11", "1.0-rc7")
                .doesNotContain("prompt", "resposta", "api_key", "regra");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = (SELECT user_id FROM auth_users WHERE email_normalized = ?)
                  AND company_id IS NULL AND target_company_id = ?
                  AND event_type = 'AUTHORIZATION' AND result = 'SUCCESS'
                  AND origin = 'metrics-platform-admin-scope'
                """, Integer.class, EMAIL_ADMIN_GLOBAL, empresaId())).isOne();
        var auditoriaPrivilegiada = consultarAuditoria(
                tokenPlataforma,
                "?tenantId=" + empresaId() + "&tipo=AUTHORIZATION&resultado=SUCCESS"
        );
        assertThat(auditoriaPrivilegiada.statusCode()).isEqualTo(200);
        var eventoPrivilegiado = json.readTree(auditoriaPrivilegiada.body()).get("itens").get(0);
        assertThat(eventoPrivilegiado.get("tenantId").isNull()).isTrue();
        assertThat(eventoPrivilegiado.get("empresaAlvoId").asString()).isEqualTo(empresaId());

        var empresaInexistente = prefixo + "-INEXISTENTE";
        assertThat(get(caminho.replace(empresaId(), empresaInexistente), tokenPlataforma).statusCode())
                .isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = (SELECT user_id FROM auth_users WHERE email_normalized = ?)
                  AND company_id IS NULL AND target_company_id = ?
                  AND event_type = 'AUTHORIZATION' AND result = 'DENIED'
                  AND origin = 'metrics-platform-company-scope'
                """, Integer.class, EMAIL_ADMIN_GLOBAL, empresaInexistente)).isOne();
    }

    @Test
    void metricasAplicamEscopoRealDoGestorEDoAdministradorDaEmpresa() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES (?, ?, 'Financeiro', 'financeiro')
                """, outroDepartamentoId(), empresaId());
        jdbcTemplate.update("UPDATE auth_users SET access_role = 'MANAGER' WHERE user_id = ?", usuarioId());
        jdbcTemplate.update("""
                INSERT INTO department_managers (manager_id, company_id, department_id)
                VALUES (?, ?, ?)
                """, usuarioId(), empresaId(), departamentoId());

        var caminho = "/api/v1/empresas/" + empresaId() + "/metricas"
                + "?inicio=2026-07-01T00:00:00&fim=2026-08-01T00:00:00";
        var tokenGestor = corpo(login(email(), SENHA)).get("accessToken").asString();
        assertThat(get(caminho, tokenGestor).statusCode()).isEqualTo(200);
        assertThat(get(caminho + "&departamentoId=" + departamentoId(), tokenGestor).statusCode()).isEqualTo(200);
        assertThat(get(caminho + "&departamentoId=" + outroDepartamentoId(), tokenGestor).statusCode()).isEqualTo(403);

        jdbcTemplate.update("DELETE FROM department_managers WHERE manager_id = ?", usuarioId());
        jdbcTemplate.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ?", usuarioId());
        var tokenAdministrador = corpo(login(email(), SENHA)).get("accessToken").asString();
        assertThat(get(caminho + "&departamentoId=" + outroDepartamentoId(), tokenAdministrador).statusCode())
                .isEqualTo(200);
        assertThat(get(caminho.replace(empresaId(), prefixo + "-OUTRA"), tokenAdministrador).statusCode())
                .isEqualTo(403);
    }

    @Test
    void rankingImpedeColaboradorEIsolaGestorEAdministradorDaEmpresa() throws Exception {
        var caminho = "/api/v1/empresas/" + empresaId() + "/ranking"
                + "?inicio=2026-07-01T00:00:00&fim=2026-08-01T00:00:00";
        var tokenColaborador = corpo(login(email(), SENHA)).get("accessToken").asString();
        assertThat(get(caminho, tokenColaborador).statusCode()).isEqualTo(403);

        jdbcTemplate.update("UPDATE auth_users SET access_role = 'MANAGER' WHERE user_id = ?", usuarioId());
        jdbcTemplate.update("INSERT INTO department_managers (manager_id, company_id, department_id) VALUES (?, ?, ?)",
                usuarioId(), empresaId(), departamentoId());
        var tokenGestor = corpo(login(email(), SENHA)).get("accessToken").asString();
        assertThat(get(caminho, tokenGestor).statusCode()).isEqualTo(200);
        assertThat(get(caminho + "&departamentoId=DEP-FORJADO", tokenGestor).statusCode()).isEqualTo(403);

        jdbcTemplate.update("DELETE FROM department_managers WHERE manager_id = ?", usuarioId());
        jdbcTemplate.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ?", usuarioId());
        var tokenAdministrador = corpo(login(email(), SENHA)).get("accessToken").asString();
        assertThat(get(caminho, tokenAdministrador).statusCode()).isEqualTo(400);
        assertThat(get(caminho + "&departamentoId=" + departamentoId(), tokenAdministrador).statusCode())
                .isEqualTo(200);
        var pesosInvalidos = json.createObjectNode().put("met03", 0).put("met04", 4).put("met09", 1);
        assertThat(put("/api/v1/empresas/" + empresaId() + "/ranking/pesos", tokenAdministrador, pesosInvalidos).statusCode())
                .isEqualTo(400);
        var pesos = json.createObjectNode().put("met03", 5).put("met04", 4).put("met09", 1);
        var respostaPesos = put("/api/v1/empresas/" + empresaId() + "/ranking/pesos", tokenAdministrador, pesos);
        assertThat(respostaPesos.statusCode()).isEqualTo(200);
        assertThat(respostaPesos.body()).contains("\"met03\":5", "\"configurado\":true");
        assertThat(get(caminho.replace(empresaId(), prefixo + "-OUTRA"), tokenAdministrador).statusCode()).isEqualTo(403);

        var tokenPlataforma = corpo(login(EMAIL_ADMIN_GLOBAL, SENHA_ADMIN_GLOBAL))
                .get("accessToken").asString();
        assertThat(get(caminho + "&departamentoId=" + departamentoId(), tokenPlataforma).statusCode())
                .isEqualTo(403);
        assertThat(get("/api/v1/empresas/" + empresaId() + "/ranking/pesos", tokenPlataforma).statusCode())
                .isEqualTo(403);
        assertThat(put("/api/v1/empresas/" + empresaId() + "/ranking/pesos", tokenPlataforma, pesos).statusCode())
                .isEqualTo(403);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = (SELECT user_id FROM auth_users WHERE email_normalized = ?)
                  AND target_company_id = ? AND event_type = 'AUTHORIZATION' AND result = 'SUCCESS'
                  AND origin LIKE 'ranking%'
                """, Integer.class, EMAIL_ADMIN_GLOBAL, empresaId())).isZero();
    }

    @Test
    void administradorDaEmpresaGerenciaSomentePessoasEDepartamentosDoProprioTenant() throws Exception {
        jdbcTemplate.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ?", usuarioId());
        var tokenAdministrador = corpo(login(email(), SENHA)).get("accessToken").asString();

        var departamentos = get("/api/v1/admin/departamentos?empresa=EMP-FORJADA", tokenAdministrador);
        assertThat(departamentos.statusCode()).isEqualTo(200);
        assertThat(departamentos.body()).contains(departamentoId(), empresaId()).doesNotContain("EMP-FORJADA");

        var pessoas = get("/api/v1/admin/pessoas", tokenAdministrador);
        assertThat(pessoas.statusCode()).isEqualTo(200);
        assertThat(pessoas.body()).contains(usuarioId(), empresaId());

        assertThat(get("/api/v1/admin/departamentos/EMP-FORJADA/DEP-FORJADO", tokenAdministrador).statusCode())
                .isEqualTo(403);
        assertThat(get("/api/v1/admin/pessoas/catalogos", tokenAdministrador).body())
                .contains(empresaId()).doesNotContain("EMP-FORJADA");
    }

    @Test
    void administradorGlobalFiltraPessoasEDepartamentosPelaEmpresaEmContexto() throws Exception {
        var tokenAdministradorGlobal = corpo(login(EMAIL_ADMIN_GLOBAL, SENHA_ADMIN_GLOBAL))
                .get("accessToken").asString();

        var pessoasDaEmpresa = get("/api/v1/admin/pessoas?empresa=" + empresaId(), tokenAdministradorGlobal);
        assertThat(pessoasDaEmpresa.statusCode()).isEqualTo(200);
        assertThat(pessoasDaEmpresa.body()).contains(usuarioId(), empresaId());

        var pessoasForaDoContexto = get("/api/v1/admin/pessoas?empresa=EMP-FORJADA", tokenAdministradorGlobal);
        assertThat(pessoasForaDoContexto.statusCode()).isEqualTo(200);
        assertThat(pessoasForaDoContexto.body()).doesNotContain(usuarioId(), empresaId());

        var departamentosDaEmpresa = get("/api/v1/admin/departamentos?empresa=" + empresaId(), tokenAdministradorGlobal);
        assertThat(departamentosDaEmpresa.statusCode()).isEqualTo(200);
        assertThat(departamentosDaEmpresa.body()).contains(departamentoId(), empresaId());

        assertThat(get("/api/v1/admin/pessoas/catalogos?empresa=" + empresaId(), tokenAdministradorGlobal).body())
                .contains(empresaId());
        assertThat(get("/api/v1/admin/departamentos/catalogos?empresa=EMP-FORJADA", tokenAdministradorGlobal).body())
                .doesNotContain(empresaId());
    }

    @Test
    void credenciaisInvalidasRetornam401SemEmitirToken() throws Exception {
        for (var resposta : List.of(
                login(email(), "senha-incorreta"),
                login("inexistente@example.com", SENHA)
        )) {
            assertThat(resposta.statusCode()).isEqualTo(401);
            assertThat(resposta.body()).doesNotContain("accessToken", "refreshToken", SENHA);
        }
        assertThat(quantidadeRefreshTokens()).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM authentication_login_events WHERE result = 'FAILURE' "
                        + "AND email_normalized IN (?, ?)",
                Integer.class, email(), "inexistente@example.com"
        )).isEqualTo(2);
    }

    @Test
    void loginValidoAntesDoLimiarLimpaFalhasSemBloqueioIndevido() throws Exception {
        for (var tentativa = 0; tentativa < 4; tentativa++) {
            assertThat(login(email(), "senha-incorreta").statusCode()).isEqualTo(401);
        }

        assertThat(login(email(), SENHA).statusCode()).isEqualTo(200);
        var protecao = jdbcTemplate.queryForMap("""
                SELECT failed_login_attempts, failure_window_started_at, locked_until
                FROM auth_users
                WHERE user_id = ?
                """, usuarioId());
        assertThat(protecao.get("failed_login_attempts")).isEqualTo(0);
        assertThat(protecao.get("failure_window_started_at")).isNull();
        assertThat(protecao.get("locked_until")).isNull();
    }

    @Test
    void cincoFalhasBloqueiamContaPorQuinzeMinutosEAuditamTentativas() throws Exception {
        for (var tentativa = 0; tentativa < 5; tentativa++) {
            assertThat(login(email(), "senha-incorreta").statusCode()).isEqualTo(401);
        }

        assertThat(jdbcTemplate.queryForObject(
                "SELECT failed_login_attempts FROM auth_users WHERE user_id = ?",
                Integer.class, usuarioId()
        )).isEqualTo(5);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT locked_until FROM auth_users WHERE user_id = ?",
                OffsetDateTime.class, usuarioId()
        )).isAfter(OffsetDateTime.now(ZoneOffset.UTC));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM authentication_login_events WHERE user_id = ? AND result = 'BLOCKED'",
                Integer.class, usuarioId()
        )).isOne();

        assertThat(login(email(), SENHA).statusCode()).isEqualTo(401);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM authentication_login_events WHERE user_id = ? AND result = 'BLOCKED'",
                Integer.class, usuarioId()
        )).isEqualTo(2);

        jdbcTemplate.update("UPDATE auth_users SET locked_until = ? WHERE user_id = ?",
                OffsetDateTime.now(ZoneOffset.UTC).minusSeconds(1), usuarioId());
        assertThat(login(email(), "senha-incorreta").statusCode()).isEqualTo(401);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT failed_login_attempts FROM auth_users WHERE user_id = ?",
                Integer.class, usuarioId()
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT locked_until FROM auth_users WHERE user_id = ?",
                OffsetDateTime.class, usuarioId()
        )).isNull();
        assertThat(login(email(), SENHA).statusCode()).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT failed_login_attempts FROM auth_users WHERE user_id = ?",
                Integer.class, usuarioId()
        )).isZero();
    }

    @Test
    void colaboradorInativoNaoFazLoginNemRenovaSessaoExistente() throws Exception {
        var refreshToken = corpo(login(email(), SENHA)).get("refreshToken").asString();
        jdbcTemplate.update("UPDATE employees SET active = FALSE WHERE employee_id = ?", usuarioId());

        assertThat(login(email(), SENHA).statusCode()).isEqualTo(401);
        assertThat(refresh(refreshToken).statusCode()).isEqualTo(401);
    }

    @Test
    void administradorGlobalDoBootstrapAutenticaSemEmpresa() throws Exception {
        var resposta = login(EMAIL_ADMIN_GLOBAL, SENHA_ADMIN_GLOBAL);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var jwt = jwtDecoder.decode(corpo(resposta).get("accessToken").asString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("PLATFORM_ADMIN");
        assertThat(jwt.hasClaim("company_id")).isFalse();
        assertThat(acessarEndpointProtegido(jwt.getTokenValue()).statusCode()).isEqualTo(403);
        assertThat(get("/actuator/metrics", jwt.getTokenValue()).statusCode()).isEqualTo(200);
        var prometheus = get("/actuator/prometheus", jwt.getTokenValue(), "text/plain");
        assertThat(prometheus.statusCode()).isEqualTo(200);
        assertThat(prometheus.body()).contains("http_server_requests_seconds")
                .doesNotContain(SENHA_ADMIN_GLOBAL, jwt.getTokenValue(), "Bearer ", "prompt", "api_key");
    }

    @Test
    void healthEhPublicoEMetricasExigemAdministradorDaPlataforma() throws Exception {
        var tokenTenant = corpo(login(email(), SENHA)).get("accessToken").asString();

        assertThat(get("/actuator/health", null).statusCode()).isEqualTo(200);
        assertThat(get("/actuator/metrics", null).statusCode()).isEqualTo(401);
        assertThat(get("/actuator/prometheus", tokenTenant).statusCode()).isEqualTo(403);
    }

    @Test
    void refreshValidoRotacionaTokenEImpedeReuso() throws Exception {
        var primeiraSessao = corpo(login(email(), SENHA));
        var refreshAntigo = primeiraSessao.get("refreshToken").asString();

        var resposta = refresh(refreshAntigo);

        assertThat(resposta.statusCode()).isEqualTo(200);
        var novaSessao = corpo(resposta);
        assertThat(novaSessao.get("accessToken").asString())
                .isNotBlank().isNotEqualTo(primeiraSessao.get("accessToken").asString());
        assertThat(novaSessao.get("refreshToken").asString()).isNotEqualTo(refreshAntigo);
        assertThat(refresh(refreshAntigo).statusCode()).isEqualTo(401);
        assertThat(quantidadeRefreshTokens()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NOT NULL",
                Integer.class,
                usuarioId()
        )).isOne();
        assertThat(quantidadeEventos("REVOCATION", "REVOKED")).isOne();
        assertThat(quantidadeEventos("REFRESH", "SUCCESS")).isOne();
        assertThat(quantidadeEventos("REFRESH", "FAILURE")).isOne();
    }

    @Test
    void refreshExpiradoRetorna401() throws Exception {
        var refreshToken = corpo(login(email(), SENHA)).get("refreshToken").asString();
        var agora = OffsetDateTime.now(ZoneOffset.UTC);
        jdbcTemplate.update("""
                UPDATE refresh_tokens
                SET created_at = ?, expires_at = ?
                WHERE user_id = ?
                """, agora.minusHours(2), agora.minusHours(1), usuarioId());

        assertThat(refresh(refreshToken).statusCode()).isEqualTo(401);
        assertThat(quantidadeRefreshTokens()).isOne();
    }

    @Test
    void logoutRevogaRefreshTokenEImpedeNovaSessao() throws Exception {
        var refreshToken = corpo(login(email(), SENHA)).get("refreshToken").asString();
        var respostaLogout = post("/api/logout", json.createObjectNode().put("refreshToken", refreshToken));

        assertThat(respostaLogout.statusCode()).isEqualTo(204);
        assertThat(respostaLogout.body()).isEmpty();
        assertThat(refresh(refreshToken).statusCode()).isEqualTo(401);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT revoked_at FROM refresh_tokens WHERE user_id = ?",
                OffsetDateTime.class,
                usuarioId()
        )).isNotNull();
        assertThat(quantidadeEventos("REVOCATION", "REVOKED")).isOne();
        assertThat(quantidadeEventos("LOGOUT", "SUCCESS")).isOne();
    }

    @Test
    void eventosContemCamposDeAuditoriaSemCredenciaisOuTokens() throws Exception {
        var respostaLogin = login(email(), SENHA);
        var accessTokenUsuario = corpo(respostaLogin).get("accessToken").asString();
        var accessTokenAdmin = corpo(login(EMAIL_ADMIN_GLOBAL, SENHA_ADMIN_GLOBAL))
                .get("accessToken").asString();

        assertThat(consultarAuditoria(accessTokenUsuario, "?tenantId=" + empresaId()).statusCode())
                .isEqualTo(403);
        var respostaAuditoria = consultarAuditoria(
                accessTokenAdmin,
                "?tenantId=" + empresaId() + "&tipo=LOGIN&resultado=SUCCESS"
        );

        assertThat(respostaAuditoria.statusCode()).isEqualTo(200);
        assertThat(respostaAuditoria.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        var corpo = json.readTree(respostaAuditoria.body());
        assertThat(corpo.get("totalElementos").asLong()).isEqualTo(1);
        var evento = corpo.get("itens").get(0);
        assertThat(evento.get("tenantId").asString()).isEqualTo(empresaId());
        assertThat(evento.get("usuarioId").asString()).isEqualTo(usuarioId());
        assertThat(evento.get("email").asString()).isEqualTo(email());
        assertThat(evento.get("tipo").asString()).isEqualTo("LOGIN");
        assertThat(evento.get("resultado").asString()).isEqualTo("SUCCESS");
        assertThat(evento.get("origem").asString()).isNotBlank();
        assertThat(Instant.parse(evento.get("ocorridoEm").asString())).isBeforeOrEqualTo(Instant.now());
        assertThat(respostaAuditoria.body())
                .doesNotContain(SENHA, SENHA_ADMIN_GLOBAL, accessTokenUsuario, accessTokenAdmin,
                        "password", "refreshToken", "accessToken", "secret");
    }

    @Test
    void jwtExpiradoOuComAssinaturaAlteradaNaoAcessaEndpointProtegido() throws Exception {
        var agora = Instant.now();
        var claimsExpiradas = JwtClaimsSet.builder()
                .issuer("https://qsoft.local")
                .subject(usuarioId())
                .issuedAt(agora.minus(Duration.ofMinutes(3)))
                .expiresAt(agora.minus(Duration.ofMinutes(2)))
                .claim("company_id", empresaId())
                .claim("token_use", "access")
                .claim("roles", List.of("COLLABORATOR"))
                .build();
        var expirado = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                claimsExpiradas
        )).getTokenValue();

        var valido = corpo(login(email(), SENHA)).get("accessToken").asString();
        var posicao = valido.length() - 10;
        var adulterado = valido.substring(0, posicao)
                + (valido.charAt(posicao) == 'a' ? 'b' : 'a')
                + valido.substring(posicao + 1);

        assertThat(acessarEndpointProtegido(expirado).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(adulterado).statusCode()).isEqualTo(401);
    }

    @Test
    void jwtComTipoIncorretoOuSemEscopoObrigatorioNaoAcessaEndpointProtegido() throws Exception {
        var agora = Instant.now();
        var tipoIncorreto = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "refresh")
                        .claim("roles", List.of("COLLABORATOR"))
                        .build()
        )).getTokenValue();
        var semEmpresa = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("token_use", "access")
                        .claim("roles", List.of("COLLABORATOR"))
                        .build()
        )).getTokenValue();
        var empresaEmBranco = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", " ")
                        .claim("token_use", "access")
                        .claim("roles", List.of("COLLABORATOR"))
                        .build()
        )).getTokenValue();

        assertThat(acessarEndpointProtegido(tipoIncorreto).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(semEmpresa).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(empresaEmBranco).statusCode()).isEqualTo(401);
    }

    @Test
    void jwtSemPapelOuComMaisDeUmPapelNaoAcessaEndpointProtegido() throws Exception {
        var agora = Instant.now();
        var semPapel = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .build()
        )).getTokenValue();
        var papeisMultiplos = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .claim("roles", List.of("COLLABORATOR", "MANAGER"))
                        .build()
        )).getTokenValue();

        assertThat(acessarEndpointProtegido(semPapel).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(papeisMultiplos).statusCode()).isEqualTo(401);
    }

    @Test
    void jwtComIdentidadeOuPapelInvalidosNaoAcessaEndpointProtegido() throws Exception {
        var agora = Instant.now();
        var semSubject = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local")
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .claim("roles", List.of("COLLABORATOR"))
                        .build()
        )).getTokenValue();
        var subjectEmBranco = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(" ")
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .claim("roles", List.of("COLLABORATOR"))
                        .build()
        )).getTokenValue();
        var papelDesconhecido = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .claim("roles", List.of("UNRECOGNIZED_ROLE"))
                        .build()
        )).getTokenValue();

        assertThat(acessarEndpointProtegido(semSubject).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(subjectEmBranco).statusCode()).isEqualTo(401);
        assertThat(acessarEndpointProtegido(papelDesconhecido).statusCode()).isEqualTo(401);
    }

    @Test
    void jwtDeAdministradorGlobalSemEmpresaEhAceitoMasComEmpresaEhRejeitado() {
        var agora = Instant.now();
        var administradorGlobal = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("token_use", "access")
                        .claim("roles", List.of("PLATFORM_ADMIN"))
                        .build()
        )).getTokenValue();
        var administradorComEmpresa = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer("https://qsoft.local").subject(usuarioId())
                        .issuedAt(agora).expiresAt(agora.plusSeconds(60))
                        .claim("company_id", empresaId())
                        .claim("token_use", "access")
                        .claim("roles", List.of("PLATFORM_ADMIN"))
                        .build()
        )).getTokenValue();

        assertThat(jwtDecoder.decode(administradorGlobal).getSubject()).isEqualTo(usuarioId());
        assertThatThrownBy(() -> jwtDecoder.decode(administradorComEmpresa))
                .isInstanceOf(JwtValidationException.class);
    }

    private HttpResponse<String> login(String email, String senha) throws Exception {
        return post("/api/login", json.createObjectNode().put("email", email).put("password", senha));
    }

    private HttpResponse<String> refresh(String refreshToken) throws Exception {
        return post("/api/refresh", json.createObjectNode().put("refreshToken", refreshToken));
    }

    private HttpResponse<String> post(String caminho, ObjectNode payload) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> put(String caminho, String accessToken, ObjectNode payload) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> acessarEndpointProtegido(String accessToken) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + porta + "/api/v1/consumos-ia"
                + "?empresaId=" + empresaId()
                + "&inicio=2026-01-01T00:00:00&fim=2026-01-02T00:00:00");
        var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json").GET();
        if (accessToken != null) {
            builder.header("Authorization", "Bearer " + accessToken);
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String caminho, String accessToken) throws Exception {
        return get(caminho, accessToken, "application/json");
    }

    private HttpResponse<String> get(String caminho, String accessToken, String accept) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10)).header("Accept", accept).GET();
        if (accessToken != null) builder.header("Authorization", "Bearer " + accessToken);
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> consultarAuditoria(String accessToken, String query) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + porta + "/api/admin/authentication-events" + query
                ))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode corpo(HttpResponse<String> resposta) {
        assertThat(resposta.statusCode()).withFailMessage("Resposta inesperada: %s", resposta.body()).isEqualTo(200);
        return json.readTree(resposta.body());
    }

    private int quantidadeRefreshTokens() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, usuarioId());
    }

    private int quantidadeEventos(String tipo, String resultado) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM authentication_login_events
                WHERE user_id = ? AND event_type = ? AND result = ?
                """, Integer.class, usuarioId(), tipo, resultado);
    }

    private String empresaId() {
        return prefixo + "-C";
    }

    private String departamentoId() {
        return prefixo + "-D";
    }

    private String outroDepartamentoId() {
        return prefixo + "-D2";
    }

    private String usuarioId() {
        return prefixo + "-U";
    }

    private String email() {
        return prefixo.toLowerCase(Locale.ROOT) + "@example.com";
    }
}
