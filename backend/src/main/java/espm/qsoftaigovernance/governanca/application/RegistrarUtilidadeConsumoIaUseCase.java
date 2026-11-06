package espm.qsoftaigovernance.governanca.application;

import java.time.LocalDateTime;

public interface RegistrarUtilidadeConsumoIaUseCase {
    AvaliacaoUtilidade registrar(String usageId, int nota);

    record AvaliacaoUtilidade(String usageId, int nota, LocalDateTime avaliadoEm) { }
}
