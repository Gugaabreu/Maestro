package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui347_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui347@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class AlertasFinOpsEndpointTests {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SENHA = "senha-usuario-segura";

    @Value("${local.server.port}") int porta;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired PoliticasIaUseCase politicas;

    private String prefixo;
    private String admin;
    private String gerente;
    private String colaborador;
    private String politicaId;

    @BeforeEach
    void preparar() throws Exception {
        prefixo = "SUI347-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        admin = autenticar("admin.sui347@example.com", "senha-global-segura");
        criarEmpresa("A");
        criarEmpresa("B");
        criarDepartamento("A", "D2");
        criarUsuario("A", "M", "D1");
        criarUsuario("A", "C1", "D1");
        criarUsuario("A", "C2", "D2");
        criarUsuario("B", "C1", "D1");
        corpo(enviar("POST", empresa("A") + "/gerentes", json.createObjectNode()
                .put("funcionarioId", id("A-M")).put("principal", true), admin), 201);
        gerente = autenticar(email("A-M"), SENHA);
        colaborador = autenticar(email("A-C1"), SENHA);
        politicaId = politicas.criar(id("A-C"), new PoliticasIaUseCase.Entrada(
                "Limite da equipe", PoliticasIaUseCase.TipoRegra.LIMITE_TOKENS_SAIDA,
                null, null, 100, null, null, Instant.parse("2026-09-01T00:00:00Z"),
                Instant.parse("2026-10-01T00:00:00Z"), PoliticasIaUseCase.Status.ATIVA)).id();
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM ai_governance_alerts WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_governance_policies WHERE company_id LIKE ?", prefixo + "%");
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
    void administradorConsultaFiltrosDeterministicosEDetalheCompleto() throws Exception {
        var antigo = inserirAlerta("A", "C1", "LIMITE_TOKENS", "MEDIA", Instant.parse("2026-09-20T10:00:00Z"));
        var esperado = inserirAlerta("A", "C2", "LIMITE_CUSTO", "ALTA", Instant.parse("2026-09-21T10:00:00Z"));
        inserirAlerta("A", "C1", "RISCO_BLOQUEADO", "CRITICA", Instant.parse("2026-09-22T10:00:00Z"));

        var filtrada = json.readTree(corpo(enviar("GET", alertas("A")
                + "?inicio=2026-09-21T00:00:00Z&fim=2026-09-21T23:59:59Z"
                + "&categoria=LIMITE_CUSTO&severidade=ALTA&status=ABERTO&page=0&size=10",
                null, admin), 200));
        assertThat(filtrada.get("total").asLong()).isOne();
        assertThat(filtrada.get("itens").get(0).get("id").asText()).isEqualTo(esperado.toString());

        var pagina = json.readTree(corpo(enviar("GET", alertas("A") + "?page=0&size=2", null, admin), 200));
        assertThat(pagina.get("total").asLong()).isEqualTo(3);
        assertThat(pagina.get("totalPaginas").asInt()).isEqualTo(2);
        assertThat(pagina.get("itens").get(0).get("ocorridoEm").asText())
                .isEqualTo("2026-09-22T10:00:00Z");

        var detalhe = json.readTree(corpo(enviar("GET", alertas("A") + "/" + antigo, null, admin), 200));
        assertThat(detalhe.get("categoria").asText()).isEqualTo("LIMITE_TOKENS");
        assertThat(detalhe.get("severidade").asText()).isEqualTo("MEDIA");
        assertThat(detalhe.get("evidencia").asText()).isEqualTo("Evidência segura");
        assertThat(detalhe.get("inicioVigencia").asText()).isEqualTo("2026-09-01T00:00:00Z");
        assertThat(detalhe.get("fimVigencia").asText()).isEqualTo("2026-10-01T00:00:00Z");
        assertThat(detalhe.get("ocorridoEm").asText()).isEqualTo("2026-09-20T10:00:00Z");
    }

    @Test
    void resolucaoPreservaHistoricoERegistraResponsavel() throws Exception {
        var alertaId = inserirAlerta("A", "C1", "LIMITE_CUSTO", "ALTA", Instant.parse("2026-09-22T12:00:00Z"));
        var reconhecido = json.readTree(corpo(enviar("PUT", alertas("A") + "/" + alertaId + "/resolucao",
                json.createObjectNode().put("status", "RECONHECIDO"), gerente), 200));
        assertThat(reconhecido.get("status").asText()).isEqualTo("RECONHECIDO");
        assertThat(reconhecido.get("reconhecidoPor").asText()).isEqualTo(id("A-M"));
        assertThat(reconhecido.get("reconhecidoEm").isNull()).isFalse();
        assertThat(reconhecido.get("ocorridoEm").asText()).isEqualTo("2026-09-22T12:00:00Z");

        var resolvido = json.readTree(corpo(enviar("PUT", alertas("A") + "/" + alertaId + "/resolucao",
                json.createObjectNode().put("status", "RESOLVIDO").put("observacao", "Tratado com a equipe"),
                gerente), 200));
        assertThat(resolvido.get("status").asText()).isEqualTo("RESOLVIDO");
        assertThat(resolvido.get("resolvidoPor").asText()).isEqualTo(id("A-M"));
        assertThat(resolvido.get("resolvidoEm").isNull()).isFalse();
        assertThat(resolvido.get("reconhecidoEm").asText()).isEqualTo(reconhecido.get("reconhecidoEm").asText());
        assertThat(resolvido.get("observacaoResolucao").asText()).isEqualTo("Tratado com a equipe");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_governance_alerts WHERE alert_id = ?",
                Integer.class, alertaId)).isOne();
    }

    @Test
    void gerenteVeSomenteDepartamentoEConsultaCrossTenantOuSemPermissaoENegada() throws Exception {
        var proprio = inserirAlerta("A", "C1", "LIMITE_TOKENS", "MEDIA", Instant.now());
        var outroDepartamento = inserirAlerta("A", "C2", "LIMITE_CUSTO", "ALTA", Instant.now());
        inserirAlerta("B", "C1", "LIMITE_TOKENS", "MEDIA", Instant.now());

        var lista = json.readTree(corpo(enviar("GET", alertas("A"), null, gerente), 200));
        assertThat(lista.get("total").asLong()).isOne();
        assertThat(lista.get("itens").get(0).get("id").asText()).isEqualTo(proprio.toString());
        assertThat(enviar("GET", alertas("A") + "/" + outroDepartamento, null, gerente).statusCode()).isEqualTo(404);
        assertThat(enviar("PUT", alertas("A") + "/" + outroDepartamento + "/resolucao",
                json.createObjectNode().put("status", "RESOLVIDO"), gerente).statusCode()).isEqualTo(404);
        assertThat(enviar("GET", alertas("B"), null, gerente).statusCode()).isEqualTo(403);
        assertThat(enviar("GET", alertas("A"), null, colaborador).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT alert_status FROM ai_governance_alerts WHERE alert_id = ?",
                String.class, outroDepartamento)).isEqualTo("ABERTO");
    }

    private UUID inserirAlerta(String grupo, String pessoa, String categoria, String severidade, Instant ocorridoEm) {
        var idAlerta = UUID.randomUUID();
        var politica = grupo.equals("A") ? politicaId : null;
        jdbc.update("""
                INSERT INTO ai_governance_alerts (alert_id, company_id, department_id, user_id, policy_id, occurred_at,
                    category, severity, alert_status, rule_description)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ABERTO', 'Evidência segura')
                """, idAlerta, id(grupo + "-C"),
                id(grupo + (pessoa.equals("C2") ? "-D2" : "-D1")), id(grupo + "-" + pessoa), politica,
                Timestamp.from(ocorridoEm), categoria, severidade);
        return idAlerta;
    }

    private void criarEmpresa(String grupo) throws Exception {
        corpo(enviar("POST", "/api/v1/empresas", json.createObjectNode()
                .put("id", id(grupo + "-C")).put("nome", "Empresa " + id(grupo))
                .put("setor", "Tecnologia").put("porte", "Pequena").put("quantidadeColaboradores", 5), admin), 201);
        criarDepartamento(grupo, "D1");
        corpo(enviar("POST", empresa(grupo) + "/cargos", json.createObjectNode()
                .put("id", id(grupo + "-J")).put("nome", "Analista " + grupo), admin), 201);
    }

    private void criarDepartamento(String grupo, String departamento) throws Exception {
        corpo(enviar("POST", empresa(grupo) + "/departamentos", json.createObjectNode()
                .put("id", id(grupo + "-" + departamento)).put("nome", "Departamento " + grupo + departamento), admin), 201);
    }

    private void criarUsuario(String grupo, String pessoa, String departamento) throws Exception {
        corpo(enviar("POST", empresa(grupo) + "/usuarios", json.createObjectNode()
                .put("id", id(grupo + "-" + pessoa)).put("departamentoId", id(grupo + "-" + departamento))
                .put("cargoId", id(grupo + "-J")).put("senioridade", "Pleno")
                .put("dataContratacao", "2026-01-01").put("centroCusto", "CC-1")
                .put("email", email(grupo + "-" + pessoa)).put("senha", SENHA)
                .put("perfil", "COLLABORATOR").put("ativo", true), admin), 201);
    }

    private String autenticar(String email, String senha) throws Exception {
        return json.readTree(corpo(enviar("POST", "/api/login", json.createObjectNode()
                .put("email", email).put("password", senha), null), 200)).get("accessToken").asText();
    }

    private HttpResponse<String> enviar(String metodo, String caminho, JsonNode payload, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (payload == null) builder.method(metodo, HttpRequest.BodyPublishers.noBody());
        else builder.header("Content-Type", "application/json")
                .method(metodo, HttpRequest.BodyPublishers.ofString(payload.toString()));
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String corpo(HttpResponse<String> resposta, int status) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(status);
        return resposta.body();
    }

    private String empresa(String grupo) { return "/api/v1/empresas/" + id(grupo + "-C"); }
    private String alertas(String grupo) { return empresa(grupo) + "/alertas-finops"; }
    private String email(String sufixo) { return (prefixo + "-" + sufixo + "@example.com").toLowerCase(Locale.ROOT); }
    private String id(String sufixo) { return prefixo + "-" + sufixo; }
}
