package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.Evento;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.Filtro;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.Pagina;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento;
import espm.qsoftaigovernance.identidade.application.spi.AutenticacaoRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Adaptador JPA do estado necessário ao ciclo de autenticação. */
@Repository
public class AutenticacaoRepositoryJpa implements AutenticacaoRepository {

    private final UsuarioAutenticacaoSpringDataRepository usuarios;
    private final RefreshTokenSpringDataRepository refreshTokens;
    private final EventoAutenticacaoSpringDataRepository eventos;
    private final EntityManager entityManager;

    public AutenticacaoRepositoryJpa(
            UsuarioAutenticacaoSpringDataRepository usuarios,
            RefreshTokenSpringDataRepository refreshTokens,
            EventoAutenticacaoSpringDataRepository eventos,
            EntityManager entityManager
    ) {
        this.usuarios = Objects.requireNonNull(usuarios);
        this.refreshTokens = Objects.requireNonNull(refreshTokens);
        this.eventos = Objects.requireNonNull(eventos);
        this.entityManager = Objects.requireNonNull(entityManager);
    }

    @Override
    public Optional<Usuario> buscarUsuarioPorEmailParaAtualizacao(String emailNormalizado) {
        return usuarios.buscarPorEmailParaAtualizacao(emailNormalizado).map(this::mapearUsuario);
    }

    @Override
    public Optional<RefreshToken> buscarRefreshTokenParaAtualizacao(String tokenHash) {
        return refreshTokens.buscarPorHashParaAtualizacao(tokenHash).map(token -> new RefreshToken(
                token.getId(),
                mapearUsuario(token.getUsuario()),
                token.getExpiraEm(),
                token.getRevogadoEm()
        ));
    }

    @Override
    public void salvarRefreshToken(
            UUID id,
            String usuarioId,
            String tokenHash,
            Instant criadoEm,
            Instant expiraEm
    ) {
        refreshTokens.save(new RefreshTokenJpaEntity(
                id,
                entityManager.getReference(UsuarioAutenticacaoJpaEntity.class, usuarioId),
                tokenHash,
                criadoEm,
                expiraEm
        ));
    }

    @Override
    public void revogarRefreshToken(UUID id, Instant revogadoEm) {
        refreshTokens.findById(id).orElseThrow().revogar(revogadoEm);
    }

    @Override
    public void atualizarProtecaoLogin(
            String usuarioId,
            int tentativasFalhas,
            Instant janelaFalhasIniciadaEm,
            Instant bloqueadoAte
    ) {
        usuarios.findById(usuarioId).orElseThrow()
                .atualizarProtecaoLogin(tentativasFalhas, janelaFalhasIniciadaEm, bloqueadoAte);
    }

    @Override
    public void limparProtecaoLogin(String usuarioId) {
        usuarios.findById(usuarioId).orElseThrow().limparProtecaoLogin();
    }

    @Override
    public void registrarEventoAutenticacao(
            UUID id,
            String usuarioId,
            String tenantId,
            String emailNormalizado,
            TipoEvento tipo,
            ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
        eventos.save(new EventoAutenticacaoJpaEntity(
                id, usuarioId, tenantId, null, emailNormalizado, tipo, resultado, origem, ocorridoEm
        ));
    }

    @Override
    public void registrarEventoAutenticacao(
            UUID id,
            String usuarioId,
            String tenantId,
            String empresaAlvoId,
            String emailNormalizado,
            TipoEvento tipo,
            ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
        eventos.save(new EventoAutenticacaoJpaEntity(
                id, usuarioId, tenantId, empresaAlvoId, emailNormalizado,
                tipo, resultado, origem, ocorridoEm
        ));
    }

    @Override
    public Pagina consultarEventos(Filtro filtro) {
        var pagina = eventos.consultar(
                filtro.tenantId(), filtro.usuarioId(), filtro.tipo(), filtro.resultado(),
                PageRequest.of(filtro.pagina(), filtro.tamanho())
        );
        var itens = pagina.getContent().stream()
                .map(evento -> new Evento(
                        evento.getId(), evento.getTenantId(), evento.getEmpresaAlvoId(), evento.getUsuarioId(),
                        evento.getEmailNormalizado(), evento.getTipo(), evento.getResultado(),
                        evento.getOrigem(), evento.getOcorridoEm()
                ))
                .toList();
        return new Pagina(
                itens, pagina.getNumber(), pagina.getSize(), pagina.getTotalElements(), pagina.getTotalPages()
        );
    }

    private Usuario mapearUsuario(UsuarioAutenticacaoJpaEntity usuario) {
        return new Usuario(
                usuario.getId(),
                usuario.getEmpresaId(),
                usuario.getEmailNormalizado(),
                usuario.getSenhaHash(),
                usuarios.estaEfetivamenteAtivo(usuario.getId()),
                usuario.getPapel(),
                usuario.getTentativasFalhas(),
                usuario.getJanelaFalhasIniciadaEm(),
                usuario.getBloqueadoAte()
        );
    }
}
