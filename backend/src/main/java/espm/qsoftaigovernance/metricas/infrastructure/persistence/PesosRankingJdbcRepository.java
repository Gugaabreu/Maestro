package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.spi.PesosRankingRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class PesosRankingJdbcRepository implements PesosRankingRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public PesosRankingJdbcRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Optional<PesosRanking> consultar(String empresaId) {
        return jdbc.query("""
                SELECT met03_weight, met04_weight, met09_weight
                FROM ranking_metric_weights WHERE company_id = :empresaId
                """, new MapSqlParameterSource("empresaId", empresaId), (rs, row) -> new PesosRanking(
                rs.getInt("met03_weight"), rs.getInt("met04_weight"), rs.getInt("met09_weight"), true
        )).stream().findFirst();
    }

    @Override
    public void salvar(String empresaId, PesosRanking pesos) {
        var parametros = new MapSqlParameterSource("empresaId", empresaId)
                .addValue("met03", pesos.met03()).addValue("met04", pesos.met04()).addValue("met09", pesos.met09());
        jdbc.queryForObject("SELECT company_id FROM companies WHERE company_id = :empresaId FOR UPDATE",
                parametros, String.class);
        var atualizados = jdbc.update("""
                UPDATE ranking_metric_weights SET met03_weight = :met03, met04_weight = :met04, met09_weight = :met09
                WHERE company_id = :empresaId
                """, parametros);
        if (atualizados == 0) {
            jdbc.update("""
                    INSERT INTO ranking_metric_weights (company_id, met03_weight, met04_weight, met09_weight)
                    VALUES (:empresaId, :met03, :met04, :met09)
                    """, parametros);
        }
    }
}
