package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.spi.RankingMetricasRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
public class RankingMetricasJdbcRepository implements RankingMetricasRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public RankingMetricasJdbcRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public List<MetricasColaborador> listar(String empresaId, ConsultaRanking consulta) {
        var parametros = new MapSqlParameterSource("empresaId", empresaId)
                .addValue("inicio", consulta.inicioInclusivo()).addValue("fim", consulta.fimExclusivo());
        var filtro = filtroDepartamento(consulta, parametros);
        return jdbc.query(sql(filtro), parametros, (rs, row) -> new MetricasColaborador(
                rs.getString("employee_id"), rs.getString("employee_name"), decimal(rs, "met03"),
                rs.getLong("calls") > 0 && rs.getLong("calls") == rs.getLong("calls_with_tokens"),
                decimal(rs, "met04"), rs.getLong("calls") > 0 && rs.getLong("calls") == rs.getLong("calls_with_status"),
                decimal(rs, "met09"), rs.getLong("calls") > 0 && rs.getLong("calls") == rs.getLong("policy_covered_calls")
        ));
    }

    private static String sql(String filtroDepartamento) {
        return """
                WITH uso AS (
                    SELECT u.employee_id,
                           SUM(u.request_count) AS calls,
                           SUM(CASE WHEN LOWER(TRIM(u.request_status)) = 'success' THEN u.request_count ELSE 0 END) AS successful_calls,
                           SUM(CASE WHEN u.request_status IS NOT NULL AND TRIM(u.request_status) <> '' THEN u.request_count ELSE 0 END) AS calls_with_status,
                           SUM(CASE WHEN u.input_tokens IS NOT NULL AND u.output_tokens IS NOT NULL THEN u.request_count ELSE 0 END) AS calls_with_tokens,
                           SUM(COALESCE(u.input_tokens, 0) + COALESCE(u.output_tokens, 0)) AS total_tokens,
                           SUM(CASE WHEN a.approved_ai_tool_id IS NOT NULL
                                      AND EXISTS (SELECT 1 FROM approved_ai_tool_departments ad
                                                  WHERE ad.approved_ai_tool_id = a.approved_ai_tool_id
                                                    AND ad.company_id = u.company_id)
                                    THEN u.request_count ELSE 0 END) AS policy_covered_calls,
                           SUM(CASE WHEN a.approved_ai_tool_id IS NOT NULL
                                      AND LOWER(TRIM(a.approval_status)) = 'aprovado'
                                      AND a.approval_date <= CAST(u.occurred_at AS DATE)
                                      AND EXISTS (SELECT 1 FROM approved_ai_tool_departments ad
                                                  WHERE ad.approved_ai_tool_id = a.approved_ai_tool_id
                                                    AND ad.company_id = u.company_id
                                                    AND ad.department_id = u.department_id)
                                    THEN 0 ELSE u.request_count END) AS outside_policy_calls
                    FROM ai_usage_logs u
                    LEFT JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
                    WHERE u.company_id = :empresaId
                      AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                """ + filtroDepartamento + """
                    GROUP BY u.employee_id
                )
                SELECT e.employee_id, COALESCE(NULLIF(au.full_name, ''), e.employee_id) AS employee_name,
                       COALESCE(uso.calls, 0) AS calls,
                       COALESCE(uso.calls_with_tokens, 0) AS calls_with_tokens,
                       COALESCE(uso.calls_with_status, 0) AS calls_with_status,
                       COALESCE(uso.policy_covered_calls, 0) AS policy_covered_calls,
                       CASE WHEN COALESCE(uso.calls, 0) = 0 THEN NULL
                            ELSE CAST(uso.total_tokens AS DECIMAL(38, 8)) / uso.calls END AS met03,
                       CASE WHEN COALESCE(uso.calls, 0) = 0 THEN NULL
                            ELSE 100.0 * uso.successful_calls / uso.calls END AS met04,
                       CASE WHEN COALESCE(uso.calls, 0) = 0 THEN NULL
                            ELSE 100.0 * uso.outside_policy_calls / uso.calls END AS met09
                FROM employees e
                LEFT JOIN uso ON uso.employee_id = e.employee_id
                LEFT JOIN auth_users au ON au.company_id = e.company_id AND au.user_id = e.employee_id
                WHERE e.company_id = :empresaId AND e.active = TRUE
                """ + filtroDepartamento.replace("u.department_id", "e.department_id") + """
                ORDER BY e.employee_id
                """;
    }

    private static String filtroDepartamento(ConsultaRanking consulta, MapSqlParameterSource parametros) {
        if (consulta.departamentoId() == null) return "";
        parametros.addValue("departamentoId", consulta.departamentoId());
        return " AND u.department_id = :departamentoId ";
    }

    private static BigDecimal decimal(java.sql.ResultSet rs, String coluna) throws java.sql.SQLException {
        return rs.getBigDecimal(coluna);
    }
}
