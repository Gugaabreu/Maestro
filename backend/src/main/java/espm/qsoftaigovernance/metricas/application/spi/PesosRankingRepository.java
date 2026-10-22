package espm.qsoftaigovernance.metricas.application.spi;

import espm.qsoftaigovernance.metricas.application.PesosRanking;

import java.util.Optional;

public interface PesosRankingRepository {
    Optional<PesosRanking> consultar(String empresaId);

    void salvar(String empresaId, PesosRanking pesos);
}
