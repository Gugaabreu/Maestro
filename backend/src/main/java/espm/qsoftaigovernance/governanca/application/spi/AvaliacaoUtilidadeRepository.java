package espm.qsoftaigovernance.governanca.application.spi;

import espm.qsoftaigovernance.governanca.application.RegistrarUtilidadeConsumoIaUseCase.AvaliacaoUtilidade;

import java.time.LocalDateTime;

public interface AvaliacaoUtilidadeRepository {
    SituacaoRegistro consultarSituacao(String usageId, String empresaId, String colaboradorId);

    AvaliacaoUtilidade inserir(String usageId, int nota, LocalDateTime avaliadoEm);

    enum SituacaoRegistro { ELEGIVEL, INELEGIVEL, NAO_ENCONTRADO }
}
