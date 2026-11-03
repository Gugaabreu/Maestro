package espm.qsoftaigovernance.identidade;

import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_people_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "auth.bootstrap-admin.email=admin.people@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class PessoasAdminPersistenceTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdministrarUsuarioUseCase usuarios;

    @Autowired
    private ConsultarPessoasAdminUseCase pessoas;

    private String sufixo;

    @BeforeEach
    void preparar() {
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO companies (company_id, company_name, industry, company_size, employee_count) VALUES (?, ?, ?, ?, ?)",
                empresaId(), "Empresa Pessoas", "Tecnologia", "Média", 1);
        jdbc.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES (?, ?, ?, ?)
                """, departamentoId(), empresaId(), "Engenharia", "engenharia");
        jdbc.update("""
                INSERT INTO job_roles (
                    job_role_id, company_id, job_role_name, job_role_name_normalized
                ) VALUES (?, ?, ?, ?)
                """, cargoId(), empresaId(), "Desenvolvedora Backend", "desenvolvedora backend");
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM auth_users WHERE user_id = ?", usuarioId());
        jdbc.update("DELETE FROM employees WHERE employee_id = ?", usuarioId());
        jdbc.update("DELETE FROM job_roles WHERE job_role_id = ?", cargoId());
        jdbc.update("DELETE FROM departments WHERE department_id = ?", departamentoId());
        jdbc.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    void criaListaFiltraEAdministraPessoaComDadosPersistidos() {
        usuarios.cadastrar(new AdministrarUsuarioUseCase.CadastrarUsuario(
                usuarioId(), empresaId(), departamentoId(), cargoId(), "Pleno", LocalDate.of(2025, 2, 3),
                "CC-ENG", "Ana Souza", email(), "senha-temporaria-segura", PapelAcesso.TENANT_ADMIN, true
        ));
        jdbc.update("UPDATE job_roles SET job_role_name = ?, job_role_name_normalized = ? WHERE job_role_id = ?",
                "Desenvolvedora Atualizada", "desenvolvedora atualizada", cargoId());

        var resultado = pessoas.listar(new ConsultarPessoasAdminUseCase.Filtro(
                "ana", List.of(PapelAcesso.TENANT_ADMIN), List.of(departamentoId()), List.of(cargoId()),
                true, 0, 20, "nome", true
        ));

        assertThat(resultado.total()).isOne();
        assertThat(resultado.itens()).singleElement().satisfies(pessoa -> {
            assertThat(pessoa.nomeCompleto()).isEqualTo("Ana Souza");
            assertThat(pessoa.email()).isEqualTo(email());
            assertThat(pessoa.empresaNome()).isEqualTo("Empresa Pessoas");
            assertThat(pessoa.departamentoNome()).isEqualTo("Engenharia");
            assertThat(pessoa.cargoNome()).isEqualTo("Desenvolvedora Atualizada");
            assertThat(pessoa.perfil()).isEqualTo(PapelAcesso.TENANT_ADMIN);
            assertThat(pessoa.ativo()).isTrue();
        });
        assertThat(pessoas.catalogos().empresas()).extracting(ConsultarPessoasAdminUseCase.Opcao::id)
                .contains(empresaId());

        var hashAnterior = jdbc.queryForObject(
                "SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId()
        );
        usuarios.alterarStatus(empresaId(), usuarioId(), false);
        usuarios.redefinirSenha(empresaId(), usuarioId(), "outra-senha-temporaria");

        assertThat(pessoas.listar(new ConsultarPessoasAdminUseCase.Filtro(
                null, List.of(), List.of(), List.of(), false, 0, 20, "status", true
        )).itens()).extracting(ConsultarPessoasAdminUseCase.PessoaResumo::id).contains(usuarioId());
        assertThat(jdbc.queryForObject(
                "SELECT active FROM employees WHERE employee_id = ?", Boolean.class, usuarioId()
        )).isFalse();
        assertThat(jdbc.queryForObject(
                "SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId()
        )).isNotEqualTo(hashAnterior).startsWith("$2");
    }

    @Test
    void entradaLegadaEhNormalizadaEContinuaVisivelComoColaborador() {
        var cadastrado = usuarios.cadastrar(new AdministrarUsuarioUseCase.CadastrarUsuario(
                usuarioId(), empresaId(), departamentoId(), cargoId(), "Júnior", LocalDate.of(2025, 6, 10),
                "CC-ENG", "Usuário Legado", email(), "senha-temporaria-segura", PapelAcesso.TENANT_USER, true
        ));
        assertThat(cadastrado.perfil()).isEqualTo(PapelAcesso.COLLABORATOR);
        assertThat(jdbc.queryForObject(
                "SELECT access_role FROM auth_users WHERE user_id = ?", String.class, usuarioId()
        )).isEqualTo("COLLABORATOR");

        // Simula uma conta persistida por uma instância antiga durante uma implantação gradual.
        jdbc.update("UPDATE auth_users SET access_role = 'TENANT_USER' WHERE user_id = ?", usuarioId());

        var resultado = pessoas.listar(new ConsultarPessoasAdminUseCase.Filtro(
                null, List.of(PapelAcesso.COLLABORATOR), List.of(), List.of(), null,
                0, 20, "nome", true
        ));

        assertThat(resultado.itens())
                .extracting(ConsultarPessoasAdminUseCase.PessoaResumo::id)
                .contains(usuarioId());
    }

    private String empresaId() { return "EMP-" + sufixo; }
    private String departamentoId() { return "DEP-" + sufixo; }
    private String cargoId() { return "CAR-" + sufixo; }
    private String usuarioId() { return "USR-" + sufixo; }
    private String email() { return "ana." + sufixo + "@example.com"; }
}
