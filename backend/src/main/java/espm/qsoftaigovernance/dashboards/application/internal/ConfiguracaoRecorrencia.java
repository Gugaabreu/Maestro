package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ConfiguracaoRecorrencia {
    public static final int LIMIAR_PADRAO = 10;
    private final NamedParameterJdbcTemplate jdbc;
    private final EscopoEmpresaUseCase escopo;
    private final AuditarConsultaPrivilegiadaUseCase auditoria;

    public ConfiguracaoRecorrencia(NamedParameterJdbcTemplate jdbc, EscopoEmpresaUseCase escopo,
                                   AuditarConsultaPrivilegiadaUseCase auditoria) {
        this.jdbc = jdbc;
        this.escopo = escopo;
        this.auditoria = auditoria;
    }

    public Configuracao consultar(String empresaId) {
        escopo.exigirAdministracaoRecorrencia(empresaId);
        return jdbc.query("""
                SELECT minimum_calls, solution_creation_cost_usd, expected_reduction_percent
                FROM recurrence_threshold_settings WHERE company_id = :empresa
                """, new MapSqlParameterSource("empresa", empresaId), (rs, row) ->
                new Configuracao(rs.getInt("minimum_calls"), rs.getBigDecimal("solution_creation_cost_usd"),
                        rs.getBigDecimal("expected_reduction_percent"), true)).stream().findFirst()
                .orElse(new Configuracao(LIMIAR_PADRAO, null, null, false));
    }

    @Transactional
    public Configuracao salvar(String empresaId, int minimoChamadas, BigDecimal custoCriacao,
                               BigDecimal reducaoEsperada) {
        var usuarioId = escopo.exigirAdministracaoRecorrencia(empresaId);
        if (minimoChamadas < 1 || minimoChamadas > 100_000
                || (custoCriacao != null && custoCriacao.signum() < 0)
                || (custoCriacao != null && custoCriacao.compareTo(BigDecimal.valueOf(1_000_000)) > 0)
                || (reducaoEsperada != null && (reducaoEsperada.compareTo(new BigDecimal("0.01")) < 0
                || reducaoEsperada.compareTo(BigDecimal.valueOf(100)) > 0))) {
            throw new IllegalArgumentException("Verifique o limite e as premissas informadas.");
        }
        var p = new MapSqlParameterSource("empresa", empresaId).addValue("minimo", minimoChamadas)
                .addValue("custo", custoCriacao).addValue("reducao", reducaoEsperada)
                .addValue("usuario", usuarioId);
        jdbc.queryForObject("SELECT company_id FROM companies WHERE company_id = :empresa FOR UPDATE", p, String.class);
        jdbc.update("""
                INSERT INTO recurrence_threshold_settings (company_id, minimum_calls, solution_creation_cost_usd,
                    expected_reduction_percent, updated_at, updated_by)
                VALUES (:empresa, :minimo, :custo, :reducao, CURRENT_TIMESTAMP, :usuario)
                ON CONFLICT (company_id) DO UPDATE SET minimum_calls = EXCLUDED.minimum_calls,
                  solution_creation_cost_usd = EXCLUDED.solution_creation_cost_usd,
                  expected_reduction_percent = EXCLUDED.expected_reduction_percent,
                  updated_at = CURRENT_TIMESTAMP, updated_by = EXCLUDED.updated_by
                """, p);
        auditoria.registrarPermitido(usuarioId, empresaId, "ranking-recurrence-settings-update");
        return new Configuracao(minimoChamadas, custoCriacao, reducaoEsperada, true);
    }

    public record Configuracao(int minimoChamadas, BigDecimal custoCriacaoSolucaoUsd,
                               BigDecimal reducaoEsperadaPercentual, boolean configurado) {}
}
