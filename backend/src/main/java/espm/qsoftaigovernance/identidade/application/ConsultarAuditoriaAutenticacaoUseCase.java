package espm.qsoftaigovernance.identidade.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Consulta técnica e paginada da trilha de autenticação. */
public interface ConsultarAuditoriaAutenticacaoUseCase {

    Pagina consultar(Filtro filtro);

    enum TipoEvento {
        LOGIN,
        REFRESH,
        LOGOUT,
        REVOCATION,
        AUTHORIZATION
    }

    enum ResultadoEvento {
        SUCCESS,
        FAILURE,
        BLOCKED,
        REVOKED,
        DENIED
    }

    record Filtro(
            String tenantId,
            String usuarioId,
            TipoEvento tipo,
            ResultadoEvento resultado,
            int pagina,
            int tamanho
    ) {
    }

    record Evento(
            UUID id,
            String tenantId,
            String empresaAlvoId,
            String usuarioId,
            String email,
            TipoEvento tipo,
            ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
    }

    record Pagina(
            List<Evento> itens,
            int pagina,
            int tamanho,
            long totalElementos,
            int totalPaginas
    ) {

        public Pagina {
            itens = List.copyOf(itens);
        }
    }
}
