package espm.qsoftaigovernance.metricas.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Evidências internas do histórico consolidado, com a política da MET-09 aplicada. */
public interface ConsultarUsoRecorrente {

    List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo);

    record Grupo(String projetoId, String aplicacao, long chamadas, long registros,
                 BigDecimal custoEstimadoUsd, long registrosSemPreco, String rotuloDemonstracao,
                 String ferramentaPredominante, String modeloPredominante, String departamentos,
                 long pessoasDistintas, BigDecimal tokensEntradaMedios, BigDecimal tokensSaidaMedios) {

        public boolean possuiContexto() {
            return projetoId != null && aplicacao != null;
        }
    }
}
