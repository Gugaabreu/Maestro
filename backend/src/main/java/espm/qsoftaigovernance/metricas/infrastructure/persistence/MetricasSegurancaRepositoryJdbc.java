package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.spi.MetricasSegurancaRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class MetricasSegurancaRepositoryJdbc implements MetricasSegurancaRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public MetricasSegurancaRepositoryJdbc(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UsoClassificado> classificarUso(String empresaId, ConsultaMetricasSeguranca consulta) {
        var filtro = filtroUso(consulta);
        var sql = """
                WITH uso_classificado AS (
                    SELECT u.ai_tool_id, u.department_id, u.request_count,
                           CASE
                               WHEN a.approved_ai_tool_id IS NULL THEN 'APROVACAO_AUSENTE'
                               WHEN LOWER(TRIM(a.approval_status)) <> 'aprovado' THEN 'STATUS_NAO_APROVADO'
                               WHEN a.approval_date > CAST(u.occurred_at AS DATE) THEN 'APROVACAO_POSTERIOR_AO_USO'
                               WHEN NOT EXISTS (
                                   SELECT 1 FROM approved_ai_tool_departments ad
                                   WHERE ad.approved_ai_tool_id = a.approved_ai_tool_id
                                     AND ad.company_id = u.company_id
                                     AND ad.department_id = u.department_id
                               ) THEN 'DEPARTAMENTO_NAO_PERMITIDO'
                               ELSE 'PERMITIDO'
                           END AS regra_aplicada,
                           CASE WHEN a.approved_ai_tool_id IS NOT NULL
                                      AND EXISTS (
                                          SELECT 1 FROM approved_ai_tool_departments cobertura
                                          WHERE cobertura.approved_ai_tool_id = a.approved_ai_tool_id
                                            AND cobertura.company_id = u.company_id
                                      )
                                THEN TRUE ELSE FALSE END AS dados_obrigatorios
                    FROM ai_usage_logs u
                    LEFT JOIN approved_ai_tools a
                      ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
                    WHERE u.company_id = :empresaId
                      AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                """ + filtro.sql() + """
                )
                SELECT ai_tool_id, department_id, regra_aplicada, dados_obrigatorios,
                       SUM(request_count) AS chamadas
                FROM uso_classificado
                GROUP BY ai_tool_id, department_id, regra_aplicada, dados_obrigatorios
                ORDER BY ai_tool_id, department_id, regra_aplicada
                """;
        return jdbc.query(sql, parametros(empresaId, consulta, filtro), (rs, row) -> new UsoClassificado(
                rs.getString("ai_tool_id"), rs.getString("department_id"),
                rs.getString("regra_aplicada"), rs.getLong("chamadas"),
                rs.getBoolean("dados_obrigatorios")
        ));
    }

    @Override
    public List<EventosAgrupados> agruparEventos(String empresaId, ConsultaMetricasSeguranca consulta) {
        var sql = new StringBuilder("""
                SELECT s.ai_tool_id, s.policy_id, s.event_type, s.severity,
                       COUNT(DISTINCT s.event_id) AS eventos
                FROM security_events s
                WHERE s.company_id = :empresaId
                  AND s.occurred_at >= :inicio AND s.occurred_at < :fim
                """);
        var parametros = parametrosBase(empresaId, consulta);
        if (consulta.ferramentaId() != null) {
            sql.append(" AND s.ai_tool_id = :ferramentaId");
            parametros.addValue("ferramentaId", consulta.ferramentaId());
        }
        if (consulta.departamentoId() != null) {
            sql.append(" AND s.department_id = :departamentoId");
            parametros.addValue("departamentoId", consulta.departamentoId());
        }
        if (consulta.funcionarioId() != null) {
            sql.append(" AND s.employee_id = :funcionarioId");
            parametros.addValue("funcionarioId", consulta.funcionarioId());
        }
        sql.append("""
                 GROUP BY s.ai_tool_id, s.policy_id, s.event_type, s.severity
                 ORDER BY s.ai_tool_id, s.policy_id, s.event_type, s.severity
                """);
        return jdbc.query(sql.toString(), parametros, (rs, row) -> new EventosAgrupados(
                rs.getString("ai_tool_id"), rs.getString("policy_id"),
                rs.getString("event_type"), rs.getString("severity"), rs.getLong("eventos")
        ));
    }

    @Override
    public boolean existemEventosSemDepartamento(String empresaId, ConsultaMetricasSeguranca consulta) {
        if (consulta.departamentoId() == null || consulta.funcionarioId() != null) return false;

        var sql = new StringBuilder("""
                SELECT COUNT(DISTINCT s.event_id)
                FROM security_events s
                WHERE s.company_id = :empresaId
                  AND s.occurred_at >= :inicio AND s.occurred_at < :fim
                  AND s.department_id IS NULL
                """);
        var parametros = parametrosBase(empresaId, consulta);
        if (consulta.ferramentaId() != null) {
            sql.append(" AND s.ai_tool_id = :ferramentaId");
            parametros.addValue("ferramentaId", consulta.ferramentaId());
        }
        var total = jdbc.queryForObject(sql.toString(), parametros, Long.class);
        return total != null && total > 0;
    }

    private static FiltroSql filtroUso(ConsultaMetricasSeguranca consulta) {
        var sql = new StringBuilder();
        if (consulta.ferramentaId() != null) sql.append(" AND u.ai_tool_id = :ferramentaId");
        if (consulta.departamentoId() != null) sql.append(" AND u.department_id = :departamentoId");
        if (consulta.funcionarioId() != null) sql.append(" AND u.employee_id = :funcionarioId");
        return new FiltroSql(sql.toString());
    }

    private static MapSqlParameterSource parametros(
            String empresaId, ConsultaMetricasSeguranca consulta, FiltroSql filtro
    ) {
        var parametros = parametrosBase(empresaId, consulta);
        if (filtro.sql().contains(":ferramentaId")) parametros.addValue("ferramentaId", consulta.ferramentaId());
        if (filtro.sql().contains(":departamentoId")) parametros.addValue("departamentoId", consulta.departamentoId());
        if (filtro.sql().contains(":funcionarioId")) parametros.addValue("funcionarioId", consulta.funcionarioId());
        return parametros;
    }

    private static MapSqlParameterSource parametrosBase(String empresaId, ConsultaMetricasSeguranca consulta) {
        return new MapSqlParameterSource()
                .addValue("empresaId", empresaId)
                .addValue("inicio", consulta.inicioInclusivo())
                .addValue("fim", consulta.fimExclusivo());
    }

    private record FiltroSql(String sql) {
    }
}
