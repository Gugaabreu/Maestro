package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public class UsoRecorrenteRepositoryJdbc implements ConsultarUsoRecorrente {

    private static final String CONSULTA = """
            SELECT u.project_id, NULLIF(LOWER(TRIM(u.application)), '') AS aplicacao,
                   SUM(u.request_count) AS chamadas, COUNT(*) AS registros
            FROM ai_usage_logs u
            JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
            WHERE u.company_id = :empresa
              AND u.occurred_at >= :inicio AND u.occurred_at < :fim
              AND u.request_count > 0
              AND %s
              AND (%s) = 'PERMITIDO'
            GROUP BY u.project_id, NULLIF(LOWER(TRIM(u.application)), '')
            """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.REGRA_POLITICA);

    private final JdbcClient jdbc;

    public UsoRecorrenteRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) {
        return jdbc.sql(CONSULTA).param("empresa", empresaId)
                .param("inicio", inicioInclusivo).param("fim", fimExclusivo)
                .query((rs, row) -> new Grupo(rs.getString("project_id"), rs.getString("aplicacao"),
                        rs.getLong("chamadas"), rs.getLong("registros")))
                .list();
    }
}
