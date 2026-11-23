package espm.qsoftaigovernance.dashboards.infrastructure.persistence;

import espm.qsoftaigovernance.dashboards.application.ConfiguracaoLimiarRecorrencia;
import espm.qsoftaigovernance.dashboards.application.spi.ConfiguracaoLimiarRecorrenciaRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ConfiguracaoLimiarRecorrenciaJdbcRepository implements ConfiguracaoLimiarRecorrenciaRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ConfiguracaoLimiarRecorrenciaJdbcRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<ConfiguracaoLimiarRecorrencia> consultar(String empresaId) {
        return jdbc.query("""
                SELECT minimum_calls, solution_creation_cost_usd, expected_reduction_percent
                FROM recurrence_threshold_settings WHERE company_id = :empresaId
                """, new MapSqlParameterSource("empresaId", empresaId), (rs, row) ->
                new ConfiguracaoLimiarRecorrencia(rs.getInt("minimum_calls"),
                        rs.getBigDecimal("solution_creation_cost_usd"),
                        rs.getInt("expected_reduction_percent"), true)).stream().findFirst();
    }

    @Override
    public void salvar(String empresaId, String usuarioId, ConfiguracaoLimiarRecorrencia configuracao) {
        var parametros = new MapSqlParameterSource("empresaId", empresaId).addValue("usuarioId", usuarioId)
                .addValue("minimo", configuracao.minimoChamadas()).addValue("custo", configuracao.custoCriacaoUsd())
                .addValue("reducao", configuracao.reducaoEsperadaPercentual());
        jdbc.update("""
                INSERT INTO recurrence_threshold_settings (company_id, minimum_calls, solution_creation_cost_usd,
                    expected_reduction_percent, updated_at, updated_by)
                VALUES (:empresaId, :minimo, :custo, :reducao, CURRENT_TIMESTAMP, :usuarioId)
                ON CONFLICT (company_id) DO UPDATE SET minimum_calls = EXCLUDED.minimum_calls,
                    solution_creation_cost_usd = EXCLUDED.solution_creation_cost_usd,
                    expected_reduction_percent = EXCLUDED.expected_reduction_percent,
                    updated_at = CURRENT_TIMESTAMP, updated_by = EXCLUDED.updated_by
                """, parametros);
    }
}
