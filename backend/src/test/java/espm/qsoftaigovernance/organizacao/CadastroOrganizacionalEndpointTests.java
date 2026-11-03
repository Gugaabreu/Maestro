package espm.qsoftaigovernance.organizacao;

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
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui328_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui328@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class CadastroOrganizacionalEndpointTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String EMAIL_ADMIN = "admin.sui328@example.com";
    private static final String SENHA_ADMIN = "senha-global-segura";
    private static final String SENHA_USUARIO = "senha-usuario-segura";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper json;

    private String prefixo;

    @BeforeEach
    void prepararIdentificadores() {
        prefixo = "SUI328-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    @AfterEach
    void removerDadosDoTeste() {
        jdbcTemplate.update(
                "DELETE FROM authentication_login_events WHERE company_id = ? OR email_normalized IN (?, ?, ?)",
                empresaId(), EMAIL_ADMIN, emailUsuario(), emailUsuarioAtualizado()
        );
        jdbcTemplate.update(
                "DELETE FROM refresh_tokens WHERE user_id = ? OR user_id IN "
                        + "(SELECT user_id FROM auth_users WHERE email_normalized = ?)",
                usuarioId(), EMAIL_ADMIN
        );
        jdbcTemplate.update("DELETE FROM auth_users WHERE user_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM employees WHERE employee_id = ?", usuarioId());
        jdbcTemplate.update("DELETE FROM job_roles WHERE job_role_id IN (?, ?)", cargoId(), cargoAlternativoId());
        jdbcTemplate.update("DELETE FROM departments WHERE department_id IN (?, ?)",
                departamentoId(), departamentoAlternativoId());
        jdbcTemplate.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    void cadastraConsultaEAtualizaEstruturaCompletaComRelacionamentosPersistidos() throws Exception {
        var tokenAdmin = autenticarAdmin();

        var empresa = corpo(enviar("POST", "/api/v1/empresas", empresaPayload(), tokenAdmin), 201);
        assertThat(empresa.get("id").asString()).isEqualTo(empresaId());
        assertThat(empresa.get("nome").asString()).isEqualTo("Empresa SUI-328");

        corpo(enviar("POST", caminhoEmpresa() + "/departamentos",
                recursoNomePayload(departamentoId(), "Engenharia"), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/cargos",
                recursoNomePayload(cargoId(), "Pessoa Desenvolvedora"), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/departamentos",
                recursoNomePayload(departamentoAlternativoId(), "Qualidade"), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/cargos",
                recursoNomePayload(cargoAlternativoId(), "Pessoa QA"), tokenAdmin), 201);

        var usuarioCriado = corpo(enviar(
                "POST", caminhoEmpresa() + "/usuarios", usuarioPayload(), tokenAdmin
        ), 201);
        validarUsuario(
                usuarioCriado, emailUsuario(), "Engenharia", "Pessoa Desenvolvedora", "Pleno", "CC-ENG"
        );

        var empresaConsultada = corpo(enviar("GET", caminhoEmpresa(), null, tokenAdmin), 200);
        var departamentoConsultado = corpo(enviar(
                "GET", caminhoEmpresa() + "/departamentos/" + departamentoId(), null, tokenAdmin
        ), 200);
        var cargoConsultado = corpo(enviar(
                "GET", caminhoEmpresa() + "/cargos/" + cargoId(), null, tokenAdmin
        ), 200);
        var usuarioConsultado = corpo(enviar(
                "GET", caminhoEmpresa() + "/usuarios/" + usuarioId(), null, tokenAdmin
        ), 200);

        assertThat(empresaConsultada.get("id").asString()).isEqualTo(empresaId());
        assertThat(departamentoConsultado.at("/empresa/id").asString()).isEqualTo(empresaId());
        assertThat(cargoConsultado.at("/empresa/id").asString()).isEqualTo(empresaId());
        validarUsuario(
                usuarioConsultado, emailUsuario(), "Engenharia", "Pessoa Desenvolvedora", "Pleno", "CC-ENG"
        );

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employees e JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id WHERE e.employee_id = ? AND e.company_id = ? "
                        + "AND e.department_id = ? AND e.job_role_id = ? AND j.job_role_name = ?",
                Integer.class, usuarioId(), empresaId(), departamentoId(), cargoId(), "Pessoa Desenvolvedora"
        )).isOne();
        var senhaHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId()
        );
        assertThat(senhaHash).startsWith("$2").doesNotContain(SENHA_USUARIO);

        corpo(enviar("PUT", caminhoEmpresa(), empresaAtualizadaPayload(), tokenAdmin), 200);
        corpo(enviar("PUT", caminhoEmpresa() + "/departamentos/" + departamentoAlternativoId(),
                nomePayload("Garantia de Qualidade"), tokenAdmin), 200);
        corpo(enviar("PUT", caminhoEmpresa() + "/cargos/" + cargoAlternativoId(),
                nomePayload("Analista de QA"), tokenAdmin), 200);

        var usuarioAtualizado = corpo(enviar(
                "PUT", caminhoEmpresa() + "/usuarios/" + usuarioId(), usuarioAtualizadoPayload(), tokenAdmin
        ), 200);
        validarUsuario(
                usuarioAtualizado, emailUsuarioAtualizado(), "Garantia de Qualidade", "Analista de QA",
                "Sênior", "CC-QA"
        );
        assertThat(usuarioAtualizado.at("/empresa/nome").asString()).isEqualTo("Empresa SUI-328 Atualizada");

        var usuarioReconsultado = corpo(enviar(
                "GET", caminhoEmpresa() + "/usuarios/" + usuarioId(), null, tokenAdmin
        ), 200);
        validarUsuario(
                usuarioReconsultado, emailUsuarioAtualizado(), "Garantia de Qualidade", "Analista de QA",
                "Sênior", "CC-QA"
        );
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employees e JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id WHERE e.employee_id = ? AND e.department_id = ? "
                        + "AND e.job_role_id = ? AND j.job_role_name = ?",
                Integer.class, usuarioId(), departamentoAlternativoId(), cargoAlternativoId(), "Analista de QA"
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId()
        )).isEqualTo(senhaHash);

        var tokenUsuario = autenticar(emailUsuarioAtualizado(), SENHA_USUARIO);
        assertThat(enviar("GET", caminhoEmpresa(), null, tokenUsuario).statusCode()).isEqualTo(403);
    }

    @Test
    void rejeitaIdsDuplicadosSemAlterarOsRegistrosOriginais() throws Exception {
        var tokenAdmin = autenticarAdmin();
        corpo(enviar("POST", "/api/v1/empresas", empresaPayload(), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/departamentos",
                recursoNomePayload(departamentoId(), "Engenharia"), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/cargos",
                recursoNomePayload(cargoId(), "Pessoa Desenvolvedora"), tokenAdmin), 201);
        corpo(enviar("POST", caminhoEmpresa() + "/usuarios", usuarioPayload(), tokenAdmin), 201);

        var empresaDuplicada = empresaPayload().put("nome", "Empresa indevidamente sobrescrita");
        validarConflito(
                enviar("POST", "/api/v1/empresas", empresaDuplicada, tokenAdmin),
                "CONFLITO_ORGANIZACIONAL"
        );
        validarConflito(
                enviar("POST", caminhoEmpresa() + "/departamentos",
                        recursoNomePayload(departamentoId(), "Departamento sobrescrito"), tokenAdmin),
                "CONFLITO_ORGANIZACIONAL"
        );
        validarConflito(
                enviar("POST", caminhoEmpresa() + "/cargos",
                        recursoNomePayload(cargoId(), "Cargo sobrescrito"), tokenAdmin),
                "CONFLITO_ORGANIZACIONAL"
        );
        var usuarioDuplicado = usuarioPayload().put("email", "outro." + emailUsuario());
        validarConflito(
                enviar("POST", caminhoEmpresa() + "/usuarios", usuarioDuplicado, tokenAdmin),
                "USUARIO_DUPLICADO"
        );

        assertThat(corpo(enviar("GET", caminhoEmpresa(), null, tokenAdmin), 200)
                .get("nome").asString()).isEqualTo("Empresa SUI-328");
        assertThat(corpo(enviar(
                "GET", caminhoEmpresa() + "/departamentos/" + departamentoId(), null, tokenAdmin
        ), 200).get("nome").asString()).isEqualTo("Engenharia");
        assertThat(corpo(enviar(
                "GET", caminhoEmpresa() + "/cargos/" + cargoId(), null, tokenAdmin
        ), 200).get("nome").asString()).isEqualTo("Pessoa Desenvolvedora");
        validarUsuario(
                corpo(enviar("GET", caminhoEmpresa() + "/usuarios/" + usuarioId(), null, tokenAdmin), 200),
                emailUsuario(), "Engenharia", "Pessoa Desenvolvedora", "Pleno", "CC-ENG"
        );

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM companies WHERE company_id = ?", Integer.class, empresaId()
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM departments WHERE department_id = ?", Integer.class, departamentoId()
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM job_roles WHERE job_role_id = ?", Integer.class, cargoId()
        )).isOne();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE employee_id = ?", Integer.class, usuarioId()
        )).isOne();
    }

    @Test
    void listaEExcluiEmpresaSemPermitirOperacaoSemAutenticacao() throws Exception {
        var tokenAdmin = autenticarAdmin();
        corpo(enviar("POST", "/api/v1/empresas", empresaPayload(), tokenAdmin), 201);

        var empresas = corpo(enviar("GET", "/api/v1/empresas", null, tokenAdmin), 200);
        assertThat(empresas.isArray()).isTrue();
        assertThat(StreamSupport.stream(empresas.spliterator(), false)
                .map(item -> item.get("id").asString()).toList()).contains(empresaId());

        assertThat(enviar("DELETE", caminhoEmpresa(), null, null).statusCode()).isEqualTo(401);
        assertThat(enviar("DELETE", caminhoEmpresa(), null, tokenAdmin).statusCode()).isEqualTo(204);
        assertThat(enviar("GET", caminhoEmpresa(), null, tokenAdmin).statusCode()).isEqualTo(404);
    }

    private void validarUsuario(
            JsonNode usuario,
            String email,
            String departamento,
            String cargo,
            String senioridade,
            String centroCusto
    ) {
        assertThat(usuario.get("id").asString()).isEqualTo(usuarioId());
        assertThat(usuario.get("email").asString()).isEqualTo(email);
        assertThat(usuario.at("/empresa/id").asString()).isEqualTo(empresaId());
        assertThat(usuario.at("/departamento/nome").asString()).isEqualTo(departamento);
        assertThat(usuario.at("/cargo/nome").asString()).isEqualTo(cargo);
        assertThat(usuario.get("senioridade").asString()).isEqualTo(senioridade);
        assertThat(usuario.get("centroCusto").asString()).isEqualTo(centroCusto);
        assertThat(usuario.get("perfil").asString()).isEqualTo("COLLABORATOR");
        assertThat(usuario.get("ativo").asBoolean()).isTrue();
    }

    private String autenticarAdmin() throws Exception {
        return autenticar(EMAIL_ADMIN, SENHA_ADMIN);
    }

    private String autenticar(String email, String senha) throws Exception {
        var payload = json.createObjectNode().put("email", email).put("password", senha);
        return corpo(enviar("POST", "/api/login", payload, null), 200).get("accessToken").asString();
    }

    private HttpResponse<String> enviar(String metodo, String caminho, ObjectNode payload, String token)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (payload != null) {
            builder.header("Content-Type", "application/json");
        }
        switch (metodo) {
            case "GET" -> builder.GET();
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
            case "DELETE" -> builder.DELETE();
            default -> throw new IllegalArgumentException("Método HTTP não suportado: " + metodo);
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode corpo(HttpResponse<String> resposta, int statusEsperado) {
        assertThat(resposta.statusCode())
                .withFailMessage("Resposta inesperada (%s): %s", resposta.statusCode(), resposta.body())
                .isEqualTo(statusEsperado);
        return json.readTree(resposta.body());
    }

    private void validarConflito(HttpResponse<String> resposta, String codigoEsperado) {
        var problema = corpo(resposta, 409);
        assertThat(problema.get("codigo").asString()).isEqualTo(codigoEsperado);
    }

    private ObjectNode empresaPayload() {
        return json.createObjectNode()
                .put("id", empresaId())
                .put("nome", "Empresa SUI-328")
                .put("setor", "Tecnologia")
                .put("porte", "Média")
                .put("quantidadeColaboradores", 120);
    }

    private ObjectNode empresaAtualizadaPayload() {
        return json.createObjectNode()
                .put("nome", "Empresa SUI-328 Atualizada")
                .put("setor", "Serviços de Tecnologia")
                .put("porte", "Grande")
                .put("quantidadeColaboradores", 180);
    }

    private ObjectNode recursoNomePayload(String id, String nome) {
        return json.createObjectNode().put("id", id).put("nome", nome);
    }

    private ObjectNode nomePayload(String nome) {
        return json.createObjectNode().put("nome", nome);
    }

    private ObjectNode usuarioPayload() {
        return json.createObjectNode()
                .put("id", usuarioId())
                .put("departamentoId", departamentoId())
                .put("cargoId", cargoId())
                .put("senioridade", "Pleno")
                .put("dataContratacao", "2026-09-01")
                .put("centroCusto", "CC-ENG")
                .put("email", emailUsuario().toUpperCase(Locale.ROOT))
                .put("senha", SENHA_USUARIO)
                .put("perfil", "COLLABORATOR")
                .put("ativo", true);
    }

    private ObjectNode usuarioAtualizadoPayload() {
        return json.createObjectNode()
                .put("departamentoId", departamentoAlternativoId())
                .put("cargoId", cargoAlternativoId())
                .put("senioridade", "Sênior")
                .put("dataContratacao", "2026-09-01")
                .put("centroCusto", "CC-QA")
                .put("email", emailUsuarioAtualizado())
                .put("perfil", "COLLABORATOR")
                .put("ativo", true);
    }

    private String caminhoEmpresa() {
        return "/api/v1/empresas/" + empresaId();
    }

    private String empresaId() {
        return prefixo + "-C";
    }

    private String departamentoId() {
        return prefixo + "-D1";
    }

    private String departamentoAlternativoId() {
        return prefixo + "-D2";
    }

    private String cargoId() {
        return prefixo + "-R1";
    }

    private String cargoAlternativoId() {
        return prefixo + "-R2";
    }

    private String usuarioId() {
        return prefixo + "-U";
    }

    private String emailUsuario() {
        return prefixo.toLowerCase(Locale.ROOT) + "@example.com";
    }

    private String emailUsuarioAtualizado() {
        return "atualizado." + emailUsuario();
    }
}
