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
            SELECT u.project_id, u.application, SUM(u.request_count) AS chamadas, COUNT(*) AS registros
            FROM ai_usage_logs u
            JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
            WHERE u.company_id = :empresa
              AND u.occurred_at >= :inicio AND u.occurred_at < :fim
              AND u.request_count > 0
              AND %s
              AND (%s) = 'PERMITIDO'
            GROUP BY u.project_id, u.application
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
                        rs.getLong("chamadas"), rs.getLong("registros")))
                .list();

        var grupos = new HashMap<Contexto, Grupo>();
        for (var grupo : gruposBrutos) {
            var contexto = new Contexto(grupo.projetoId(), grupo.aplicacao());
            grupos.merge(contexto, grupo, (anterior, atual) ->
                    new Grupo(contexto.projetoId(), contexto.aplicacao(), anterior.chamadas() + atual.chamadas(),
                            anterior.registros() + atual.registros()));
        }
        return List.copyOf(grupos.values());
    }

    @Override
    public java.util.Optional<BigDecimal> custoEstimado(String empresaId, LocalDateTime inicio, LocalDateTime fim,
                                                         int minimoChamadas) {
        var resultado = jdbc.sql("""
                WITH grupos AS (
                  SELECT u.project_id, LOWER(TRIM(u.application)) aplicacao,
                    SUM(u.request_count) chamadas,
                    COUNT(*) FILTER (WHERE (u.input_tokens > 0 AND m.input_price_usd_per_1k_tokens IS NULL)
                      OR (u.output_tokens > 0 AND m.output_price_usd_per_1k_tokens IS NULL)) sem_preco,
                    SUM((u.input_tokens * COALESCE(m.input_price_usd_per_1k_tokens, 0)
                      + u.output_tokens * COALESCE(m.output_price_usd_per_1k_tokens, 0)) / 1000.0) custo
                  FROM ai_usage_logs u
                  JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
                  JOIN ai_models m ON m.ai_tool_id = u.ai_tool_id AND m.model_id = u.model_id
                  WHERE u.company_id = :empresa AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                    AND u.request_count > 0 AND %s AND (%s) = 'PERMITIDO'
                    AND u.project_id IS NOT NULL AND TRIM(u.application) <> ''
                  GROUP BY u.project_id, LOWER(TRIM(u.application))
                ) SELECT COALESCE(SUM(chamadas), 0) chamadas, COALESCE(SUM(sem_preco), 0) sem_preco,
                         COALESCE(SUM(custo), 0) custo FROM grupos WHERE chamadas >= :minimo
                """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.REGRA_POLITICA))
                .param("empresa", empresaId).param("inicio", inicio).param("fim", fim).param("minimo", minimoChamadas)
                .query((rs, row) -> new Custo(rs.getLong("chamadas"), rs.getLong("sem_preco"), rs.getBigDecimal("custo")))
                .single();
        return resultado.chamadas == 0 || resultado.semPreco > 0
                ? java.util.Optional.empty() : java.util.Optional.of(resultado.custo);
    }

    private static String normalizarAplicacao(String valor) {
        var normalizada = NormalizarNomeOrganizacional.normalizar(valor);
        return normalizada.isEmpty() ? null : normalizada;
    }

    private record Contexto(String projetoId, String aplicacao) {}
    private record Custo(long chamadas, long semPreco, BigDecimal custo) {}
}
