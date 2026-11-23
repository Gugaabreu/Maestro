package espm.qsoftaigovernance.metricas.application;

import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Evidências internas do histórico consolidado, com a política da MET-09 aplicada. */
public interface ConsultarUsoRecorrente {

    List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo);

    /** Estimativa só existe quando todo registro do contexto possui preços completos no catálogo. */
    default Optional<BigDecimal> custoEstimado(String empresaId, LocalDateTime inicioInclusivo,
                                                LocalDateTime fimExclusivo, int minimoChamadas) {
        return Optional.empty();
    }

    record Grupo(String projetoId, String aplicacao, long chamadas, long registros) {

        public boolean possuiContexto() {
            return projetoId != null && aplicacao != null;
        }
    }
}
