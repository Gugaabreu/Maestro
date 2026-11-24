package espm.qsoftaigovernance.dashboards;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties =
        "OPORTUNIDADES_RECORRENCIA_HMAC_KEY=000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")
@ActiveProfiles("test")
class OportunidadesRecorrenciaEndpointTests {

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final String PERIODO = "?period=2025-06-01";
    private static final String APLICACAO = "Aplicação interna restrita";

    @Value("${local.server.port}")
    private int porta;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TokenProvider tokens;
    @Autowired private Clock clock;
    @Autowired private JsonMapper json;

    private final String prefixo = "REC-" + UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void preparar() {
        inserirFerramenta("T");
        inserirFerramenta("SEM-APROVACAO");
        inserirEmpresa("A");
        inserirEmpresa("B");
    }

    @AfterEach
    void limpar() {
        var filtro = prefixo + "%";
        jdbc.update("DELETE FROM ai_usage_logs WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM approved_ai_tool_departments WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM approved_ai_tools WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM ai_models WHERE ai_tool_id LIKE ?", filtro);
        jdbc.update("DELETE FROM ai_tools WHERE ai_tool_id LIKE ?", filtro);
        jdbc.update("DELETE FROM authentication_login_events WHERE company_id LIKE ? OR user_id LIKE ?", filtro, filtro);
        jdbc.update("DELETE FROM auth_users WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM employees WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM job_roles WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM demo_tenants WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM projects WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM departments WHERE company_id LIKE ?", filtro);
        jdbc.update("DELETE FROM companies WHERE company_id LIKE ?", filtro);
    }

    @Test
    void soAtivaComDezChamadasPermitidasDoMesmoContextoEPublicaDetalheAgregado() throws Exception {
        uso("A", "A-P", "T", APLICACAO, 4, "SUCCESS", "2025-06-01T00:00:00");
        uso("A", "A-P", "T", "\tAPLICAÇÃO INTERNA RESTRITA ", 5, "success", "2025-06-30T23:59:59");
        uso("B", "B-P", "T", APLICACAO, 15, "success", "2025-06-16T10:00:00");
        uso("A", "A-P", "SEM-APROVACAO", APLICACAO, 20, "success", "2025-06-16T10:00:00");
        uso("A", "A-P", "T", APLICACAO, 18, "error", "2025-06-16T10:00:00");
        uso("A", "A-P", "T", APLICACAO, 40, "success", "2025-07-01T00:00:00");
        uso("A", null, "T", APLICACAO, 12, "success", "2025-06-16T10:00:00");
        uso("A", "A-P", "T", "\t \t", 20, "success", "2025-06-16T10:00:00");

        var admin = token("A", PapelAcesso.TENANT_ADMIN);
        var caminho = caminho("A");
        var nove = get(caminho + PERIODO, admin);
        assertThat(nove.statusCode()).isEqualTo(200);
        var antes = json.readTree(nove.body());
        assertThat(antes.path("estado").asString()).isEqualTo("DADOS_INSUFICIENTES");
        assertThat(antes.at("/cobertura/chamadasElegiveis").asLong()).isEqualTo(41);
        assertThat(antes.at("/cobertura/chamadasContextualizadas").asLong()).isEqualTo(9);
        assertThat(antes.path("oportunidades").size()).isZero();

        uso("A", "A-P", "T", APLICACAO, 1, "success", "2025-06-16T10:00:00");
        var dez = get(caminho + PERIODO, admin);
        assertThat(dez.statusCode()).isEqualTo(200);
        assertThat(dez.headers().firstValue("Cache-Control")).contains("no-store");
        var lista = json.readTree(dez.body());
        var contexto = lista.at("/oportunidades/0/contextoId").asString();
        assertThat(contexto).matches("[a-f0-9]{64}");
        assertThat(lista).isEqualTo(json.readTree("""
                {
                  "empresaId":"%s", "periodo":{"inicioInclusivo":"2025-06-01T00:00:00Z","fimExclusivo":"2025-07-01T00:00:00Z"},
                  "fonte":"AI_USAGE_LOGS", "versaoRegra":"recorrencia-contexto-v2", "minimoChamadas":10, "origemLimiar":"PADRAO",
                  "estado":"OPORTUNIDADE_DISPONIVEL", "cobertura":{"chamadasElegiveis":42,"chamadasContextualizadas":10},
                  "oportunidades":[{"contextoId":"%s","titulo":"Uso frequente de IA","chamadas":10,
                    "evidencias":{"registrosConsolidados":3,"ferramentaPredominante":"%s","modeloPredominante":"Modelo",
                    "departamentos":"Operações","pessoas":{"quantidade":null,"estado":"GRUPO_PEQUENO_SUPRIMIDO"},
                    "tokensEntradaMediosPorChamada":3.0,"tokensSaidaMediosPorChamada":1.5},
                    "custoEstimado":{"valorUsd":0.0,"estadoEconomico":"DISPONIVEL"}}]
                }
                """.formatted(id("A-C"), contexto, id("T"))));

        var detalhe = get(caminho + "/" + contexto + PERIODO, admin);
        assertThat(detalhe.statusCode()).isEqualTo(200);
        assertThat(detalhe.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(detalhe.body()).doesNotContain(APLICACAO, id("A-P"), id("A-E"), id("A-D"), "prompt", "external_request_id");
        var oportunidade = json.readTree(detalhe.body()).path("oportunidade");
        assertThat(oportunidade.size()).isEqualTo(8);
        assertThat(oportunidade.path("contextoId").asString()).isEqualTo(contexto);
        assertThat(oportunidade.path("chamadas").asLong()).isEqualTo(10);
        assertThat(oportunidade.at("/evidencias/registrosConsolidados").asLong()).isEqualTo(3);
        assertThat(oportunidade.at("/evidencias/pessoas/estado").asString()).isEqualTo("GRUPO_PEQUENO_SUPRIMIDO");
        assertThat(oportunidade.at("/evidencias/pessoas/quantidade").isNull()).isTrue();
        assertThat(oportunidade.at("/evidencias/tokensEntradaMediosPorChamada").decimalValue())
                .isEqualByComparingTo("3.0");
        assertThat(oportunidade.at("/custoEstimado/estadoEconomico").asString()).isEqualTo("DISPONIVEL");
        assertThat(oportunidade.at("/proposta/tipo").asString()).isEqualTo("SKILL_CORPORATIVA");
        assertThat(oportunidade.at("/proposta/acao").asString())
                .startsWith("Confira com a equipe")
                .contains("mesma tarefa", "mesmo resultado", "teste um modelo de trabalho",
                        "reúna exemplos e acompanhe o uso");
        assertThat(oportunidade.path("justificativa").asString()).contains("10 pedidos à IA no mesmo projeto e aplicativo");
        assertThat(oportunidade.path("limitacoes").size()).isPositive();

        var adminB = token("B", PapelAcesso.TENANT_ADMIN);
        var outraEmpresa = get(caminho + "/" + contexto + PERIODO, adminB);
        assertThat(outraEmpresa.statusCode()).isEqualTo(403);
        assertThat(json.readTree(outraEmpresa.body()).path("codigo").asString()).isEqualTo("ACESSO_NEGADO");
        var contextoEstrangeiro = get(caminho("B") + "/" + contexto + PERIODO, adminB);
        assertThat(contextoEstrangeiro.statusCode()).isEqualTo(404);
        assertThat(json.readTree(contextoEstrangeiro.body()).path("codigo").asString()).isEqualTo("RECURSO_NAO_ENCONTRADO");
        var propriaListaB = get(caminho("B") + PERIODO, adminB);
        assertThat(json.readTree(propriaListaB.body()).at("/oportunidades/0/contextoId").asString()).isNotEqualTo(contexto);
    }

    @Test
    void naoSomaAplicacoesOuProjetosDiferentesParaAtivarOportunidade() throws Exception {
        inserirProjeto("A", "A-OUTRO");
        uso("A", "A-P", "T", APLICACAO, 6, "success", "2025-06-16T10:00:00");
        uso("A", "A-P", "T", "Outra aplicação", 4, "success", "2025-06-16T10:00:00");
        uso("A", "A-OUTRO", "T", APLICACAO, 6, "success", "2025-06-16T10:00:00");

        var resposta = get(caminho("A") + PERIODO, token("A", PapelAcesso.TENANT_ADMIN));
        assertThat(resposta.statusCode()).isEqualTo(200);
        var corpo = json.readTree(resposta.body());
        assertThat(corpo.path("estado").asString()).isEqualTo("NENHUMA_OPORTUNIDADE");
        assertThat(corpo.at("/cobertura/chamadasContextualizadas").asLong()).isEqualTo(16);
        assertThat(corpo.path("oportunidades").size()).isZero();
    }

    @Test
    void publicaRotuloDeCenarioSomenteParaTenantDeDemonstracao() throws Exception {
        jdbc.update("INSERT INTO demo_tenants VALUES (?, CURRENT_TIMESTAMP)", id("A-C"));
        jdbc.update("UPDATE projects SET project_name = 'DEMO-SUI399: Revisão de pull requests' WHERE project_id = ?",
                id("A-P"));
        jdbc.update("UPDATE projects SET project_name = 'DEMO-SUI399: Revisão de pull requests' WHERE project_id = ?",
                id("B-P"));
        uso("A", "A-P", "T", APLICACAO, 10, "success", "2025-06-16T10:00:00");
        uso("B", "B-P", "T", APLICACAO, 10, "success", "2025-06-16T10:00:00");

        var listaDemo = json.readTree(get(caminho("A") + PERIODO, token("A", PapelAcesso.TENANT_ADMIN)).body());
        var listaReal = json.readTree(get(caminho("B") + PERIODO, token("B", PapelAcesso.TENANT_ADMIN)).body());

        assertThat(listaDemo.at("/oportunidades/0/titulo").asString())
                .isEqualTo("Demonstração sintética · Revisão de pull requests");
        assertThat(listaReal.at("/oportunidades/0/titulo").asString()).isEqualTo("Uso frequente de IA");
        assertThat(listaReal.toString()).doesNotContain("Revisão de pull requests");
    }

    @Test
    void periodoPadraoUsaMesEmCursoEValidaParametrosEAutorizacao() throws Exception {
        var caminho = caminho("A");
        var admin = token("A", PapelAcesso.TENANT_ADMIN);
        assertThat(get(caminho, null).statusCode()).isEqualTo(401);
        for (var papel : List.of(PapelAcesso.COLLABORATOR, PapelAcesso.MANAGER, PapelAcesso.PLATFORM_ADMIN)) {
            assertThat(get(caminho + PERIODO, token("A", papel)).statusCode()).as("papel %s", papel).isEqualTo(403);
        }
        assertThat(get(caminho("B") + PERIODO, admin).statusCode()).isEqualTo(403);

        var inicioConsulta = clock.instant();
        var padrao = get(caminho, admin);
        assertThat(padrao.statusCode()).isEqualTo(200);
        var corpo = json.readTree(padrao.body());
        var fim = Instant.parse(corpo.at("/periodo/fimExclusivo").asString());
        var inicioMes = YearMonth.from(fim.atOffset(ZoneOffset.UTC)).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        assertThat(Instant.parse(corpo.at("/periodo/inicioInclusivo").asString())).isEqualTo(inicioMes);
        assertThat(fim).isBetween(inicioConsulta, clock.instant());
        assertThat(corpo.path("estado").asString()).isEqualTo("DADOS_INSUFICIENTES");
        assertThat(corpo.at("/cobertura/chamadasElegiveis").asLong()).isZero();

        var futuro = YearMonth.now(clock).plusMonths(1).atDay(1);
        for (var invalido : List.of(PERIODO + "&period=2025-07-01", PERIODO + "&empresaId=B",
                "?mes=2025-06-01", "?period=2025-06-15", "?period=0000-01-01", "?period=" + futuro)) {
            var resposta = get(caminho + invalido, admin);
            assertThat(resposta.statusCode()).as("query %s", invalido).isEqualTo(400);
            assertThat(json.readTree(resposta.body()).path("codigo").asString()).isEqualTo("CONSULTA_METRICAS_INVALIDA");
        }
        assertThat(get(caminho + "/contexto-invalido" + PERIODO, admin).statusCode()).isEqualTo(400);
    }

    private void inserirEmpresa(String grupo) {
        var empresa = id(grupo + "-C");
        var departamento = id(grupo + "-D");
        var empregado = id(grupo + "-E");
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                """, empresa, empresa);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Operações', 'operações')
                """, departamento, empresa);
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active)
                VALUES (?, ?, ?, ?, 'Sênior', DATE '2025-01-01', TRUE)
                """, empregado, empresa, departamento, paraEmpresa(jdbc, empresa));
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role)
                VALUES (?, ?, LOWER(?), 'hash-controlado', TRUE, 'TENANT_ADMIN')
                """, empregado, empresa, empregado + "@example.com");
        inserirProjeto(grupo, grupo + "-P");
        jdbc.update("""
                INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                VALUES (?, ?, 'Aprovado', DATE '2025-06-01')
                """, empresa, id("T"));
        jdbc.update("""
                INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id)
                SELECT approved_ai_tool_id, company_id, ? FROM approved_ai_tools WHERE company_id = ? AND ai_tool_id = ?
                """, departamento, empresa, id("T"));
    }

    private void inserirProjeto(String grupo, String projeto) {
        jdbc.update("""
                INSERT INTO projects (project_id, company_id, project_name, project_type, start_date, status)
                VALUES (?, ?, 'Projeto interno restrito', 'Interno', DATE '2025-01-01', 'Ativo')
                """, id(projeto), id(grupo + "-C"));
    }

    private void inserirFerramenta(String ferramenta) {
        jdbc.update("INSERT INTO ai_tools VALUES (?, ?, 'Teste', 'IA', 'Uso')", id(ferramenta), id(ferramenta));
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, 'Modelo', 'Família', 0, 0)",
                id(ferramenta + "-M"), id(ferramenta));
    }

    private void uso(String grupo, String projeto, String ferramenta, String aplicacao, int quantidade,
                     String status, String data) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id,
                  model_id, application, request_count, input_tokens, output_tokens, latency_ms, request_status, project_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 10, 5, 100, ?, ?)
                """, UUID.randomUUID().toString(), LocalDateTime.parse(data), id(grupo + "-E"), id(grupo + "-C"),
                id(grupo + "-D"), id(ferramenta), id(ferramenta + "-M"), aplicacao, quantidade, status,
                projeto == null ? null : id(projeto));
    }

    private String token(String grupo, PapelAcesso papel) {
        var empresa = papel == PapelAcesso.PLATFORM_ADMIN ? null : id(grupo + "-C");
        return tokens.emitirAccessToken(id(grupo + "-E"), empresa, papel, clock.instant()).valor();
    }

    private HttpResponse<String> get(String caminho, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private String caminho(String grupo) {
        return "/api/v1/empresas/" + id(grupo + "-C") + "/oportunidades-recorrencia";
    }

    private String id(String sufixo) {
        return prefixo + "-" + sufixo;
    }
}
