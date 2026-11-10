package br.edu.projetointegrado.unitario;

import java.time.LocalDateTime;

/** Um evento sintético pertencente a um caso de processo. */
public record EventoProcesso(
        String companyId,
        String processId,
        String caseId,
        String activity,
        int sequence,
        LocalDateTime timestamp
) {
}
