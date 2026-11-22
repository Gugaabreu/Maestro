package espm.qsoftaigovernance.dashboards.infrastructure.persistence;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Fronteiras;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PerfisIaRepositoryJdbc implements PerfisIaRepository {
    private static final String ESCOPO = """
            WHERE s.company_id = :empresa AND s.period = :periodo AND s.model_version = :versao
            """;
    private final JdbcClient jdbc;

    public PerfisIaRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Inferencia> consultar(String empresa, String colaborador, LocalDate periodo) {
        return consulta("""
                SELECT s.profile_status, s.usage_evidence_band, s.profile_id, s.tokens_per_request_3m,
                       s.distinct_tools_3m, s.success_rate_3m, s.active_days_3m,
                       tokens.boundary, dias.boundary
                FROM ai_usage_profile_snapshots s
                LEFT JOIN ai_usage_profile_axis_cuts tokens ON tokens.company_id = s.company_id
                    AND tokens.period = s.period AND tokens.model_version = s.model_version
                    AND tokens.feature = 'tokens_per_request_3m'
                LEFT JOIN ai_usage_profile_axis_cuts dias ON dias.company_id = s.company_id
                    AND dias.period = s.period AND dias.model_version = s.model_version
                    AND dias.feature = 'active_days_3m'
                """ + ESCOPO + " AND s.employee_id = :colaborador", empresa, periodo)
                .param("colaborador", colaborador)
                .query((row, i) -> new Inferencia(row.getString(1), row.getString(2), row.getString(3),
                        row.getBigDecimal(4), row.getObject(5, Integer.class), row.getBigDecimal(6),
                        row.getBigDecimal(7), fronteiras(row.getString(3), row.getBigDecimal(8), row.getBigDecimal(9))))
                .optional();
    }

    /** A fronteira só tem sentido para quem recebeu perfil; sem os dois cortes, não há fronteira. */
    private static Fronteiras fronteiras(String perfil, java.math.BigDecimal tokens, java.math.BigDecimal dias) {
        return perfil == null || tokens == null || dias == null ? null : new Fronteiras(tokens, dias);
    }

    @Override
    public List<Contagem> agrupar(String empresa, String departamento, LocalDate periodo) {
        var base = "SELECT s.profile_id, COUNT(*) FROM ai_usage_profile_snapshots s ";
        var filtro = departamento == null ? "" : """
                AND s.department_id = :departamento
                AND EXISTS (SELECT 1 FROM employees e WHERE e.company_id = s.company_id
                    AND e.employee_id = s.employee_id AND e.department_id = s.department_id)
                """;
        var loteExistente = departamento == null ? "" : """
                UNION ALL SELECT CAST(NULL AS VARCHAR(3)), 0 WHERE EXISTS (
                    SELECT 1 FROM ai_usage_profile_snapshots s
                """ + ESCOPO + ")";
        var consulta = consulta(base + ESCOPO + filtro + " GROUP BY s.profile_id " + loteExistente, empresa, periodo);
        if (departamento != null) consulta = consulta.param("departamento", departamento);
        return consulta.query((row, i) -> new Contagem(row.getString(1), row.getLong(2))).list();
    }

    private JdbcClient.StatementSpec consulta(String sql, String empresa, LocalDate periodo) {
        return jdbc.sql(sql).param("empresa", empresa).param("periodo", periodo)
                .param("versao", ConsultarPerfisIaUseCase.MODEL_VERSION);
    }
}
