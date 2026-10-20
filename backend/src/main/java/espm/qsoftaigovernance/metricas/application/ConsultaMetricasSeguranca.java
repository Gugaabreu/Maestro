package espm.qsoftaigovernance.metricas.application;

import java.time.LocalDateTime;

/** Filtros do cálculo de MET-09 e MET-10. O fim do período é exclusivo. */
public record ConsultaMetricasSeguranca(
        LocalDateTime inicioInclusivo,
        LocalDateTime fimExclusivo,
        String ferramentaId,
        String departamentoId,
        String funcionarioId
) {
    public ConsultaMetricasSeguranca(
            LocalDateTime inicioInclusivo,
            LocalDateTime fimExclusivo,
            String ferramentaId,
            String departamentoId
    ) {
        this(inicioInclusivo, fimExclusivo, ferramentaId, departamentoId, null);
    }
}
