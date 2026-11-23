package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import espm.qsoftaigovernance.organizacao.application.NormalizarNomeOrganizacional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

@Repository
public class UsoRecorrenteRepositoryJdbc implements ConsultarUsoRecorrente {

    private static final String CONSULTA = """
            SELECT u.project_id, LOWER(BTRIM(REPLACE(u.application, CHAR(9), ' '))) AS application, SUM(u.request_count) AS chamadas, COUNT(*) AS registros,
                   CASE WHEN demo.company_id IS NOT NULL AND LEFT(p.project_name, 12) = 'DEMO-SUI399:'
                        THEN BTRIM(SUBSTRING(p.project_name FROM 13)) ELSE NULL END AS rotulo_demonstracao,
                   (ARRAY_AGG(t.tool_name ORDER BY u.request_count DESC, t.tool_name, m.model_name))[1] AS ferramenta_predominante,
                   (ARRAY_AGG(m.model_name ORDER BY u.request_count DESC, t.tool_name, m.model_name))[1] AS modelo_predominante,
                   STRING_AGG(DISTINCT d.department_name, ', ' ORDER BY d.department_name) AS departamentos,
                   COUNT(DISTINCT u.employee_id) AS pessoas_distintas,
                   SUM(u.input_tokens) / NULLIF(SUM(u.request_count), 0) AS tokens_entrada_medios,
                   SUM(u.output_tokens) / NULLIF(SUM(u.request_count), 0) AS tokens_saida_medios,
                   COUNT(*) FILTER (WHERE u.input_tokens IS NULL OR u.output_tokens IS NULL
                     OR (u.input_tokens > 0 AND m.input_price_usd_per_1k_tokens IS NULL)
                     OR (u.output_tokens > 0 AND m.output_price_usd_per_1k_tokens IS NULL)) AS registros_sem_preco,
                   SUM(CASE WHEN u.input_tokens IS NULL OR u.output_tokens IS NULL
                          OR (u.input_tokens > 0 AND m.input_price_usd_per_1k_tokens IS NULL)
                          OR (u.output_tokens > 0 AND m.output_price_usd_per_1k_tokens IS NULL) THEN 0
                       ELSE (u.input_tokens * COALESCE(m.input_price_usd_per_1k_tokens, 0)
                           + u.output_tokens * COALESCE(m.output_price_usd_per_1k_tokens, 0)) / 1000.0 END) AS custo_estimado_usd
            FROM ai_usage_logs u
            JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
            JOIN ai_tools t ON t.ai_tool_id = u.ai_tool_id
            LEFT JOIN departments d ON d.company_id = u.company_id AND d.department_id = u.department_id
            LEFT JOIN ai_models m ON m.ai_tool_id = u.ai_tool_id AND m.model_id = u.model_id
            LEFT JOIN projects p ON p.company_id = u.company_id AND p.project_id = u.project_id
            LEFT JOIN demo_tenants demo ON demo.company_id = u.company_id
            WHERE u.company_id = :empresa
              AND u.occurred_at >= :inicio AND u.occurred_at < :fim
              AND u.request_count > 0
              AND %s
              AND (%s) = 'PERMITIDO'
            GROUP BY u.project_id, LOWER(BTRIM(REPLACE(u.application, CHAR(9), ' '))), p.project_name, demo.company_id
            """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.REGRA_POLITICA);

    private final JdbcClient jdbc;

    public UsoRecorrenteRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) {
        return jdbc.sql(CONSULTA).param("empresa", empresaId)
                .param("inicio", inicioInclusivo).param("fim", fimExclusivo)
                .query((rs, row) -> new Grupo(rs.getString("project_id"), normalizarAplicacao(rs.getString("application")),
                        rs.getLong("chamadas"), rs.getLong("registros"), rs.getBigDecimal("custo_estimado_usd"),
                        rs.getLong("registros_sem_preco"), rs.getString("rotulo_demonstracao"),
                        rs.getString("ferramenta_predominante"), rs.getString("modelo_predominante"),
                        rs.getString("departamentos"), rs.getLong("pessoas_distintas"),
                        rs.getBigDecimal("tokens_entrada_medios"), rs.getBigDecimal("tokens_saida_medios")))
                .list();
    }

    private static String normalizarAplicacao(String valor) {
        var normalizada = NormalizarNomeOrganizacional.normalizar(valor);
        return normalizada.isEmpty() ? null : normalizada;
    }

}
