package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.spi.DetalhesUsoGerenteRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

@Repository
public class DetalhesUsoGerenteRepositoryJdbc implements DetalhesUsoGerenteRepository {

    private final JdbcClient jdbc;

    public DetalhesUsoGerenteRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<HoraUso> consultarPorHora(String empresaId, String departamentoId,
                                         LocalDateTime inicio, LocalDateTime fim) {
        return jdbc.sql("""
                SELECT CAST(occurred_at AS DATE) dia, CAST(EXTRACT(HOUR FROM occurred_at) AS INTEGER) hora,
                       COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL) sem_tokens,
                       CASE WHEN COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL)=0
                            THEN SUM(input_tokens + output_tokens) ELSE NULL END tokens
                FROM ai_usage_logs WHERE company_id=:empresa AND department_id=:departamento
                  AND occurred_at>=:inicio AND occurred_at<:fim
                GROUP BY dia,hora ORDER BY dia,hora
                """).param("empresa", empresaId).param("departamento", departamentoId)
                .param("inicio", inicio).param("fim", fim)
                .query((rs, row) -> {
                    var tokens = rs.getBigDecimal("tokens");
                    return new HoraUso(rs.getObject("dia", LocalDate.class), rs.getInt("hora"),
                            tokens == null ? null : tokens.longValueExact(), rs.getLong("sem_tokens"));
                }).list();
    }

    @Override
    public List<UsoModelo> consultarModelos(String empresaId, String departamentoId,
                                           LocalDateTime inicio, LocalDateTime fim) {
        return jdbc.sql("""
                SELECT t.ai_tool_id,t.tool_name,m.model_id,m.model_name,SUM(u.request_count) chamadas
                FROM ai_usage_logs u JOIN ai_tools t ON t.ai_tool_id=u.ai_tool_id
                JOIN ai_models m ON m.ai_tool_id=u.ai_tool_id AND m.model_id=u.model_id
                WHERE u.company_id=:empresa AND u.department_id=:departamento
                  AND u.occurred_at>=:inicio AND u.occurred_at<:fim
                GROUP BY t.ai_tool_id,t.tool_name,m.model_id,m.model_name ORDER BY chamadas DESC
                """).param("empresa", empresaId).param("departamento", departamentoId)
                .param("inicio", inicio).param("fim", fim)
                .query((rs, row) -> new UsoModelo(rs.getString("ai_tool_id"), rs.getString("tool_name"),
                        rs.getString("model_id"), rs.getString("model_name"), rs.getLong("chamadas")))
                .list();
    }

    @Override
    public List<MesChamadas> consultarChamadasMensais(String empresaId, String departamentoId,
                                                    LocalDateTime inicio, LocalDateTime fim) {
        return jdbc.sql("""
                SELECT CAST(EXTRACT(YEAR FROM occurred_at) AS INTEGER) AS ano,
                       CAST(EXTRACT(MONTH FROM occurred_at) AS INTEGER) AS mes,
                       COALESCE(SUM(request_count), 0) AS chamadas
                FROM ai_usage_logs
                WHERE company_id = :empresa AND department_id = :departamento
                  AND occurred_at >= :inicio AND occurred_at < :fim
                GROUP BY ano, mes
                ORDER BY ano, mes
                """).param("empresa", empresaId).param("departamento", departamentoId)
                .param("inicio", inicio).param("fim", fim)
                .query((rs, row) -> new MesChamadas(
                        YearMonth.of(rs.getInt("ano"), rs.getInt("mes")).toString(), rs.getLong("chamadas")))
                .list();
    }
}
