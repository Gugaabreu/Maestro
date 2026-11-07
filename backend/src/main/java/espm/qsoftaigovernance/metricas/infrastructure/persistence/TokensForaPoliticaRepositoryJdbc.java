package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

/** Usa exatamente a classificação de política compartilhada com a MET-09. */
@Repository
public class TokensForaPoliticaRepositoryJdbc {
    private final JdbcClient jdbc;

    public TokensForaPoliticaRepositoryJdbc(JdbcClient jdbc) { this.jdbc = jdbc; }

    public Resumo mensal(String empresaId, LocalDateTime inicio, LocalDateTime fim,
                         String departamentoId, String ferramentaId) {
        var sql = """
                WITH usos AS (
                    SELECT u.request_count, u.input_tokens, u.output_tokens,
                           %s AS regra_aplicada, %s AS dados_obrigatorios
                    FROM ai_usage_logs u
                    LEFT JOIN approved_ai_tools a
                      ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
                    WHERE u.company_id = :empresa AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                      %s
                      %s
                )
                SELECT COALESCE(SUM(request_count), 0) AS chamadas,
                       COALESCE(SUM(CASE WHEN dados_obrigatorios THEN request_count ELSE 0 END), 0) AS chamadas_cobertas,
                       COALESCE(SUM(CASE WHEN regra_aplicada <> 'PERMITIDO' THEN request_count ELSE 0 END), 0) AS chamadas_fora,
                       COALESCE(SUM(CASE WHEN regra_aplicada <> 'PERMITIDO' AND input_tokens IS NOT NULL AND output_tokens IS NOT NULL
                           THEN input_tokens + output_tokens ELSE 0 END), 0) AS tokens_fora,
                       COALESCE(SUM(CASE WHEN regra_aplicada <> 'PERMITIDO' AND (input_tokens IS NULL OR output_tokens IS NULL)
                           THEN request_count ELSE 0 END), 0) AS chamadas_fora_sem_tokens
                FROM usos
                """.formatted(RegrasMetricasUsoSql.REGRA_POLITICA,
                RegrasMetricasUsoSql.DADOS_POLITICA_PRESENTES,
                departamentoId == null ? "" : "AND u.department_id = :departamento",
                ferramentaId == null ? "" : "AND u.ai_tool_id = :ferramenta");
        var consulta = jdbc.sql(sql).param("empresa", empresaId).param("inicio", inicio).param("fim", fim);
        if (departamentoId != null) consulta = consulta.param("departamento", departamentoId);
        if (ferramentaId != null) consulta = consulta.param("ferramenta", ferramentaId);
        return consulta.query((rs, row) -> new Resumo(rs.getLong("chamadas"), rs.getLong("chamadas_cobertas"),
                        rs.getLong("chamadas_fora"), rs.getLong("tokens_fora"),
                        rs.getLong("chamadas_fora_sem_tokens"))).single();
    }

    public record Resumo(long chamadas, long chamadasCobertas, long chamadasFora,
                         long tokensFora, long chamadasForaSemTokens) { }
}
