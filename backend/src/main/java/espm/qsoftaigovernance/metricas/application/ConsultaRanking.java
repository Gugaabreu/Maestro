package espm.qsoftaigovernance.metricas.application;

import java.time.LocalDateTime;

/** Filtros permitidos para o ranking; o fim do período é exclusivo. */
public record ConsultaRanking(
        LocalDateTime inicioInclusivo,
        LocalDateTime fimExclusivo,
        String departamentoId
) { }
