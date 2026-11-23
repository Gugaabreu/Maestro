package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import espm.qsoftaigovernance.organizacao.application.NormalizarNomeOrganizacional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;

@Repository
public class UsoRecorrenteRepositoryJdbc implements ConsultarUsoRecorrente {

    private static final String CONSULTA = """
            SELECT u.project_id, u.application, SUM(u.request_count) AS chamadas, COUNT(*) AS registros,
                   CASE WHEN demo.company_id IS NOT NULL AND LEFT(p.project_name, 12) = 'DEMO-SUI399:'
                        THEN BTRIM(SUBSTRING(p.project_name FROM 13)) ELSE NULL END AS rotulo_demonstracao,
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
            LEFT JOIN ai_models m ON m.ai_tool_id = u.ai_tool_id AND m.model_id = u.model_id
            LEFT JOIN projects p ON p.company_id = u.company_id AND p.project_id = u.project_id
            LEFT JOIN demo_tenants demo ON demo.company_id = u.company_id
            WHERE u.company_id = :empresa
              AND u.occurred_at >= :inicio AND u.occurred_at < :fim
              AND u.request_count > 0
              AND %s
              AND (%s) = 'PERMITIDO'
            GROUP BY u.project_id, u.application, p.project_name, demo.company_id
            """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.REGRA_POLITICA);

    private final JdbcClient jdbc;

    public UsoRecorrenteRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) {
        var gruposBrutos = jdbc.sql(CONSULTA).param("empresa", empresaId)
                .param("inicio", inicioInclusivo).param("fim", fimExclusivo)
                .query((rs, row) -> new Grupo(rs.getString("project_id"), normalizarAplicacao(rs.getString("application")),
                        rs.getLong("chamadas"), rs.getLong("registros"), rs.getBigDecimal("custo_estimado_usd"),
                        rs.getLong("registros_sem_preco"), rs.getString("rotulo_demonstracao")))
                .list();

        var grupos = new HashMap<Contexto, Grupo>();
        for (var grupo : gruposBrutos) {
            var contexto = new Contexto(grupo.projetoId(), grupo.aplicacao());
            grupos.merge(contexto, grupo, (anterior, atual) ->
                    new Grupo(contexto.projetoId(), contexto.aplicacao(), anterior.chamadas() + atual.chamadas(),
                            anterior.registros() + atual.registros(), anterior.custoEstimadoUsd().add(atual.custoEstimadoUsd()),
                            anterior.registrosSemPreco() + atual.registrosSemPreco(),
                            anterior.rotuloDemonstracao() != null ? anterior.rotuloDemonstracao()
                                    : atual.rotuloDemonstracao()));
        }
        return List.copyOf(grupos.values());
    }

    private static String normalizarAplicacao(String valor) {
        var normalizada = NormalizarNomeOrganizacional.normalizar(valor);
        return normalizada.isEmpty() ? null : normalizada;
    }

    private record Contexto(String projetoId, String aplicacao) {}
}
