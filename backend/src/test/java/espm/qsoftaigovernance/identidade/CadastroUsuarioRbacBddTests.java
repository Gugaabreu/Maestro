package espm.qsoftaigovernance.identidade;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui14_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui14@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class CadastroUsuarioRbacBddTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String EMAIL_ADMIN = "admin.sui14@example.com";
    private static final String SENHA_ADMIN = "senha-global-segura";
    private static final String SENHA_USUARIO = "senha-usuario-segura";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    private String prefixo;
    private String tokenAdmin;

    @BeforeEach
    void prepararCenario() throws Exception {
        prefixo = "SUI14-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, 'Empresa SUI-14', 'Tecnologia', 'Média', 10)
                """, empresaId());
        jdbc.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES (?, ?, 'Engenharia', 'engenharia')
                """, departamentoId(), empresaId());
        jdbc.update("""
                INSERT INTO job_roles (
                    job_role_id, company_id, job_role_name, job_role_name_normalized
                ) VALUES (?, ?, 'Pessoa Desenvolvedora', 'pessoa desenvolvedora')
                """, cargoId(), empresaId());
        tokenAdmin = autenticar(EMAIL_ADMIN, SENHA_ADMIN);
    }

    @AfterEach
    void limparCenario() {
        jdbc.update("DELETE FROM authentication_login_events WHERE company_id = ? OR email_normalized = ?",
                empresaId(), EMAIL_ADMIN);
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id IN "
                + "(SELECT user_id FROM auth_users WHERE company_id = ?)", empresaId());
        jdbc.update("DELETE FROM auth_users WHERE company_id = ?", empresaId());
        jdbc.update("DELETE FROM employees WHERE company_id = ?", empresaId());
        jdbc.update("DELETE FROM job_roles WHERE company_id = ?", empresaId());
        jdbc.update("DELETE FROM departments WHERE company_id = ?", empresaId());
        jdbc.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    @DisplayName("Dado um cadastro válido, quando o administrador cadastra o usuário, então persiste os vínculos")
    void cadastraUsuarioComSucesso() throws Exception {
        var resposta = enviarCadastro(usuarioPayload(usuarioId("U1"), email("usuario")), tokenAdmin);

        assertThat(resposta.statusCode()).isEqualTo(201);
        var corpo = json.readTree(resposta.body());
        assertThat(corpo.get("id").asString()).isEqualTo(usuarioId("U1"));
        assertThat(corpo.get("email").asString()).isEqualTo(email("usuario"));
        assertThat(corpo.get("perfil").asString()).isEqualTo("COLLABORATOR");
        assertThat(corpo.at("/empresa/id").asString()).isEqualTo(empresaId());
        assertThat(corpo.at("/departamento/id").asString()).isEqualTo(departamentoId());
        assertThat(corpo.at("/cargo/id").asString()).isEqualTo(cargoId());

        assertThat(contarColaborador(usuarioId("U1"))).isOne();
        assertThat(contarUsuario(usuarioId("U1"))).isOne();
        var cadastro = jdbc.queryForMap("""
                SELECT email_normalized, password_hash, access_role, active
                FROM auth_users
                WHERE user_id = ? AND company_id = ?
                """, usuarioId("U1"), empresaId());
        assertThat(cadastro.get("email_normalized")).isEqualTo(email("usuario"));
        assertThat(cadastro.get("access_role")).isEqualTo("COLLABORATOR");
        assertThat(cadastro.get("active")).isEqualTo(true);
        assertThat((String) cadastro.get("password_hash"))
                .startsWith("$2").doesNotContain(SENHA_USUARIO);
    }

    @Test
    @DisplayName("Dado um e-mail já cadastrado, quando outro cadastro o reutiliza, então retorna 409 e faz rollback")
    void rejeitaEmailDuplicadoSemCriarRegistroAdicional() throws Exception {
        assertThat(enviarCadastro(
                usuarioPayload(usuarioId("U1"), email("duplicado")), tokenAdmin
        ).statusCode()).isEqualTo(201);

        var resposta = enviarCadastro(
                usuarioPayload(usuarioId("U2"), email("duplicado").toUpperCase(Locale.ROOT)), tokenAdmin
        );

        assertThat(resposta.statusCode()).isEqualTo(409);
        assertThat(json.readTree(resposta.body()).get("codigo").asString()).isEqualTo("USUARIO_DUPLICADO");
        assertThat(contarColaborador(usuarioId("U1"))).isOne();
        assertThat(contarUsuario(usuarioId("U1"))).isOne();
        assertThat(contarColaborador(usuarioId("U2"))).isZero();
        assertThat(contarUsuario(usuarioId("U2"))).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_users WHERE email_normalized = ?",
                Integer.class, email("duplicado")
        )).isOne();
    }

    @Test
    @DisplayName("Dado um cadastro sem perfil, quando enviado, então retorna 400 e não persiste o usuário")
    void rejeitaPerfilNaoSelecionadoSemPersistir() throws Exception {
        var payload = usuarioPayload(usuarioId("U1"), email("sem-perfil"));
        payload.remove("perfil");

        var resposta = enviarCadastro(payload, tokenAdmin);

        assertThat(resposta.statusCode()).isEqualTo(400);
        var problema = json.readTree(resposta.body());
        assertThat(problema.get("codigo").asString()).isEqualTo("REQUISICAO_INVALIDA");
        assertThat(problema.get("erros")).anySatisfy(erro ->
                assertThat(erro.get("campo").asString()).isEqualTo("perfil")
        );
        assertThat(contarColaborador(usuarioId("U1"))).isZero();
        assertThat(contarUsuario(usuarioId("U1"))).isZero();
    }

    @Test
    @DisplayName("Dado um COLLABORATOR, quando tenta cadastrar outro usuário, então retorna 403 e não persiste")
    void negaCadastroParaPerfilSemPermissaoSemPersistir() throws Exception {
        assertThat(enviarCadastro(
                usuarioPayload(usuarioId("AUTOR"), email("autor")), tokenAdmin
        ).statusCode()).isEqualTo(201);
        var tokenSemPermissao = autenticar(email("autor"), SENHA_USUARIO);
        var totalColaboradoresAntes = contarRegistrosDaEmpresa("employees");
        var totalUsuariosAntes = contarRegistrosDaEmpresa("auth_users");

        var resposta = enviarCadastro(
                usuarioPayload(usuarioId("NEGADO"), email("negado")), tokenSemPermissao
        );

        assertThat(resposta.statusCode()).isEqualTo(403);
        assertThat(contarRegistrosDaEmpresa("employees")).isEqualTo(totalColaboradoresAntes);
        assertThat(contarRegistrosDaEmpresa("auth_users")).isEqualTo(totalUsuariosAntes);
        assertThat(contarColaborador(usuarioId("NEGADO"))).isZero();
        assertThat(contarUsuario(usuarioId("NEGADO"))).isZero();
    }

    private String autenticar(String email, String senha) throws Exception {
        var payload = json.createObjectNode().put("email", email).put("password", senha);
        var resposta = enviar("/api/login", payload, null);
        assertThat(resposta.statusCode())
                .withFailMessage("Falha ao autenticar usuário de teste: %s", resposta.body())
                .isEqualTo(200);
        return json.readTree(resposta.body()).get("accessToken").asString();
    }

    private HttpResponse<String> enviarCadastro(ObjectNode payload, String token) throws Exception {
        return enviar("/api/v1/empresas/" + empresaId() + "/usuarios", payload, token);
    }

    private HttpResponse<String> enviar(String caminho, ObjectNode payload, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(builder.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private ObjectNode usuarioPayload(String id, String email) {
        return json.createObjectNode()
                .put("id", id)
                .put("departamentoId", departamentoId())
                .put("cargoId", cargoId())
                .put("senioridade", "Pleno")
                .put("dataContratacao", "2026-09-01")
                .put("centroCusto", "CC-ENG")
                .put("nomeCompleto", "Pessoa de Teste")
                .put("email", email)
                .put("senha", SENHA_USUARIO)
                .put("perfil", "COLLABORATOR")
                .put("ativo", true);
    }

    private int contarColaborador(String id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE company_id = ? AND employee_id = ?",
                Integer.class, empresaId(), id
        );
    }

    private int contarUsuario(String id) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_users WHERE company_id = ? AND user_id = ?",
                Integer.class, empresaId(), id
        );
    }

    private int contarRegistrosDaEmpresa(String tabela) {
        if (!"employees".equals(tabela) && !"auth_users".equals(tabela)) {
            throw new IllegalArgumentException("Tabela não permitida no teste");
        }
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + tabela + " WHERE company_id = ?", Integer.class, empresaId()
        );
    }

    private String empresaId() {
        return prefixo + "-C";
    }

    private String departamentoId() {
        return prefixo + "-D";
    }

    private String cargoId() {
        return prefixo + "-R";
    }

    private String usuarioId(String sufixo) {
        return prefixo + "-" + sufixo;
    }

    private String email(String identificador) {
        return identificador + "." + prefixo.toLowerCase(Locale.ROOT) + "@example.com";
    }
}
