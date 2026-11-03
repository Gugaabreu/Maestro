package espm.qsoftaigovernance.organizacao;

import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase;
import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase;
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
        "spring.datasource.url=jdbc:h2:mem:qsoft_departments_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "auth.bootstrap-admin.email=admin.departments@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class DepartamentosAdminPersistenceTests {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdministrarDepartamentosUseCase departamentos;
    @Autowired private AdministrarUsuarioUseCase usuarios;
    @Autowired private GerenciarGerenteUseCase gerentes;

    private String sufixo;

    @BeforeEach
    void preparar() {
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO companies (company_id, company_name, industry, company_size, employee_count) VALUES (?, ?, ?, ?, ?)",
                empresaId(), "Empresa Departamentos", "Tecnologia", "Média", 1);
        jdbc.update("""
                INSERT INTO job_roles (
                    job_role_id, company_id, job_role_name, job_role_name_normalized
                ) VALUES (?, ?, ?, ?)
                """, cargoId(), empresaId(), "Gerente de Engenharia", "gerente de engenharia");
    }

    @AfterEach
    void limpar() {
        jdbc.update("UPDATE departments SET manager_user_id = NULL WHERE department_id = ?", departamentoId());
        jdbc.update("DELETE FROM department_primary_managers WHERE manager_id = ?", gerenteId());
        jdbc.update("DELETE FROM department_managers WHERE manager_id = ?", gerenteId());
        jdbc.update("DELETE FROM auth_users WHERE user_id = ?", gerenteId());
        jdbc.update("DELETE FROM employees WHERE employee_id = ?", gerenteId());
        jdbc.update("DELETE FROM job_roles WHERE job_role_id = ?", cargoId());
        jdbc.update("DELETE FROM departments WHERE department_id = ?", departamentoId());
        jdbc.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    void cadastraDefineGerenteListaDetalhaEDesativaDepartamento() {
        var criado = departamentos.cadastrar(new AdministrarDepartamentosUseCase.SalvarDepartamento(
                departamentoId(), empresaId(), "Engenharia", null, true
        ));
        assertThat(criado.gerenteId()).isNull();
        assertThat(criado.ativo()).isTrue();

        usuarios.cadastrar(new AdministrarUsuarioUseCase.CadastrarUsuario(
                gerenteId(), empresaId(), departamentoId(), cargoId(), "Sênior", LocalDate.of(2024, 3, 1),
                "CC-ENG", "Gerente Principal", emailGerente(), "senha-temporaria-segura", PapelAcesso.COLLABORATOR, true
        ));
        gerentes.promover(
                empresaId(), new GerenciarGerenteUseCase.PromoverGerente(gerenteId(), true)
        );
        jdbc.update("UPDATE job_roles SET job_role_name = ?, job_role_name_normalized = ? WHERE job_role_id = ?",
                "Gerente de Dados", "gerente de dados", cargoId());

        var atualizado = departamentos.atualizar(
                empresaId(), departamentoId(), new AdministrarDepartamentosUseCase.SalvarDepartamento(
                        departamentoId(), empresaId(), "Engenharia e Dados", gerenteId(), true
                )
        );
        assertThat(atualizado.gerenteId()).isEqualTo(gerenteId());
        assertThat(atualizado.gerenteNome()).isEqualTo("Gerente Principal");
        assertThat(atualizado.colaboradoresAtivos()).isOne();

        var pagina = departamentos.listar(new AdministrarDepartamentosUseCase.Filtro(
                "dados", List.of(empresaId()), List.of(gerenteId()), true,
                0, 20, "gerente", true
        ));
        assertThat(pagina.itens()).singleElement()
                .extracting(AdministrarDepartamentosUseCase.DepartamentoResumo::id)
                .isEqualTo(departamentoId());

        var detalhe = departamentos.consultar(empresaId(), departamentoId());
        assertThat(detalhe.membros()).singleElement().satisfies(membro -> {
            assertThat(membro.id()).isEqualTo(gerenteId());
            assertThat(membro.nome()).isEqualTo("Gerente Principal");
            assertThat(membro.cargo()).isEqualTo("Gerente de Dados");
        });

        departamentos.alterarStatus(empresaId(), departamentoId(), false);
        assertThat(departamentos.consultar(empresaId(), departamentoId()).departamento().ativo()).isFalse();
    }

    private String empresaId() { return "EMP-" + sufixo; }
    private String departamentoId() { return "DEP-" + sufixo; }
    private String cargoId() { return "CAR-" + sufixo; }
    private String gerenteId() { return "GER-" + sufixo; }
    private String emailGerente() { return "gerente." + sufixo + "@example.com"; }
}
