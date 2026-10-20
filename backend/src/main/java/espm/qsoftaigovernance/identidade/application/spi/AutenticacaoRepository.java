package espm.qsoftaigovernance.identidade.application.spi;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Porta de persistência de usuários e sessões renováveis. */
public interface AutenticacaoRepository {

    Optional<Usuario> buscarUsuarioPorEmailParaAtualizacao(String emailNormalizado);

    Optional<RefreshToken> buscarRefreshTokenParaAtualizacao(String tokenHash);

    void salvarRefreshToken(UUID id, String usuarioId, String tokenHash, Instant criadoEm, Instant expiraEm);

    void revogarRefreshToken(UUID id, Instant revogadoEm);

    void atualizarProtecaoLogin(
            String usuarioId,
            int tentativasFalhas,
            Instant janelaFalhasIniciadaEm,
            Instant bloqueadoAte
    );

    void limparProtecaoLogin(String usuarioId);

    void registrarEventoAutenticacao(
            UUID id,
            String usuarioId,
            String tenantId,
            String emailNormalizado,
            ConsultarAuditoriaAutenticacaoUseCase.TipoEvento tipo,
            ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    );

    default void registrarEventoAutenticacao(
            UUID id,
            String usuarioId,
            String tenantId,
            String empresaAlvoId,
            String emailNormalizado,
            ConsultarAuditoriaAutenticacaoUseCase.TipoEvento tipo,
            ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
        registrarEventoAutenticacao(
                id, usuarioId, tenantId, emailNormalizado, tipo, resultado, origem, ocorridoEm
        );
    }

    ConsultarAuditoriaAutenticacaoUseCase.Pagina consultarEventos(
            ConsultarAuditoriaAutenticacaoUseCase.Filtro filtro
    );

    record Usuario(
            String id,
            String empresaId,
            String emailNormalizado,
            String senhaHash,
            boolean ativo,
            PapelAcesso papel,
            int tentativasFalhas,
            Instant janelaFalhasIniciadaEm,
            Instant bloqueadoAte
    ) {

        public boolean estaBloqueadoEm(Instant instante) {
            return bloqueadoAte != null && bloqueadoAte.isAfter(instante);
        }
    }

    record RefreshToken(UUID id, Usuario usuario, Instant expiraEm, Instant revogadoEm) {

        public boolean estaAtivoEm(Instant instante) {
            return revogadoEm == null && expiraEm.isAfter(instante);
        }
    }

}
