package espm.qsoftaigovernance.organizacao.infrastructure.persistence;

import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.Catalogos;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.DepartamentoResumo;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.Detalhe;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.Filtro;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.MembroResumo;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.Opcao;
import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase.Pagina;
import espm.qsoftaigovernance.organizacao.application.ConflitoOrganizacionalException;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import espm.qsoftaigovernance.organizacao.application.spi.DepartamentoAdminRepository;
import espm.qsoftaigovernance.organizacao.domain.NormalizacaoNomeOrganizacional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class DepartamentoAdminRepositoryJdbc implements DepartamentoAdminRepository {

    private static final Map<String, String> ORDENACAO = Map.of(
            "nome", "d.department_name",
            "empresa", "c.company_name",
            "gerente", "manager_name",
            "colaboradores", "active_employee_count",
            "status", "d.active"
    );

    private static final String SELECT_RESUMO = """
            SELECT d.department_id, d.company_id, c.company_name, d.department_name,
                   d.manager_user_id,
                   COALESCE(NULLIF(m.full_name, ''), m.user_id) AS manager_name,
                   m.email_normalized AS manager_email,
                   (SELECT COUNT(*) FROM employees e
                    WHERE e.company_id = d.company_id AND e.department_id = d.department_id AND e.active = TRUE)
                       AS active_employee_count,
                   d.active
            FROM departments d
            JOIN companies c ON c.company_id = d.company_id
            LEFT JOIN auth_users m ON m.company_id = d.company_id AND m.user_id = d.manager_user_id
            """;

    private final JdbcClient jdbc;

    public DepartamentoAdminRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Pagina listar(Filtro filtro) {
        var parametros = new HashMap<String, Object>();
        var where = new StringBuilder(" WHERE 1 = 1 ");
        if (filtro.nome() != null && !filtro.nome().isBlank()) {
            where.append(" AND LOWER(d.department_name) LIKE LOWER(:nome) ");
            parametros.put("nome", "%" + filtro.nome().strip() + "%");
        }
        adicionarLista(where, parametros, "empresas", "d.company_id", filtro.empresas());
        adicionarLista(where, parametros, "gerentes", "d.manager_user_id", filtro.gerentes());
        if (filtro.ativo() != null) {
            where.append(" AND d.active = :ativo ");
            parametros.put("ativo", filtro.ativo());
        }

        var total = consulta("SELECT COUNT(*) FROM departments d " + where, parametros)
                .query(Long.class).single();
        parametros.put("limite", filtro.tamanho());
        parametros.put("deslocamento", Math.multiplyExact(filtro.pagina(), filtro.tamanho()));
        var coluna = ORDENACAO.getOrDefault(filtro.ordenarPor(), "d.department_name");
        var sql = SELECT_RESUMO + where + " ORDER BY " + coluna
                + (filtro.crescente() ? " ASC" : " DESC")
                + ", d.department_id ASC LIMIT :limite OFFSET :deslocamento";
        var itens = consulta(sql, parametros).query((rs, row) -> resumo(rs)).list();
        var totalPaginas = total == 0 ? 0 : (int) Math.ceil((double) total / filtro.tamanho());
        return new Pagina(itens, total, filtro.pagina(), filtro.tamanho(), totalPaginas);
    }

    @Override
    public Catalogos catalogos() {
        var empresas = jdbc.sql("SELECT company_id, company_name FROM companies ORDER BY company_name")
                .query((rs, row) -> new Opcao(rs.getString(1), rs.getString(2), rs.getString(1), null)).list();
        var gerentes = jdbc.sql("""
                SELECT u.user_id, COALESCE(NULLIF(u.full_name, ''), u.user_id), u.company_id, e.department_id
                FROM auth_users u
                JOIN employees e ON e.employee_id = u.user_id AND e.company_id = u.company_id
                WHERE u.access_role = 'MANAGER' AND u.active = TRUE AND e.active = TRUE
                ORDER BY COALESCE(NULLIF(u.full_name, ''), u.user_id)
                """).query((rs, row) -> new Opcao(
                rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)
        )).list();
        return new Catalogos(empresas, gerentes);
    }

    @Override
    public DepartamentoResumo criar(String id, String empresaId, String nome, String gerenteId, boolean ativo) {
        try {
            jdbc.sql("""
                    INSERT INTO departments (
                        department_id, company_id, department_name, department_name_normalized,
                        manager_user_id, active
                    ) VALUES (:id, :empresaId, :nome, :nomeNormalizado, :gerenteId, :ativo)
                    """).param("id", id).param("empresaId", empresaId).param("nome", nome)
                    .param("nomeNormalizado", NormalizacaoNomeOrganizacional.normalizar(nome))
                    .param("gerenteId", gerenteId).param("ativo", ativo).update();
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitoOrganizacionalException(exception);
        }
        return buscarResumo(empresaId, id);
    }

    @Override
    public DepartamentoResumo atualizar(
            String empresaId, String id, String nome, String gerenteId, boolean ativo
    ) {
        try {
            var atualizados = jdbc.sql("""
                    UPDATE departments
                    SET department_name = :nome, department_name_normalized = :nomeNormalizado,
                        manager_user_id = :gerenteId, active = :ativo
                    WHERE company_id = :empresaId AND department_id = :id
                    """).param("nome", nome)
                    .param("nomeNormalizado", NormalizacaoNomeOrganizacional.normalizar(nome))
                    .param("gerenteId", gerenteId).param("ativo", ativo)
                    .param("empresaId", empresaId).param("id", id).update();
            if (atualizados == 0) throw naoEncontrado();
        } catch (DataIntegrityViolationException exception) {
            throw new ConflitoOrganizacionalException(exception);
        }
        return buscarResumo(empresaId, id);
    }

    @Override
    public void alterarStatus(String empresaId, String id, boolean ativo) {
        var atualizados = jdbc.sql("""
                UPDATE departments SET active = :ativo
                WHERE company_id = :empresaId AND department_id = :id
                """).param("ativo", ativo).param("empresaId", empresaId).param("id", id).update();
        if (atualizados == 0) throw naoEncontrado();
    }

    @Override
    public Detalhe consultar(String empresaId, String id) {
        var departamento = buscarResumo(empresaId, id);
        var membros = jdbc.sql("""
                SELECT e.employee_id, COALESCE(NULLIF(u.full_name, ''), e.employee_id),
                       u.email_normalized, j.job_role_name, e.seniority, e.active
                FROM employees e
                LEFT JOIN auth_users u ON u.user_id = e.employee_id AND u.company_id = e.company_id
                LEFT JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id
                WHERE e.company_id = :empresaId AND e.department_id = :id
                ORDER BY COALESCE(NULLIF(u.full_name, ''), e.employee_id)
                """).param("empresaId", empresaId).param("id", id)
                .query((rs, row) -> new MembroResumo(
                        rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getBoolean(6)
                )).list();
        return new Detalhe(departamento, membros);
    }

    @Override
    public boolean empresaExiste(String empresaId) {
        return jdbc.sql("SELECT COUNT(*) FROM companies WHERE company_id = :id")
                .param("id", empresaId).query(Integer.class).single() > 0;
    }

    @Override
    public boolean gerenteElegivel(String empresaId, String departamentoId, String gerenteId) {
        return jdbc.sql("""
                SELECT COUNT(*)
                FROM auth_users u
                JOIN employees e ON e.employee_id = u.user_id AND e.company_id = u.company_id
                WHERE u.company_id = :empresaId AND u.user_id = :gerenteId
                  AND e.department_id = :departamentoId
                  AND u.access_role = 'MANAGER' AND u.active = TRUE AND e.active = TRUE
                """).param("empresaId", empresaId).param("gerenteId", gerenteId)
                .param("departamentoId", departamentoId).query(Integer.class).single() > 0;
    }

    private DepartamentoResumo buscarResumo(String empresaId, String id) {
        return jdbc.sql(SELECT_RESUMO + " WHERE d.company_id = :empresaId AND d.department_id = :id")
                .param("empresaId", empresaId).param("id", id)
                .query((rs, row) -> resumo(rs)).optional().orElseThrow(DepartamentoAdminRepositoryJdbc::naoEncontrado);
    }

    private static DepartamentoResumo resumo(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new DepartamentoResumo(
                rs.getString("department_id"), rs.getString("company_id"), rs.getString("company_name"),
                rs.getString("department_name"), rs.getString("manager_user_id"), rs.getString("manager_name"),
                rs.getString("manager_email"), rs.getLong("active_employee_count"), rs.getBoolean("active")
        );
    }

    private JdbcClient.StatementSpec consulta(String sql, Map<String, Object> parametros) {
        var spec = jdbc.sql(sql);
        for (var parametro : parametros.entrySet()) spec = spec.param(parametro.getKey(), parametro.getValue());
        return spec;
    }

    private static void adicionarLista(
            StringBuilder where, Map<String, Object> parametros, String prefixo, String coluna, List<String> valores
    ) {
        if (valores == null || valores.isEmpty()) return;
        var marcadores = new ArrayList<String>();
        for (var i = 0; i < valores.size(); i++) {
            var chave = prefixo + i;
            marcadores.add(":" + chave);
            parametros.put(chave, valores.get(i));
        }
        where.append(" AND ").append(coluna).append(" IN (").append(String.join(",", marcadores)).append(") ");
    }

    private static RecursoOrganizacionalNaoEncontradoException naoEncontrado() {
        return new RecursoOrganizacionalNaoEncontradoException("Departamento");
    }
}
