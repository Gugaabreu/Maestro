package espm.qsoftaigovernance.identidade;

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
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui279_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui279@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class RbacMultiTenantEndpointTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SENHA = "senha-usuario-segura";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    private String prefixo;
    private String tokenAdmin;

    @BeforeEach
    void preparar() throws Exception {
        prefixo = "SUI279-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        tokenAdmin = autenticar("admin.sui279@example.com", "senha-global-segura");
        criarEstrutura("A");
        criarEstrutura("B");
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM ai_usage_logs WHERE usage_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_models WHERE model_id LIKE ?", prefixo + "%");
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
    void administradorDaEmpresaGerenciaCargosSomenteNoProprioEscopo() throws Exception {
        jdbc.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ? AND company_id = ?", id("A-E1"), id("A-C"));
        var tenant = autenticar(email("A-E1"), SENHA);
        var colaborador = autenticar(email("A-E2"), SENHA);
        var cargo = json.createObjectNode().put("id", id("A-NOVO-CARGO")).put("nome", "Cargo Novo");
        var atualizar = json.createObjectNode().put("nome", "Cargo Atualizado");
        assertThat(enviar("POST", empresa("A") + "/cargos", cargo, tenant).statusCode()).isEqualTo(201);
        assertThat(enviar("PUT", empresa("A") + "/cargos/" + id("A-NOVO-CARGO"), atualizar, tenant).statusCode()).isEqualTo(200);
        assertThat(enviar("POST", empresa("B") + "/cargos", json.createObjectNode().put("id", id("B-NEGADO")).put("nome", "Negado"), tenant).statusCode()).isEqualTo(403);
        assertThat(enviar("PUT", empresa("B") + "/cargos/" + id("B-CARGO"), atualizar, tenant).statusCode()).isEqualTo(403);
        assertThat(enviar("POST", empresa("A") + "/cargos", json.createObjectNode().put("id", id("A-NEGADO")).put("nome", "Negado"), colaborador).statusCode()).isEqualTo(403);
    }

    @Test
    void administradorDaEmpresaPromoveGerenteSomenteNoProprioEscopo() throws Exception {
        jdbc.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ? AND company_id = ?", id("A-E1"), id("A-C"));
        var tenant = autenticar(email("A-E1"), SENHA);
        var colaborador = autenticar(email("A-E2"), SENHA);

        var promovido = enviar("POST", gerentes("A"), json.createObjectNode()
                .put("funcionarioId", id("A-M1")).put("principal", true), tenant);
        assertThat(promovido.statusCode()).isEqualTo(201);
        assertThat(json.readTree(promovido.body()).get("perfil").asString()).isEqualTo("MANAGER");

        var outraEmpresa = enviar("POST", gerentes("B"), json.createObjectNode()
                .put("funcionarioId", id("B-M1")).put("principal", true), tenant);
        assertThat(outraEmpresa.statusCode()).isEqualTo(403);

        var semPermissao = enviar("POST", gerentes("A"), json.createObjectNode()
                .put("funcionarioId", id("A-M2")).put("principal", false), colaborador);
        assertThat(semPermissao.statusCode()).isEqualTo(403);
    }

    @Test
    void promoveFuncionarioSemDuplicarCadastroETrocaPrincipalAutomaticamente() throws Exception {
        var semPrincipal = enviar("POST", gerentes("A"), json.createObjectNode()
                .put("funcionarioId", id("A-E1")), tokenAdmin);
        assertThat(semPrincipal.statusCode()).isEqualTo(400);
        assertThat(contar("department_managers", "manager_id", id("A-E1"))).isZero();

        var primeiro = promover("A", "M1", true);
        assertThat(primeiro.statusCode()).isEqualTo(201);
        assertThat(json.readTree(primeiro.body()).get("perfil").asString()).isEqualTo("MANAGER");
        assertThat(json.readTree(primeiro.body()).get("principal").asBoolean()).isTrue();

        var segundo = promover("A", "M2", true);
        assertThat(segundo.statusCode()).isEqualTo(201);

        var consultaPrimeiro = enviar("GET", gerentes("A") + "/" + id("A-M1"), null, tokenAdmin);
        var consultaSegundo = enviar("GET", gerentes("A") + "/" + id("A-M2"), null, tokenAdmin);
        assertThat(json.readTree(consultaPrimeiro.body()).get("principal").asBoolean()).isFalse();
        assertThat(json.readTree(consultaSegundo.body()).get("principal").asBoolean()).isTrue();

        var lista = json.readTree(enviar(
                "GET", gerentes("A") + "?departamentoId=" + id("A-D1"), null, tokenAdmin
        ).body());
        assertThat(lista.get("totalElementos").asLong()).isEqualTo(2);
        assertThat(lista.get("itens").size()).isEqualTo(2);
        assertThat(contar("employees", "employee_id", id("A-M1"))).isOne();
        assertThat(contar("auth_users", "user_id", id("A-M1"))).isOne();

        var duplicado = enviar("POST", empresa("A") + "/usuarios", usuario(
                "A-M1", "A-D1", "duplicado-" + email("A-M1")
        ), tokenAdmin);
        assertThat(duplicado.statusCode()).isEqualTo(409);
        assertThat(contar("employees", "employee_id", id("A-M1"))).isOne();
        assertThat(contar("auth_users", "user_id", id("A-M1"))).isOne();
    }

    @Test
    void despromoveGerenteSomenteParaColaboradorERemoveVinculos() throws Exception {
        corpo(promover("A", "M1", true), 201);
        autenticar(email("A-M1"), SENHA);

        var resposta = enviar("DELETE", gerentes("A") + "/" + id("A-M1"), null, tokenAdmin);

        assertThat(resposta.statusCode()).isEqualTo(204);
        assertThat(jdbc.queryForObject(
                "SELECT access_role FROM auth_users WHERE company_id = ? AND user_id = ?",
                String.class, id("A-C"), id("A-M1")
        )).isEqualTo("COLLABORATOR");
        assertThat(contar("department_managers", "manager_id", id("A-M1"))).isZero();
        assertThat(contar("department_primary_managers", "manager_id", id("A-M1"))).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL
                """, Integer.class, id("A-M1"))).isZero();

        var naoGerente = enviar("DELETE", gerentes("A") + "/" + id("A-E1"), null, tokenAdmin);
        assertThat(naoGerente.statusCode()).isEqualTo(409);
        assertThat(jdbc.queryForObject(
                "SELECT access_role FROM auth_users WHERE company_id = ? AND user_id = ?",
                String.class, id("A-C"), id("A-E1")
        )).isEqualTo("COLLABORATOR");
    }

    @Test
    void gerenteConsultaSomenteSeuDepartamentoENaoExecutaMutacoes() throws Exception {
        promover("A", "M1", true);
        var tokenGerente = autenticar(email("A-M1"), SENHA);
        var tokenFuncionario = autenticar(email("A-E1"), SENHA);
        var totalAntes = jdbc.queryForObject("SELECT COUNT(*) FROM employees", Integer.class);

        var equipe = enviar("GET", funcionarios("A", "D1"), null, tokenGerente);
        assertThat(equipe.statusCode()).isEqualTo(200);
        assertThat(json.readTree(equipe.body()).get("totalElementos").asLong()).isEqualTo(3);
        assertThat(equipe.body()).doesNotContain("senha", "password", "hash", "token");

        assertThat(enviar(
                "GET", funcionarios("A", "D1") + "/" + id("A-E1"), null, tokenGerente
        ).statusCode()).isEqualTo(200);
        assertThat(enviar(
                "GET", funcionarios("A", "D1") + "/" + id("A-E2"), null, tokenGerente
        ).statusCode()).isEqualTo(404);
        assertThat(enviar("GET", funcionarios("A", "D2"), null, tokenGerente).statusCode()).isEqualTo(404);
        assertThat(enviar("GET", funcionarios("B", "D1"), null, tokenGerente).statusCode()).isEqualTo(403);
        assertThat(enviar("GET", funcionarios("A", "D1"), null, tokenFuncionario).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE user_id = ? AND event_type = 'AUTHORIZATION' AND result = 'DENIED'
                """, Integer.class, id("A-E1"))).isPositive();

        var negado = enviar("POST", empresa("A") + "/usuarios", usuario(
                "A-NEGADO", "A-D1", "negado-" + email("A-E1")
        ), tokenGerente);
        assertThat(negado.statusCode()).isEqualTo(403);
        var atualizacaoNegada = usuario("A-E1", "A-D2", "alterado-" + email("A-E1"));
        atualizacaoNegada.remove("id");
        assertThat(enviar(
                "PUT", empresa("A") + "/usuarios/" + id("A-E1"), atualizacaoNegada, tokenGerente
        ).statusCode()).isEqualTo(403);
        assertThat(enviar("GET", "/api/v1/importacoes?empresaId=" + id("A-C"), null, tokenGerente)
                .statusCode()).isEqualTo(403);
        assertThat(enviar("GET", "/api/v1/consumos-ia?empresaId=" + id("A-C")
                + "&inicio=2026-01-01T00:00:00&fim=2026-02-01T00:00:00", null, tokenGerente)
                .statusCode()).isEqualTo(403);
        assertThat(enviar("GET", "/api/v1/importacoes?empresaId=" + id("A-C"), null, tokenAdmin)
                .statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employees", Integer.class)).isEqualTo(totalAntes);
        assertThat(contar("employees", "employee_id", id("A-NEGADO"))).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT department_id FROM employees WHERE employee_id = ?", String.class, id("A-E1")
        )).isEqualTo(id("A-D1"));
        assertThat(jdbc.queryForObject(
                "SELECT email_normalized FROM auth_users WHERE user_id = ?", String.class, id("A-E1")
        )).isEqualTo(email("A-E1"));
    }

    @Test
    void tokenTenantEmitidoAntesDaPromocaoPerdePermissaoERefreshEhRevogado() throws Exception {
        criarConsumos();
        var tokenTenantAnterior = autenticar(email("A-M1"), SENHA);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL
                """, Integer.class, id("A-M1"))).isPositive();

        corpo(promover("A", "M1", true), 201);
        var consumoNegado = json.createObjectNode()
                .put("id", id("USO-TOKEN-ANTIGO"))
                .put("ocorridoEm", "2026-01-20T10:00:00")
                .put("colaboradorId", id("A-E1"))
                .put("empresaId", id("A-C"))
                .put("departamentoId", id("A-D1"))
                .put("ferramentaId", id("TOOL"))
                .put("modeloId", id("MODEL"))
                .put("aplicacao", "Aplicação")
                .put("quantidadeRequisicoes", 1)
                .put("tokensEntrada", 10)
                .put("tokensSaida", 5)
                .put("latenciaMs", 20)
                .put("status", "success")
                .put("centroCusto", "CC-1");

        assertThat(enviar(
                "POST", "/api/v1/consumos-ia", consumoNegado, tokenTenantAnterior
        ).statusCode()).isEqualTo(403);
        assertThat(contar("ai_usage_logs", "usage_id", id("USO-TOKEN-ANTIGO"))).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ? AND revoked_at IS NULL
                """, Integer.class, id("A-M1"))).isZero();
    }

    @Test
    void administradorDesativaGerenteRemoveCondicaoPrincipalEPreservaVinculo() throws Exception {
        corpo(promover("A", "M1", true), 201);
        var tokenGerente = autenticar(email("A-M1"), SENHA);
        var atualizacao = usuario("A-M1", "A-D1", "novo-" + email("A-M1"));
        atualizacao.remove("id");
        atualizacao.put("perfil", "MANAGER");
        atualizacao.put("ativo", false);

        var resposta = enviar(
                "PUT", empresa("A") + "/usuarios/" + id("A-M1"), atualizacao, tokenAdmin
        );
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(json.readTree(resposta.body()).get("ativo").asBoolean()).isFalse();
        assertThat(enviar("GET", funcionarios("A", "D1"), null, tokenGerente).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject(
                "SELECT active FROM employees WHERE employee_id = ?", Boolean.class, id("A-M1")
        )).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT active FROM auth_users WHERE user_id = ?", Boolean.class, id("A-M1")
        )).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT department_id FROM department_managers WHERE manager_id = ?", String.class, id("A-M1")
        )).isEqualTo(id("A-D1"));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM department_primary_managers
                WHERE company_id = ? AND department_id = ? AND manager_id = ?
                """, Integer.class, id("A-C"), id("A-D1"), id("A-M1"))).isZero();

        var gerenteInativo = enviar("GET", gerentes("A") + "/" + id("A-M1"), null, tokenAdmin);
        assertThat(gerenteInativo.statusCode()).isEqualTo(200);
        assertThat(json.readTree(gerenteInativo.body()).get("principal").asBoolean()).isFalse();
    }

    @Test
    void transferenciaRevogaDepartamentoAnteriorMesmoComTokenJaEmitido() throws Exception {
        promover("A", "M1", true);
        promover("A", "M2", false);
        var tokenGerente = autenticar(email("A-M1"), SENHA);
        assertThat(enviar("GET", funcionarios("A", "D1"), null, tokenGerente).statusCode()).isEqualTo(200);

        var transferencia = json.createObjectNode().put("departamentoId", id("A-D2")).put("principal", true);
        var resposta = enviar("PUT", gerentes("A") + "/" + id("A-M1"), transferencia, tokenAdmin);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(json.readTree(resposta.body()).get("departamento").get("id").asString()).isEqualTo(id("A-D2"));

        assertThat(enviar("GET", funcionarios("A", "D1"), null, tokenGerente).statusCode()).isEqualTo(404);
        assertThat(enviar("GET", funcionarios("A", "D2"), null, tokenGerente).statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("""
                SELECT department_id FROM department_managers WHERE manager_id = ?
                """, String.class, id("A-M1"))).isEqualTo(id("A-D2"));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM department_primary_managers
                WHERE company_id = ? AND department_id = ? AND manager_id = ?
                """, Integer.class, id("A-C"), id("A-D2"), id("A-M1"))).isOne();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM department_primary_managers WHERE company_id = ? AND department_id = ?
                """, Integer.class, id("A-C"), id("A-D1"))).isZero();
    }

    @Test
    void gerenteConsultaSomenteConsumoDoFuncionarioAutorizado() throws Exception {
        promover("A", "M1", true);
        var tokenGerente = autenticar(email("A-M1"), SENHA);
        criarConsumos();

        var caminho = funcionarios("A", "D1") + "/" + id("A-E1")
                + "/consumos-ia?inicio=2026-01-01T00:00:00&fim=2026-02-01T00:00:00";
        var resposta = enviar("GET", caminho, null, tokenGerente);
        assertThat(resposta.statusCode()).isEqualTo(200);
        var pagina = json.readTree(resposta.body());
        assertThat(pagina.get("totalElementos").asLong()).isOne();
        assertThat(pagina.get("itens").get(0).get("id").asString()).isEqualTo(id("USO-E1"));

        var outroDepartamento = funcionarios("A", "D1") + "/" + id("A-E2")
                + "/consumos-ia?inicio=2026-01-01T00:00:00&fim=2026-02-01T00:00:00";
        assertThat(enviar("GET", outroDepartamento, null, tokenGerente).statusCode()).isEqualTo(404);
        assertThat(enviar("GET", caminho.replace(empresa("A"), empresa("B")), null, tokenGerente)
                .statusCode()).isEqualTo(403);
    }

    @Test
    void detalhesGerenciaisSeparamUsoDoDepartamentoDeMesSemAtividade() throws Exception {
        corpo(promover("A", "M1", true), 201);
        var gerente = autenticar(email("A-M1"), SENHA);
        criarConsumos();

        var resposta = enviar("GET", empresa("A") + "/gerencia/detalhes-uso?inicio=2026-01&fim=2026-02",
                null, gerente);
        assertThat(resposta.statusCode()).isEqualTo(200);
        assertThat(resposta.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(json.readTree(resposta.body())).isEqualTo(json.readTree("""
                {
                  "departamentoId": "%s",
                  "porHora": [{"dia":"2026-01-15","hora":10,"tokens":15,"registrosSemTokens":0}],
                  "modelos": [{"ferramentaId":"%s","ferramentaNome":"Ferramenta %s",
                               "modeloId":"%s","modeloNome":"Modelo %s","chamadas":1}],
                  "chamadasMensais": [{"mes":"2026-01","chamadas":1}],
                  "foraPolitica": [
                    {"mes":"2026-01","tokensForaPolitica":15,"chamadas":1,
                     "chamadasForaPolitica":1,"classificacaoCompleta":false},
                    {"mes":"2026-02","tokensForaPolitica":0,"chamadas":0,
                     "chamadasForaPolitica":0,"classificacaoCompleta":true}
                  ]
                }
                """.formatted(id("A-D1"), id("TOOL"), prefixo, id("MODEL"), prefixo)));
    }

    private void criarEstrutura(String grupo) throws Exception {
        corpo(enviar("POST", "/api/v1/empresas", json.createObjectNode()
                .put("id", id(grupo + "-C")).put("nome", "Empresa " + id(grupo))
                .put("setor", "Tecnologia").put("porte", "Pequena")
                .put("quantidadeColaboradores", 10), tokenAdmin), 201);
        for (var departamento : new String[]{"D1", "D2"}) {
            corpo(enviar("POST", empresa(grupo) + "/departamentos", json.createObjectNode()
                    .put("id", id(grupo + "-" + departamento))
                    .put("nome", "Departamento " + grupo + departamento), tokenAdmin), 201);
        }
        corpo(enviar("POST", empresa(grupo) + "/cargos", json.createObjectNode()
                .put("id", id(grupo + "-CARGO")).put("nome", "Analista " + grupo), tokenAdmin), 201);
        corpo(enviar("POST", empresa(grupo) + "/usuarios", usuario(grupo + "-M1", grupo + "-D1", email(grupo + "-M1")), tokenAdmin), 201);
        corpo(enviar("POST", empresa(grupo) + "/usuarios", usuario(grupo + "-M2", grupo + "-D1", email(grupo + "-M2")), tokenAdmin), 201);
        corpo(enviar("POST", empresa(grupo) + "/usuarios", usuario(grupo + "-E1", grupo + "-D1", email(grupo + "-E1")), tokenAdmin), 201);
        corpo(enviar("POST", empresa(grupo) + "/usuarios", usuario(grupo + "-E2", grupo + "-D2", email(grupo + "-E2")), tokenAdmin), 201);
    }

    private HttpResponse<String> promover(String grupo, String funcionario, boolean principal) throws Exception {
        return enviar("POST", gerentes(grupo), json.createObjectNode()
                .put("funcionarioId", id(grupo + "-" + funcionario)).put("principal", principal), tokenAdmin);
    }

    private void criarConsumos() {
        jdbc.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES (?, ?, 'QSOFT', 'Assistente', 'Corporativa')
                """, id("TOOL"), "Ferramenta " + prefixo);
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                VALUES (?, ?, ?, 'Família')
                """, id("MODEL"), id("TOOL"), "Modelo " + prefixo);
        inserirConsumo("USO-E1", "A-E1", "A-D1");
        inserirConsumo("USO-E2", "A-E2", "A-D2");
    }

    private void inserirConsumo(String uso, String funcionario, String departamento) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (
                    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
                    application, request_count, input_tokens, output_tokens, latency_ms, request_status, cost_center
                ) VALUES (?, TIMESTAMP '2026-01-15 10:00:00', ?, ?, ?, ?, ?,
                          'Aplicação', 1, 10, 5, 20.000, 'SUCCESS', 'CC-1')
                """, id(uso), id(funcionario), id("A-C"), id(departamento), id("TOOL"), id("MODEL"));
    }

    private ObjectNode usuario(String sufixo, String departamento, String email) {
        return json.createObjectNode()
                .put("id", id(sufixo)).put("departamentoId", id(departamento))
                .put("cargoId", id(sufixo.substring(0, 1) + "-CARGO"))
                .put("senioridade", "Pleno").put("dataContratacao", "2026-01-01")
                .put("centroCusto", "CC-1").put("email", email).put("senha", SENHA)
                .put("perfil", "COLLABORATOR").put("ativo", true);
    }

    private String autenticar(String email, String senha) throws Exception {
        var resposta = enviar("POST", "/api/login", json.createObjectNode()
                .put("email", email).put("password", senha), null);
        return json.readTree(corpo(resposta, 200)).get("accessToken").asString();
    }

    private HttpResponse<String> enviar(String metodo, String caminho, JsonNode payload, String token)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (payload != null) {
            builder.header("Content-Type", "application/json")
                    .method(metodo, HttpRequest.BodyPublishers.ofString(payload.toString()));
        } else {
            builder.method(metodo, HttpRequest.BodyPublishers.noBody());
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String corpo(HttpResponse<String> resposta, int status) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(status);
        return resposta.body();
    }

    private int contar(String tabela, String coluna, String valor) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + tabela + " WHERE " + coluna + " = ?", Integer.class, valor
        );
    }

    private String empresa(String grupo) {
        return "/api/v1/empresas/" + id(grupo + "-C");
    }

    private String gerentes(String grupo) {
        return empresa(grupo) + "/gerentes";
    }

    private String funcionarios(String grupo, String departamento) {
        return empresa(grupo) + "/departamentos/" + id(grupo + "-" + departamento) + "/funcionarios";
    }

    private String email(String sufixo) {
        return (prefixo + "-" + sufixo + "@example.com").toLowerCase(Locale.ROOT);
    }

    private String id(String sufixo) {
        return prefixo + "-" + sufixo;
    }
}
