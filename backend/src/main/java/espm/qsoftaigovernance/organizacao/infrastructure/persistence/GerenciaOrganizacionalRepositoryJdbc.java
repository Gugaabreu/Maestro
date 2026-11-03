package espm.qsoftaigovernance.organizacao.infrastructure.persistence;

import espm.qsoftaigovernance.organizacao.application.ConflitoOrganizacionalException;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Colaborador;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase.Gerente;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase.PaginaColaboradores;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase.PaginaGerentes;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import espm.qsoftaigovernance.organizacao.application.spi.GerenciaOrganizacionalRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

@Repository
public class GerenciaOrganizacionalRepositoryJdbc implements GerenciaOrganizacionalRepository {

    private static final String DETALHE_BASE = """
            SELECT empresa.company_id, empresa.company_name, empresa.industry, empresa.company_size,
                   empresa.employee_count, departamento.department_id, departamento.department_name,
                   funcionario.employee_id, funcionario.job_role_id,
                   funcionario.seniority, funcionario.hire_date, funcionario.cost_center, funcionario.active,
                   cargo.job_role_name AS referenced_job_role_name,
                   CASE WHEN principal.manager_id IS NULL THEN FALSE ELSE TRUE END AS primary_manager
            FROM employees funcionario
            JOIN companies empresa ON empresa.company_id = funcionario.company_id
            JOIN departments departamento
              ON departamento.company_id = funcionario.company_id
             AND departamento.department_id = funcionario.department_id
            LEFT JOIN job_roles cargo
              ON cargo.company_id = funcionario.company_id
             AND cargo.job_role_id = funcionario.job_role_id
            LEFT JOIN department_primary_managers principal
              ON principal.company_id = funcionario.company_id
             AND principal.department_id = funcionario.department_id
             AND principal.manager_id = funcionario.employee_id
            """;

    private final JdbcTemplate jdbc;

    public GerenciaOrganizacionalRepositoryJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Gerente promover(String empresaId, String funcionarioId, boolean principal) {
        var funcionario = consultarFuncionarioNaEmpresa(empresaId, funcionarioId)
                .orElseThrow(() -> new RecursoOrganizacionalNaoEncontradoException("Funcionário"));
        if (!funcionario.ativo()) {
            throw new ConflitoOrganizacionalException();
        }
        try {
            jdbc.update("""
                    INSERT INTO department_managers (manager_id, company_id, department_id)
                    VALUES (?, ?, ?)
                    """, funcionarioId, empresaId, funcionario.departamento().id());
            definirPrincipal(empresaId, funcionario.departamento().id(), funcionarioId, principal);
            return consultar(empresaId, funcionarioId).orElseThrow();
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitoOrganizacionalException(exception);
        }
    }

    @Override
    public Gerente atualizar(String empresaId, String gerenteId, String departamentoId, boolean principal) {
        consultar(empresaId, gerenteId)
                .orElseThrow(() -> new RecursoOrganizacionalNaoEncontradoException("Gerente"));
        if (!departamentoExiste(empresaId, departamentoId)) {
            throw new RecursoOrganizacionalNaoEncontradoException("Departamento");
        }
        try {
            jdbc.update("DELETE FROM department_primary_managers WHERE manager_id = ?", gerenteId);
            var funcionariosAlterados = jdbc.update("""
                    UPDATE employees SET department_id = ?
                    WHERE company_id = ? AND employee_id = ? AND active = TRUE
                    """, departamentoId, empresaId, gerenteId);
            var gerentesAlterados = jdbc.update("""
                    UPDATE department_managers SET department_id = ?
                    WHERE company_id = ? AND manager_id = ?
                    """, departamentoId, empresaId, gerenteId);
            if (funcionariosAlterados != 1 || gerentesAlterados != 1) {
                throw new RecursoOrganizacionalNaoEncontradoException("Gerente ativo");
            }
            definirPrincipal(empresaId, departamentoId, gerenteId, principal);
            return consultar(empresaId, gerenteId).orElseThrow();
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitoOrganizacionalException(exception);
        }
    }

    @Override
    public void despromover(String empresaId, String gerenteId) {
        jdbc.update("DELETE FROM department_primary_managers WHERE company_id = ? AND manager_id = ?",
                empresaId, gerenteId);
        var removidos = jdbc.update("DELETE FROM department_managers WHERE company_id = ? AND manager_id = ?",
                empresaId, gerenteId);
        if (removidos != 1) {
            throw new RecursoOrganizacionalNaoEncontradoException("Gerente");
        }
    }

    @Override
    public void removerCondicaoPrincipal(String empresaId, String gerenteId) {
        jdbc.update("""
                DELETE FROM department_primary_managers
                WHERE company_id = ? AND manager_id = ?
                """, empresaId, gerenteId);
    }

    @Override
    public Optional<Gerente> consultar(String empresaId, String gerenteId) {
        return jdbc.query(DETALHE_BASE + """
                JOIN department_managers gerente
                  ON gerente.company_id = funcionario.company_id
                 AND gerente.department_id = funcionario.department_id
                 AND gerente.manager_id = funcionario.employee_id
                WHERE gerente.company_id = ? AND gerente.manager_id = ?
                """, (resultado, linha) -> new Gerente(mapearColaborador(resultado), resultado.getBoolean("primary_manager")),
                empresaId, gerenteId).stream().findFirst();
    }

    @Override
    public PaginaGerentes listar(String empresaId, String departamentoId, int pagina, int tamanho) {
        var filtroDepartamento = departamentoId == null ? "" : " AND gerente.department_id = ?";
        var parametrosContagem = departamentoId == null
                ? new Object[]{empresaId} : new Object[]{empresaId, departamentoId};
        var total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM department_managers gerente WHERE gerente.company_id = ?" + filtroDepartamento,
                Long.class, parametrosContagem
        );
        var sql = DETALHE_BASE + """
                JOIN department_managers gerente
                  ON gerente.company_id = funcionario.company_id
                 AND gerente.department_id = funcionario.department_id
                 AND gerente.manager_id = funcionario.employee_id
                WHERE gerente.company_id = ?
                """ + filtroDepartamento + " ORDER BY funcionario.employee_id LIMIT ? OFFSET ?";
        Object[] parametros = departamentoId == null
                ? new Object[]{empresaId, tamanho, pagina * tamanho}
                : new Object[]{empresaId, departamentoId, tamanho, pagina * tamanho};
        var itens = jdbc.query(sql,
                (resultado, linha) -> new Gerente(mapearColaborador(resultado), resultado.getBoolean("primary_manager")),
                parametros);
        return new PaginaGerentes(itens, pagina, tamanho, total, totalPaginas(total, tamanho));
    }

    @Override
    public Optional<Colaborador> consultarFuncionario(
            String empresaId, String departamentoId, String funcionarioId
    ) {
        return jdbc.query(DETALHE_BASE + """
                WHERE funcionario.company_id = ? AND funcionario.department_id = ?
                  AND funcionario.employee_id = ?
                """, (resultado, linha) -> mapearColaborador(resultado),
                empresaId, departamentoId, funcionarioId).stream().findFirst();
    }

    @Override
    public PaginaColaboradores listarFuncionarios(
            String empresaId, String departamentoId, int pagina, int tamanho
    ) {
        var total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM employees
                WHERE company_id = ? AND department_id = ?
                """, Long.class, empresaId, departamentoId);
        var itens = jdbc.query(DETALHE_BASE + """
                WHERE funcionario.company_id = ? AND funcionario.department_id = ?
                ORDER BY funcionario.employee_id LIMIT ? OFFSET ?
                """, (resultado, linha) -> mapearColaborador(resultado),
                empresaId, departamentoId, tamanho, pagina * tamanho);
        return new PaginaColaboradores(itens, pagina, tamanho, total, totalPaginas(total, tamanho));
    }

    private Optional<Colaborador> consultarFuncionarioNaEmpresa(String empresaId, String funcionarioId) {
        return jdbc.query(DETALHE_BASE + """
                WHERE funcionario.company_id = ? AND funcionario.employee_id = ?
                """, (resultado, linha) -> mapearColaborador(resultado),
                empresaId, funcionarioId).stream().findFirst();
    }

    private boolean departamentoExiste(String empresaId, String departamentoId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM departments WHERE company_id = ? AND department_id = ?
                """, Integer.class, empresaId, departamentoId) == 1;
    }

    private void definirPrincipal(String empresaId, String departamentoId, String gerenteId, boolean principal) {
        if (!principal) {
            return;
        }
        jdbc.update("""
                DELETE FROM department_primary_managers
                WHERE company_id = ? AND department_id = ?
                """, empresaId, departamentoId);
        jdbc.update("""
                INSERT INTO department_primary_managers (company_id, department_id, manager_id)
                VALUES (?, ?, ?)
                """, empresaId, departamentoId, gerenteId);
    }

    private static Colaborador mapearColaborador(ResultSet resultado) throws SQLException {
        var empresa = new Empresa(
                resultado.getString("company_id"), resultado.getString("company_name"),
                resultado.getString("industry"), resultado.getString("company_size"),
                resultado.getInt("employee_count")
        );
        var departamento = new Departamento(
                resultado.getString("department_id"), resultado.getString("department_name"), empresa
        );
        var cargoId = resultado.getString("job_role_id");
        var cargoNome = resultado.getString("referenced_job_role_name");
        var cargo = new Cargo(cargoId, cargoNome, empresa);
        return new Colaborador(
                resultado.getString("employee_id"), empresa, departamento, cargo,
                resultado.getString("seniority"), resultado.getObject("hire_date", java.time.LocalDate.class),
                resultado.getString("cost_center"), resultado.getBoolean("active")
        );
    }

    private static int totalPaginas(long total, int tamanho) {
        return total == 0 ? 0 : (int) ((total + tamanho - 1) / tamanho);
    }
}
