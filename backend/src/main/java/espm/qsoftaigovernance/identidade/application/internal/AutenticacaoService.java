package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.AutenticacaoInvalidaException;
import espm.qsoftaigovernance.identidade.application.AutenticacaoUseCase;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase;
import espm.qsoftaigovernance.identidade.application.spi.AutenticacaoRepository;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
import espm.qsoftaigovernance.identidade.application.spi.VerificadorSenha;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.BLOCKED;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.FAILURE;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.REVOKED;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento.SUCCESS;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.LOGIN;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.LOGOUT;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.REFRESH;
import static espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento.REVOCATION;

/** Coordena autenticação, proteção de login e sua trilha técnica de auditoria. */
@Service
public class AutenticacaoService implements AutenticacaoUseCase, ConsultarAuditoriaAutenticacaoUseCase {

    private static final int MAX_SENHA_BYTES = 72;
    private static final int MAX_ORIGEM_CARACTERES = 128;
    private static final String SENHA_COMPARACAO_INVALIDA = "credencial-fora-do-contrato";
    private static final String ORIGEM_DESCONHECIDA = "unknown";

    private final AutenticacaoRepository repository;
    private final TokenProvider tokenProvider;
    private final VerificadorSenha verificadorSenha;
    private final Clock clock;
    private final int maxTentativas;
    private final Duration janelaTentativas;
    private final Duration duracaoBloqueio;

    public AutenticacaoService(
            AutenticacaoRepository repository,
            TokenProvider tokenProvider,
            VerificadorSenha verificadorSenha,
            Clock clock,
            @Value("${auth.login-protection.max-failed-attempts}") int maxTentativas,
            @Value("${auth.login-protection.failure-window}") Duration janelaTentativas,
            @Value("${auth.login-protection.lock-duration}") Duration duracaoBloqueio
    ) {
        this.repository = Objects.requireNonNull(repository);
        this.tokenProvider = Objects.requireNonNull(tokenProvider);
        this.verificadorSenha = Objects.requireNonNull(verificadorSenha);
        this.clock = Objects.requireNonNull(clock);
        if (maxTentativas < 1) {
            throw new IllegalArgumentException("O limiar de falhas de login deve ser positivo");
        }
        this.maxTentativas = maxTentativas;
        this.janelaTentativas = validarDuracao(janelaTentativas, "A janela de falhas");
        this.duracaoBloqueio = validarDuracao(duracaoBloqueio, "A duração do bloqueio");
    }

    @Override
    @Transactional(noRollbackFor = AutenticacaoInvalidaException.class)
    public Sessao autenticar(Credenciais credenciais, String origem) {
        validarCredenciais(credenciais);
        var emailNormalizado = normalizarEmail(credenciais.email());
        var agora = clock.instant();
        var usuario = repository.buscarUsuarioPorEmailParaAtualizacao(emailNormalizado);
        rejeitarSeBloqueado(usuario, emailNormalizado, origem, agora);
        var senha = verificarSenha(credenciais.senha(), usuario);

        if (!podeAutenticar(usuario, senha)) {
            registrarFalhaAutenticacao(usuario, emailNormalizado, origem, agora);
            throw new AutenticacaoInvalidaException();
        }

        var conta = usuario.orElseThrow();
        repository.limparProtecaoLogin(conta.id());
        registrarEvento(conta, emailNormalizado, LOGIN, SUCCESS, origem, agora);
        return criarSessao(conta, agora);
    }

    private static void validarCredenciais(Credenciais credenciais) {
        if (credenciais == null || credenciais.email() == null || credenciais.senha() == null) {
            throw new AutenticacaoInvalidaException();
        }
    }

    private void rejeitarSeBloqueado(
            java.util.Optional<AutenticacaoRepository.Usuario> usuario,
            String email, String origem, Instant agora
    ) {
        if (usuario.filter(conta -> conta.estaBloqueadoEm(agora)).isPresent()) {
            registrarEvento(usuario.orElseThrow(), email, LOGIN, BLOCKED, origem, agora);
            throw new AutenticacaoInvalidaException();
        }
    }

    private ResultadoSenha verificarSenha(
            String senha, java.util.Optional<AutenticacaoRepository.Usuario> usuario
    ) {
        var dentroDoLimite = senha.getBytes(StandardCharsets.UTF_8).length <= MAX_SENHA_BYTES;
        var valorComparado = dentroDoLimite ? senha : SENHA_COMPARACAO_INVALIDA;
        var corresponde = verificadorSenha.corresponde(
                valorComparado, usuario.map(AutenticacaoRepository.Usuario::senhaHash).orElse(null)
        );
        return new ResultadoSenha(dentroDoLimite, corresponde);
    }

    private static boolean podeAutenticar(
            java.util.Optional<AutenticacaoRepository.Usuario> usuario, ResultadoSenha senha
    ) {
        return usuario.isPresent()
                && usuario.orElseThrow().ativo()
                && senha.corresponde()
                && senha.dentroDoLimite();
    }

    private void registrarFalhaAutenticacao(
            java.util.Optional<AutenticacaoRepository.Usuario> usuario,
            String email, String origem, Instant agora
    ) {
        var bloqueioCriado = usuario.filter(AutenticacaoRepository.Usuario::ativo)
                .map(conta -> registrarFalha(conta, agora))
                .orElse(false);
        registrarEvento(usuario.orElse(null), email, LOGIN, FAILURE, origem, agora);
        if (bloqueioCriado) {
            registrarEvento(usuario.orElseThrow(), email, LOGIN, BLOCKED, origem, agora);
        }
    }

    @Override
    @Transactional(noRollbackFor = AutenticacaoInvalidaException.class)
    public Sessao renovar(String refreshToken, String origem) {
        var hash = calcularHash(refreshToken);
        var agora = clock.instant();
        var tokenEncontrado = repository.buscarRefreshTokenParaAtualizacao(hash);
        if (tokenEncontrado.isEmpty()
                || !tokenEncontrado.orElseThrow().estaAtivoEm(agora)
                || !tokenEncontrado.orElseThrow().usuario().ativo()) {
            registrarEvento(tokenEncontrado.map(AutenticacaoRepository.RefreshToken::usuario).orElse(null),
                    null, REFRESH, FAILURE, origem, agora);
            throw new AutenticacaoInvalidaException();
        }

        var tokenAtual = tokenEncontrado.orElseThrow();
        repository.revogarRefreshToken(tokenAtual.id(), agora);
        registrarEvento(tokenAtual.usuario(), null, REVOCATION, REVOKED, origem, agora);
        var sessao = criarSessao(tokenAtual.usuario(), agora);
        registrarEvento(tokenAtual.usuario(), null, REFRESH, SUCCESS, origem, agora);
        return sessao;
    }

    @Override
    @Transactional
    public void encerrar(String refreshToken, String origem) {
        var hash = calcularHash(refreshToken);
        var agora = clock.instant();
        var tokenEncontrado = repository.buscarRefreshTokenParaAtualizacao(hash);
        if (tokenEncontrado.isEmpty() || tokenEncontrado.orElseThrow().revogadoEm() != null) {
            registrarEvento(tokenEncontrado.map(AutenticacaoRepository.RefreshToken::usuario).orElse(null),
                    null, LOGOUT, FAILURE, origem, agora);
            return;
        }

        var tokenAtual = tokenEncontrado.orElseThrow();
        repository.revogarRefreshToken(tokenAtual.id(), agora);
        registrarEvento(tokenAtual.usuario(), null, REVOCATION, REVOKED, origem, agora);
        registrarEvento(tokenAtual.usuario(), null, LOGOUT, SUCCESS, origem, agora);
    }

    @Override
    @Transactional(readOnly = true)
    public Pagina consultar(Filtro filtro) {
        return repository.consultarEventos(Objects.requireNonNull(filtro));
    }

    private Sessao criarSessao(AutenticacaoRepository.Usuario usuario, Instant agora) {
        var accessToken = tokenProvider.emitirAccessToken(usuario.id(), usuario.empresaId(), usuario.papel(), agora);
        var refreshToken = tokenProvider.gerarRefreshToken(agora);

        repository.salvarRefreshToken(
                UUID.randomUUID(), usuario.id(), refreshToken.hash(), agora, refreshToken.expiraEm()
        );

        return new Sessao(
                accessToken.valor(), refreshToken.valor(), accessToken.expiraEm(), refreshToken.expiraEm()
        );
    }

    private String calcularHash(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank() || refreshToken.length() > 512) {
            throw new AutenticacaoInvalidaException();
        }
        return tokenProvider.calcularHashRefreshToken(refreshToken);
    }

    private boolean registrarFalha(AutenticacaoRepository.Usuario usuario, Instant agora) {
        var dentroDaJanela = usuario.bloqueadoAte() == null
                && usuario.janelaFalhasIniciadaEm() != null
                && agora.isBefore(usuario.janelaFalhasIniciadaEm().plus(janelaTentativas));
        var inicioJanela = dentroDaJanela ? usuario.janelaFalhasIniciadaEm() : agora;
        var tentativas = dentroDaJanela ? usuario.tentativasFalhas() + 1 : 1;
        var bloqueadoAte = tentativas >= maxTentativas ? agora.plus(duracaoBloqueio) : null;
        repository.atualizarProtecaoLogin(usuario.id(), tentativas, inicioJanela, bloqueadoAte);
        return bloqueadoAte != null;
    }

    private void registrarEvento(
            AutenticacaoRepository.Usuario usuario,
            String email,
            TipoEvento tipo,
            ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
        repository.registrarEventoAutenticacao(
                UUID.randomUUID(),
                usuario == null ? null : usuario.id(),
                usuario == null ? null : usuario.empresaId(),
                email == null && usuario != null ? usuario.emailNormalizado() : email,
                tipo,
                resultado,
                normalizarOrigem(origem),
                ocorridoEm
        );
    }

    private static String normalizarEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String normalizarOrigem(String origem) {
        if (origem == null || origem.isBlank()) {
            return ORIGEM_DESCONHECIDA;
        }
        var normalizada = origem.strip();
        return normalizada.length() <= MAX_ORIGEM_CARACTERES
                ? normalizada
                : normalizada.substring(0, MAX_ORIGEM_CARACTERES);
    }

    private static Duration validarDuracao(Duration duracao, String nome) {
        if (duracao == null || duracao.isZero() || duracao.isNegative()) {
            throw new IllegalArgumentException(nome + " deve ser positiva");
        }
        return duracao;
    }

    private record ResultadoSenha(boolean dentroDoLimite, boolean corresponde) {
    }
}
