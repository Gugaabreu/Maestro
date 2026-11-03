package espm.qsoftaigovernance.organizacao;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui329_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui329@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class CadastroOrganizacionalIntegridadeTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String EMAIL_ADMIN = "admin.sui329@example.com";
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
        prefixo = "SUI329-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    @AfterEach
    void removerDadosDoTeste() {
        jdbcTemplate.update(
                "DELETE FROM authentication_login_events "
                        + "WHERE company_id LIKE ? OR user_id LIKE ? OR email_normalized LIKE ? "
                        + "OR email_normalized = ?",
                prefixo + "%", prefixo + "%", prefixo.toLowerCase(Locale.ROOT) + "%", EMAIL_ADMIN
        );
        jdbcTemplate.update(
                "DELETE FROM refresh_tokens WHERE user_id LIKE ? OR user_id IN "
                        + "(SELECT user_id FROM auth_users WHERE email_normalized = ?)",
                prefixo + "%", EMAIL_ADMIN
        );
        jdbcTemplate.update("DELETE FROM auth_users WHERE user_id LIKE ?", prefixo + "%");
        jdbcTemplate.update("DELETE FROM employees WHERE employee_id LIKE ?", prefixo + "%");
        jdbcTemplate.update("DELETE FROM job_roles WHERE job_role_id LIKE ?", prefixo + "%");
        jdbcTemplate.update("DELETE FROM departments WHERE department_id LIKE ?", prefixo + "%");
        jdbcTemplate.update("DELETE FROM companies WHERE company_id LIKE ?", prefixo + "%");
    }

    @Test
    void persisteCadastroValidoComTodosOsVinculosOrganizacionais() throws Exception {
        var tokenAdmin = autenticarAdmin();
        prepararEstrutura(tokenAdmin, empresaId(1), departamentoId(1), cargoId(1));

        var usuario = corpo(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(1), departamentoId(1), cargoId(1), emailUsuario(1)),
                tokenAdmin
        ), 201);

        assertThat(usuario.get("id").asString()).isEqualTo(usuarioId(1));
        assertThat(usuario.get("email").asString()).isEqualTo(emailUsuario(1));
        assertThat(usuario.at("/empresa/id").asString()).isEqualTo(empresaId(1));
        assertThat(usuario.at("/departamento/id").asString()).isEqualTo(departamentoId(1));
        assertThat(usuario.at("/cargo/id").asString()).isEqualTo(cargoId(1));
        assertThat(usuario.get("perfil").asString()).isEqualTo("COLLABORATOR");

        assertThat(contar(
                "SELECT COUNT(*) FROM employees WHERE employee_id = ? AND company_id = ? "
                        + "AND department_id = ? AND job_role_id = ?",
                usuarioId(1), empresaId(1), departamentoId(1), cargoId(1)
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM auth_users WHERE user_id = ? AND company_id = ? AND email_normalized = ?",
                usuarioId(1), empresaId(1), emailUsuario(1)
        )).isOne();
    }

    @Test
    void rejeitaEmpresaDepartamentoECargoInexistentesSemPersistenciaParcial() throws Exception {
        var tokenAdmin = autenticarAdmin();

        validarReferenciaInexistente(enviar(
                "POST",
                caminhoUsuarios(empresaId(9)),
                usuarioPayload(usuarioId(1), departamentoId(9), cargoId(9), emailUsuario(1)),
                tokenAdmin
        ));

        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa de integridade");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "Engenharia");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "Pessoa Desenvolvedora");
        cadastrarEmpresa(tokenAdmin, empresaId(2), "Outra empresa");
        cadastrarDepartamento(tokenAdmin, empresaId(2), departamentoId(2), "Financeiro");
        cadastrarCargo(tokenAdmin, empresaId(2), cargoId(2), "Pessoa Analista");

        validarReferenciaInexistente(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(2), departamentoId(9), cargoId(1), emailUsuario(2)),
                tokenAdmin
        ));
        validarReferenciaInexistente(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(3), departamentoId(1), cargoId(9), emailUsuario(3)),
                tokenAdmin
        ));
        validarReferenciaInexistente(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(4), departamentoId(2), cargoId(1), emailUsuario(4)),
                tokenAdmin
        ));
        validarReferenciaInexistente(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(5), departamentoId(1), cargoId(2), emailUsuario(5)),
                tokenAdmin
        ));

        assertThat(contar(
                "SELECT COUNT(*) FROM employees WHERE employee_id IN (?, ?, ?, ?, ?)",
                usuarioId(1), usuarioId(2), usuarioId(3), usuarioId(4), usuarioId(5)
        )).isZero();
        assertThat(contar(
                "SELECT COUNT(*) FROM auth_users WHERE user_id IN (?, ?, ?, ?, ?)",
                usuarioId(1), usuarioId(2), usuarioId(3), usuarioId(4), usuarioId(5)
        )).isZero();
    }

    @Test
    void rejeitaEmailDuplicadoEReverteCriacaoDoColaborador() throws Exception {
        var tokenAdmin = autenticarAdmin();
        prepararEstrutura(tokenAdmin, empresaId(1), departamentoId(1), cargoId(1));

        corpo(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(1), departamentoId(1), cargoId(1), emailUsuario(1).toUpperCase(Locale.ROOT)),
                tokenAdmin
        ), 201);

        validarConflito(enviar(
                "POST",
                caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(2), departamentoId(1), cargoId(1), emailUsuario(1)),
                tokenAdmin
        ), "USUARIO_DUPLICADO");

        assertThat(contar("SELECT COUNT(*) FROM employees WHERE employee_id = ?", usuarioId(2))).isZero();
        assertThat(contar("SELECT COUNT(*) FROM auth_users WHERE user_id = ?", usuarioId(2))).isZero();
        assertThat(contar(
                "SELECT COUNT(*) FROM auth_users WHERE email_normalized = ?", emailUsuario(1)
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM employees WHERE company_id = ?", empresaId(1)
        )).isOne();
    }

    @Test
    void aplicaUnicidadeDeNomesDentroDaEmpresaEPermiteMesmoNomeEmOutraEmpresa() throws Exception {
        var tokenAdmin = autenticarAdmin();
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa um");
        cadastrarEmpresa(tokenAdmin, empresaId(2), "Empresa dois");

        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "Engenharia");
        validarConflito(enviar(
                "POST",
                caminhoEmpresa(empresaId(1)) + "/departamentos",
                recursoNomePayload(departamentoId(2), "engenharia"),
                tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        cadastrarDepartamento(tokenAdmin, empresaId(2), departamentoId(3), "ENGENHARIA");

        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "Pessoa Desenvolvedora");
        validarConflito(enviar(
                "POST",
                caminhoEmpresa(empresaId(1)) + "/cargos",
                recursoNomePayload(cargoId(2), "PESSOA DESENVOLVEDORA"),
                tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        cadastrarCargo(tokenAdmin, empresaId(2), cargoId(3), "pessoa desenvolvedora");

        assertThat(contar(
                "SELECT COUNT(*) FROM departments WHERE company_id = ? AND department_name = ?",
                empresaId(1), "Engenharia"
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM departments WHERE company_id = ? AND department_name_normalized = ?",
                empresaId(2), "engenharia"
        )).isOne();
        assertThat(contar("SELECT COUNT(*) FROM departments WHERE department_id = ?", departamentoId(2))).isZero();

        assertThat(contar(
                "SELECT COUNT(*) FROM job_roles WHERE company_id = ? AND job_role_name = ?",
                empresaId(1), "Pessoa Desenvolvedora"
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM job_roles WHERE company_id = ? AND job_role_name_normalized = ?",
                empresaId(2), "pessoa desenvolvedora"
        )).isOne();
        assertThat(contar("SELECT COUNT(*) FROM job_roles WHERE job_role_id = ?", cargoId(2))).isZero();
    }

    @Test
    void rejeitaAtualizacaoParaNomeDuplicadoSemModificarRegistros() throws Exception {
        var tokenAdmin = autenticarAdmin();
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa de atualizacao");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "Engenharia");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(2), "Qualidade");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "Pessoa Desenvolvedora");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(2), "Pessoa QA");

        corpo(enviar(
                "POST", caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(1), departamentoId(2), cargoId(2), emailUsuario(1)), tokenAdmin
        ), 201);

        validarConflito(enviar(
                "PUT", caminhoEmpresa(empresaId(1)) + "/departamentos/" + departamentoId(2),
                nomePayload("engenharia"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        validarConflito(enviar(
                "PUT", caminhoEmpresa(empresaId(1)) + "/cargos/" + cargoId(2),
                nomePayload("PESSOA DESENVOLVEDORA"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");

        assertThat(contar(
                "SELECT COUNT(*) FROM departments WHERE department_id = ? "
                        + "AND department_name = ? AND department_name_normalized = ?",
                departamentoId(2), "Qualidade", "qualidade"
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM job_roles WHERE job_role_id = ? "
                        + "AND job_role_name = ? AND job_role_name_normalized = ?",
                cargoId(2), "Pessoa QA", "pessoa qa"
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM employees e JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id WHERE e.employee_id = ? AND j.job_role_name = ?",
                usuarioId(1), "Pessoa QA"
        )).isOne();
    }

    @Test
    void rejeitaIdsGlobaisReutilizadosEmOutraEmpresa() throws Exception {
        var tokenAdmin = autenticarAdmin();
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa um");
        cadastrarEmpresa(tokenAdmin, empresaId(2), "Empresa dois");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "Engenharia");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "Pessoa Desenvolvedora");
        cadastrarDepartamento(tokenAdmin, empresaId(2), departamentoId(2), "Qualidade");
        cadastrarCargo(tokenAdmin, empresaId(2), cargoId(2), "Pessoa QA");
        corpo(enviar(
                "POST", caminhoUsuarios(empresaId(1)),
                usuarioPayload(usuarioId(1), departamentoId(1), cargoId(1), emailUsuario(1)), tokenAdmin
        ), 201);

        validarConflito(enviar(
                "POST", caminhoEmpresa(empresaId(2)) + "/departamentos",
                recursoNomePayload(departamentoId(1), "Outro departamento"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        validarConflito(enviar(
                "POST", caminhoEmpresa(empresaId(2)) + "/cargos",
                recursoNomePayload(cargoId(1), "Outro cargo"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        validarConflito(enviar(
                "POST", caminhoUsuarios(empresaId(2)),
                usuarioPayload(usuarioId(1), departamentoId(2), cargoId(2), emailUsuario(2)), tokenAdmin
        ), "USUARIO_DUPLICADO");

        assertThat(contar(
                "SELECT COUNT(*) FROM departments WHERE department_id = ? AND company_id = ?",
                departamentoId(1), empresaId(1)
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM job_roles WHERE job_role_id = ? AND company_id = ?",
                cargoId(1), empresaId(1)
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM employees WHERE employee_id = ? AND company_id = ?",
                usuarioId(1), empresaId(1)
        )).isOne();
        assertThat(contar("SELECT COUNT(*) FROM employees WHERE company_id = ?", empresaId(2))).isZero();
        assertThat(contar("SELECT COUNT(*) FROM auth_users WHERE company_id = ?", empresaId(2))).isZero();
    }

    @Test
    void bancoRejeitaNomesNormalizadosIncorretosEDuplicadosPorSqlDireto() throws Exception {
        var tokenAdmin = autenticarAdmin();
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa com carga SQL");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO departments (department_id, company_id, department_name, "
                        + "department_name_normalized) VALUES (?, ?, ?, ?)",
                departamentoId(1), empresaId(1), "Engenharia", "valor-incorreto"
        )).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO job_roles (job_role_id, company_id, job_role_name, "
                        + "job_role_name_normalized) VALUES (?, ?, ?, ?)",
                cargoId(1), empresaId(1), "Pessoa QA", "valor-incorreto"
        )).isInstanceOf(DataIntegrityViolationException.class);

        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "Engenharia");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "Pessoa QA");
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO departments (department_id, company_id, department_name, "
                        + "department_name_normalized) VALUES (?, ?, ?, ?)",
                departamentoId(2), empresaId(1), "engenharia", "engenharia"
        )).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO job_roles (job_role_id, company_id, job_role_name, "
                        + "job_role_name_normalized) VALUES (?, ?, ?, ?)",
                cargoId(2), empresaId(1), "PESSOA QA", "pessoa qa"
        )).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(contar("SELECT COUNT(*) FROM departments WHERE company_id = ?", empresaId(1))).isOne();
        assertThat(contar("SELECT COUNT(*) FROM job_roles WHERE company_id = ?", empresaId(1))).isOne();
    }

    @Test
    void aceitaNomeValidoMesmoQuandoMinusculasExpandemOComprimento() throws Exception {
        var tokenAdmin = autenticarAdmin();
        var nome = "\u0130".repeat(150);
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa Unicode");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), nome);
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), nome);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT department_name_normalized FROM departments WHERE department_id = ?",
                String.class, departamentoId(1)
        )).isEqualTo(nome.toLowerCase(Locale.ROOT)).hasSize(300);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT job_role_name_normalized FROM job_roles WHERE job_role_id = ?",
                String.class, cargoId(1)
        )).isEqualTo(nome.toLowerCase(Locale.ROOT)).hasSize(300);
    }

    @Test
    void rejeitaDuplicidadeMesmoComEspacoUnicodeNasBordas() throws Exception {
        var tokenAdmin = autenticarAdmin();
        cadastrarEmpresa(tokenAdmin, empresaId(1), "Empresa Unicode");
        cadastrarDepartamento(tokenAdmin, empresaId(1), departamentoId(1), "\u2002Engenharia\u2002");
        cadastrarCargo(tokenAdmin, empresaId(1), cargoId(1), "\u2002Pessoa QA\u2002");

        validarConflito(enviar(
                "POST", caminhoEmpresa(empresaId(1)) + "/departamentos",
                recursoNomePayload(departamentoId(2), "engenharia"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");
        validarConflito(enviar(
                "POST", caminhoEmpresa(empresaId(1)) + "/cargos",
                recursoNomePayload(cargoId(2), "PESSOA QA"), tokenAdmin
        ), "CONFLITO_ORGANIZACIONAL");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO departments (department_id, company_id, department_name, "
                        + "department_name_normalized) VALUES (?, ?, ?, ?)",
                departamentoId(2), empresaId(1), "\u2002engenharia", "engenharia"
        )).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO job_roles (job_role_id, company_id, job_role_name, "
                        + "job_role_name_normalized) VALUES (?, ?, ?, ?)",
                cargoId(2), empresaId(1), "\u2002PESSOA QA", "pessoa qa"
        )).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(contar(
                "SELECT COUNT(*) FROM departments WHERE company_id = ? "
                        + "AND department_name = ? AND department_name_normalized = ?",
                empresaId(1), "Engenharia", "engenharia"
        )).isOne();
        assertThat(contar(
                "SELECT COUNT(*) FROM job_roles WHERE company_id = ? "
                        + "AND job_role_name = ? AND job_role_name_normalized = ?",
                empresaId(1), "Pessoa QA", "pessoa qa"
        )).isOne();
    }

    @Test
    void possuiConstraintsNomeadasParaAsRegrasDeUnicidade() {
        validarConstraint(
                "uk_departments_tenant_id", "departments", "company_id", "department_id"
        );
        validarConstraint(
                "uk_departments_company_name", "departments", "company_id", "department_name"
        );
        validarConstraint(
                "uk_departments_company_name_normalized",
                "departments", "company_id", "department_name_normalized"
        );
        validarConstraint(
                "uk_employees_tenant_id", "employees", "company_id", "employee_id"
        );
        validarConstraint(
                "uk_job_roles_tenant_id", "job_roles", "company_id", "job_role_id"
        );
        validarConstraint(
                "uk_job_roles_company_name", "job_roles", "company_id", "job_role_name"
        );
        validarConstraint(
                "uk_job_roles_company_name_normalized",
                "job_roles", "company_id", "job_role_name_normalized"
        );
        validarConstraint(
                "uk_auth_users_email", "auth_users", "email_normalized"
        );
        validarCheck("ck_departments_name_normalized", "departments");
        validarCheck("ck_job_roles_name_normalized", "job_roles");
    }

    private void prepararEstrutura(String token, String empresaId, String departamentoId, String cargoId)
            throws Exception {
        cadastrarEmpresa(token, empresaId, "Empresa de integridade");
        cadastrarDepartamento(token, empresaId, departamentoId, "Engenharia");
        cadastrarCargo(token, empresaId, cargoId, "Pessoa Desenvolvedora");
    }

    private void cadastrarEmpresa(String token, String empresaId, String nome) throws Exception {
        corpo(enviar("POST", "/api/v1/empresas", empresaPayload(empresaId, nome), token), 201);
    }

    private void cadastrarDepartamento(String token, String empresaId, String departamentoId, String nome)
            throws Exception {
        corpo(enviar(
                "POST", caminhoEmpresa(empresaId) + "/departamentos",
                recursoNomePayload(departamentoId, nome), token
        ), 201);
    }

    private void cadastrarCargo(String token, String empresaId, String cargoId, String nome) throws Exception {
        corpo(enviar(
                "POST", caminhoEmpresa(empresaId) + "/cargos",
                recursoNomePayload(cargoId, nome), token
        ), 201);
    }

    private String autenticarAdmin() throws Exception {
        var payload = json.createObjectNode().put("email", EMAIL_ADMIN).put("password", SENHA_ADMIN);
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
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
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

    private void validarReferenciaInexistente(HttpResponse<String> resposta) {
        var problema = corpo(resposta, 404);
        assertThat(problema.get("codigo").asString()).isEqualTo("REFERENCIA_NAO_ENCONTRADA");
    }

    private void validarConflito(HttpResponse<String> resposta, String codigoEsperado) {
        var problema = corpo(resposta, 409);
        assertThat(problema.get("codigo").asString()).isEqualTo(codigoEsperado);
    }

    private int contar(String sql, Object... parametros) {
        return jdbcTemplate.queryForObject(sql, Integer.class, parametros);
    }

    private void validarConstraint(String nome, String tabela, String... colunas) {
        assertThat(contar(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE LOWER(constraint_name) = ? AND LOWER(table_name) = ? "
                        + "AND constraint_type = 'UNIQUE'",
                nome, tabela
        )).as("constraint %s na tabela %s", nome, tabela).isOne();

        var colunasEncontradas = jdbcTemplate.query(
                "SELECT LOWER(column_name) FROM information_schema.key_column_usage "
                        + "WHERE LOWER(constraint_name) = ? AND LOWER(table_name) = ? "
                        + "ORDER BY ordinal_position",
                (resultado, linha) -> resultado.getString(1),
                nome,
                tabela
        );
        assertThat(colunasEncontradas).containsExactly(colunas);
    }

    private void validarCheck(String nome, String tabela) {
        assertThat(contar(
                "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE LOWER(constraint_name) = ? AND LOWER(table_name) = ? "
                        + "AND constraint_type = 'CHECK'",
                nome, tabela
        )).as("check %s na tabela %s", nome, tabela).isOne();
    }

    private ObjectNode empresaPayload(String empresaId, String nome) {
        return json.createObjectNode()
                .put("id", empresaId)
                .put("nome", nome)
                .put("setor", "Tecnologia")
                .put("porte", "Média")
                .put("quantidadeColaboradores", 100);
    }

    private ObjectNode recursoNomePayload(String id, String nome) {
        return json.createObjectNode().put("id", id).put("nome", nome);
    }

    private ObjectNode nomePayload(String nome) {
        return json.createObjectNode().put("nome", nome);
    }

    private ObjectNode usuarioPayload(
            String usuarioId,
            String departamentoId,
            String cargoId,
            String email
    ) {
        return json.createObjectNode()
                .put("id", usuarioId)
                .put("departamentoId", departamentoId)
                .put("cargoId", cargoId)
                .put("senioridade", "Pleno")
                .put("dataContratacao", "2026-09-01")
                .put("centroCusto", "CC-ENG")
                .put("email", email)
                .put("senha", SENHA_USUARIO)
                .put("perfil", "COLLABORATOR")
                .put("ativo", true);
    }

    private String caminhoEmpresa(String empresaId) {
        return "/api/v1/empresas/" + empresaId;
    }

    private String caminhoUsuarios(String empresaId) {
        return caminhoEmpresa(empresaId) + "/usuarios";
    }

    private String empresaId(int indice) {
        return prefixo + "-C" + indice;
    }

    private String departamentoId(int indice) {
        return prefixo + "-D" + indice;
    }

    private String cargoId(int indice) {
        return prefixo + "-R" + indice;
    }

    private String usuarioId(int indice) {
        return prefixo + "-U" + indice;
    }

    private String emailUsuario(int indice) {
        return prefixo.toLowerCase(Locale.ROOT) + ".u" + indice + "@example.com";
    }
}
