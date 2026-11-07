package espm.qsoftaigovernance.governanca.infrastructure.persistence;

import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeDuplicadaException;
import espm.qsoftaigovernance.governanca.application.RegistrarUtilidadeConsumoIaUseCase.AvaliacaoUtilidade;
import espm.qsoftaigovernance.governanca.application.spi.AvaliacaoUtilidadeRepository;
import espm.qsoftaigovernance.governanca.domain.StatusConsumoIa;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public class AvaliacaoUtilidadeRepositoryJdbc implements AvaliacaoUtilidadeRepository {
    private final JdbcClient jdbc;

    public AvaliacaoUtilidadeRepositoryJdbc(JdbcClient jdbc) { this.jdbc = jdbc; }

    @Override
    public SituacaoRegistro consultarSituacao(String usageId, String empresaId, String colaboradorId) {
        return jdbc.sql("""
                SELECT request_status, request_count FROM ai_usage_logs
                WHERE usage_id = :usageId AND company_id = :empresaId AND employee_id = :colaboradorId
                """)
                .param("usageId", usageId).param("empresaId", empresaId).param("colaboradorId", colaboradorId)
                .query((rs, row) -> sucesso(rs.getString("request_status"))
                        && rs.getInt("request_count") > 0 ? SituacaoRegistro.ELEGIVEL : SituacaoRegistro.INELEGIVEL)
                .optional().orElse(SituacaoRegistro.NAO_ENCONTRADO);
    }

    @Override
    public AvaliacaoUtilidade inserir(String usageId, int nota, LocalDateTime avaliadoEm) {
        try {
            jdbc.sql("INSERT INTO ai_usage_feedback (usage_id, usefulness_score, rated_at) VALUES (?, ?, ?)")
                    .params(usageId, nota, avaliadoEm).update();
            return new AvaliacaoUtilidade(usageId, nota, avaliadoEm);
        } catch (DuplicateKeyException exception) {
            throw new AvaliacaoUtilidadeDuplicadaException(exception);
        }
    }

    private static boolean sucesso(String status) {
        try {
            return StatusConsumoIa.de(status) == StatusConsumoIa.SUCESSO;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
