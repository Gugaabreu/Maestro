package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.AuditarAutorizacaoUseCase;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.spi.AutenticacaoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.DENIED;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.SUCCESS;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.AUTHORIZATION;

@Service
public class AuditarAutorizacaoService implements AuditarAutorizacaoUseCase, AuditarConsultaPrivilegiadaUseCase {

    private static final int TAMANHO_MAXIMO_ORIGEM = 128;
    private final AutenticacaoRepository repository;
    private final Clock clock;

    public AuditarAutorizacaoService(AutenticacaoRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarNegado(String usuarioId, String empresaId, String origem) {
        registrar(usuarioId, empresaId, null, origem, DENIED);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarNegado(
            String usuarioId, String empresaAutenticadaId, String empresaAlvoId, String origem
    ) {
        registrar(usuarioId, empresaAutenticadaId, empresaAlvoId, origem, DENIED);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarPermitido(String usuarioId, String empresaId, String origem) {
        registrar(usuarioId, empresaId, empresaId, origem, SUCCESS);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarPermitido(
            String usuarioId, String empresaAutenticadaId, String empresaAlvoId, String origem
    ) {
        registrar(usuarioId, empresaAutenticadaId, empresaAlvoId, origem, SUCCESS);
    }

    private void registrar(
            String usuarioId,
            String empresaAutenticadaId,
            String empresaAlvoId,
            String origem,
            espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento resultado
    ) {
        var origemSegura = origem == null || origem.isBlank() ? "authorization" : origem;
        if (origemSegura.length() > TAMANHO_MAXIMO_ORIGEM) {
            origemSegura = origemSegura.substring(0, TAMANHO_MAXIMO_ORIGEM);
        }
        repository.registrarEventoAutenticacao(
                UUID.randomUUID(), usuarioId, empresaAutenticadaId, empresaAlvoId, null,
                AUTHORIZATION, resultado, origemSegura, clock.instant()
        );
    }
}
