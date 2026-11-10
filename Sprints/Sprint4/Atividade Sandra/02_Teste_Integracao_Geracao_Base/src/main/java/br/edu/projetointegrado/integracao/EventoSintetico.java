package br.edu.projetointegrado.integracao;

import java.time.LocalDateTime;

/** Registro sintético exportado para o CSV da demonstração. */
public record EventoSintetico(
        String companyId,
        String processId,
        String caseId,
        String activity,
        int sequence,
        LocalDateTime timestamp,
        String source
) {
}
