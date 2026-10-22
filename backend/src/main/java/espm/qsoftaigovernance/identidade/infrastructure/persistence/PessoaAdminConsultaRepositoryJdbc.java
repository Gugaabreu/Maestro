package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase.Catalogos;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase.Filtro;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase.Opcao;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase.Pagina;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase.PessoaResumo;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.PessoaAdminConsultaRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class PessoaAdminConsultaRepositoryJdbc implements PessoaAdminConsultaRepository {

    private static final Map<String, String> COLUNAS_ORDENACAO = Map.of(
            "nome", "u.full_name",
            "perfil", "u.access_role",
            "departamento", "d.department_name",
            "cargo", "COALESCE(j.job_role_name, e.job_role)",
            "status", "u.active"
    );

    private final JdbcClient jdbc;

    public PessoaAdminConsultaRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Pagina listar(Filtro filtro) {
        var parametros = new HashMap<String, Object>();
        var where = new StringBuilder(" WHERE u.company_id IS NOT NULL ");
        aplicarFiltros(filtro, where, parametros);

        var base = """
                FROM auth_users u
                JOIN employees e ON e.employee_id = u.user_id AND e.company_id = u.company_id
                JOIN companies c ON c.company_id = u.company_id
                JOIN departments d ON d.department_id = e.department_id AND d.company_id = e.company_id
                LEFT JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id
                """ + where;
        var total = consulta("SELECT COUNT(*) " + base, parametros).query(Long.class).single();
        var coluna = COLUNAS_ORDENACAO.getOrDefault(filtro.ordenarPor(), "u.full_name");
        var deslocamento = Math.multiplyExact(filtro.pagina(), filtro.tamanho());
        parametros.put("limite", filtro.tamanho());
        parametros.put("deslocamento", deslocamento);

        var sql = """
                SELECT u.user_id, u.company_id, c.company_name, u.full_name, u.email_normalized,
                       u.access_role, d.department_id, d.department_name,
                       j.job_role_id, COALESCE(j.job_role_name, e.job_role) AS job_role_name,
                       e.seniority, e.hire_date, e.cost_center, u.active
                """ + base + " ORDER BY " + coluna + (filtro.crescente() ? " ASC" : " DESC")
                + ", u.user_id ASC LIMIT :limite OFFSET :deslocamento";
        var itens = consulta(sql, parametros).query((rs, row) -> new PessoaResumo(
                rs.getString("user_id"), rs.getString("company_id"), rs.getString("company_name"),
                rs.getString("full_name"), rs.getString("email_normalized"),
                PapelAcesso.valueOf(rs.getString("access_role")),
                rs.getString("department_id"), rs.getString("department_name"),
                rs.getString("job_role_id"), rs.getString("job_role_name"),
                rs.getString("seniority"), rs.getObject("hire_date", java.time.LocalDate.class),
                rs.getString("cost_center"), rs.getBoolean("active")
        )).list();
        var totalPaginas = total == 0 ? 0 : (int) Math.ceil((double) total / filtro.tamanho());
        return new Pagina(itens, total, filtro.pagina(), filtro.tamanho(), totalPaginas);
    }

    @Override
    public Catalogos catalogos() {
        var empresas = jdbc.sql("SELECT company_id, company_name FROM companies ORDER BY company_name")
                .query((rs, row) -> new Opcao(rs.getString(1), rs.getString(2), rs.getString(1))).list();
        var departamentos = jdbc.sql("""
                SELECT department_id, department_name, company_id
                FROM departments ORDER BY department_name
                """).query((rs, row) -> new Opcao(rs.getString(1), rs.getString(2), rs.getString(3))).list();
        var cargos = jdbc.sql("""
                SELECT job_role_id, job_role_name, company_id
                FROM job_roles ORDER BY job_role_name
                """).query((rs, row) -> new Opcao(rs.getString(1), rs.getString(2), rs.getString(3))).list();
        return new Catalogos(empresas, departamentos, cargos);
    }

    private JdbcClient.StatementSpec consulta(String sql, Map<String, Object> parametros) {
        var spec = jdbc.sql(sql);
        for (var entrada : parametros.entrySet()) {
            spec = spec.param(entrada.getKey(), entrada.getValue());
        }
        return spec;
    }

    private static void aplicarFiltros(Filtro filtro, StringBuilder where, Map<String, Object> parametros) {
        if (filtro.nome() != null && !filtro.nome().isBlank()) {
            where.append(" AND LOWER(u.full_name) LIKE LOWER(:nome) ");
            parametros.put("nome", "%" + filtro.nome().strip() + "%");
        }
        adicionarLista(where, parametros, "empresas", "u.company_id", filtro.empresas());
        var perfis = filtro.perfis().stream()
                .flatMap(perfil -> perfil == PapelAcesso.COLLABORATOR
                        ? java.util.stream.Stream.of(PapelAcesso.COLLABORATOR.name(), PapelAcesso.TENANT_USER.name())
                        : java.util.stream.Stream.of(perfil.name()))
                .distinct()
                .toList();
        adicionarLista(where, parametros, "perfis", "u.access_role", perfis);
        adicionarLista(where, parametros, "departamentos", "d.department_id", filtro.departamentos());
        adicionarLista(where, parametros, "cargos", "COALESCE(j.job_role_id, e.job_role)", filtro.cargos());
        if (filtro.ativo() != null) {
            where.append(" AND u.active = :ativo ");
            parametros.put("ativo", filtro.ativo());
        }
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
}
