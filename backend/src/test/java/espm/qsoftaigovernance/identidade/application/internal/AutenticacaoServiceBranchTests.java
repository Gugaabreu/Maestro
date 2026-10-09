package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.AutenticacaoInvalidaException;
import espm.qsoftaigovernance.identidade.application.AutenticacaoUseCase.Credenciais;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.spi.AutenticacaoRepository;
import espm.qsoftaigovernance.identidade.application.spi.TokenProvider;
import espm.qsoftaigovernance.identidade.application.spi.VerificadorSenha;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AutenticacaoServiceBranchTests {

    private static final Instant AGORA = Instant.parse("2026-10-09T12:00:00Z");
    private AutenticacaoRepository repository;
    private TokenProvider tokens;
    private VerificadorSenha senhas;
    private AutenticacaoService service;

    @BeforeEach
    void preparar() {
        repository = mock(AutenticacaoRepository.class);
        tokens = mock(TokenProvider.class);
        senhas = mock(VerificadorSenha.class);
        service = new AutenticacaoService(
                repository, tokens, senhas, Clock.fixed(AGORA, ZoneOffset.UTC),
                3, Duration.ofMinutes(10), Duration.ofMinutes(30)
        );
    }

    @Test
    void construtorRejeitaConfiguracoesInvalidas() {
        assertThatThrownBy(() -> novo(0, Duration.ofMinutes(1), Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> novo(1, null, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> novo(1, Duration.ZERO, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> novo(1, Duration.ofMinutes(1), Duration.ofSeconds(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void loginRejeitaCredenciaisAusentes() {
        assertThatThrownBy(() -> service.autenticar(null, null))
                .isInstanceOf(AutenticacaoInvalidaException.class);
        assertThatThrownBy(() -> service.autenticar(new Credenciais(null, "senha"), null))
                .isInstanceOf(AutenticacaoInvalidaException.class);
        assertThatThrownBy(() -> service.autenticar(new Credenciais("a@b.com", null), null))
                .isInstanceOf(AutenticacaoInvalidaException.class);
    }

    @Test
    void loginNormalizaEmailECriaSessao() {
        var usuario = usuario(true, 0, null, null);
        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario));
        when(senhas.corresponde("senha", "hash")).thenReturn(true);
        when(tokens.emitirAccessToken("u1", "e1", PapelAcesso.COLLABORATOR, AGORA))
                .thenReturn(new TokenProvider.AccessToken("access", AGORA.plusSeconds(300)));
        when(tokens.gerarRefreshToken(AGORA))
                .thenReturn(new TokenProvider.RefreshToken("refresh", "refresh-hash", AGORA.plusSeconds(600)));

        var sessao = service.autenticar(new Credenciais("  PESSOA@EXAMPLE.COM ", "senha"), "  web  ");

        assertThat(sessao.accessToken()).isEqualTo("access");
        assertThat(sessao.refreshToken()).isEqualTo("refresh");
        verify(repository).limparProtecaoLogin("u1");
        verify(repository).salvarRefreshToken(any(UUID.class), eq("u1"), eq("refresh-hash"), eq(AGORA),
                eq(AGORA.plusSeconds(600)));
    }

    @Test
    void loginRejeitaContaBloqueadaSemCompararSenha() {
        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario(true, 2, AGORA.minusSeconds(60), AGORA.plusSeconds(60))));

        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("pessoa@example.com", "senha"), "api"
        )).isInstanceOf(AutenticacaoInvalidaException.class);
        verify(senhas, never()).corresponde(any(), any());
    }

    @Test
    void loginRejeitaUsuarioAusenteInativoESenhaInvalida() {
        when(repository.buscarUsuarioPorEmailParaAtualizacao("ausente@example.com"))
                .thenReturn(Optional.empty());
        when(senhas.corresponde("senha", null)).thenReturn(false);
        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("ausente@example.com", "senha"), null
        )).isInstanceOf(AutenticacaoInvalidaException.class);

        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario(false, 0, null, null)));
        when(senhas.corresponde("senha", "hash")).thenReturn(true);
        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("pessoa@example.com", "senha"), " "
        )).isInstanceOf(AutenticacaoInvalidaException.class);

        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario(true, 0, null, null)));
        when(senhas.corresponde("senha", "hash")).thenReturn(false);
        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("pessoa@example.com", "senha"), "api"
        )).isInstanceOf(AutenticacaoInvalidaException.class);
    }

    @Test
    void loginLimitaSenhaEmBytesERegistraBloqueioNoLimiar() {
        var inicio = AGORA.minusSeconds(60);
        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario(true, 2, inicio, null)));
        when(senhas.corresponde("credencial-fora-do-contrato", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("pessoa@example.com", "x".repeat(73)), "api"
        )).isInstanceOf(AutenticacaoInvalidaException.class);
        verify(repository).atualizarProtecaoLogin("u1", 3, inicio, AGORA.plus(Duration.ofMinutes(30)));
    }

    @Test
    void falhaForaDaJanelaReiniciaContador() {
        when(repository.buscarUsuarioPorEmailParaAtualizacao("pessoa@example.com"))
                .thenReturn(Optional.of(usuario(true, 2, AGORA.minus(Duration.ofMinutes(11)), null)));
        when(senhas.corresponde("errada", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.autenticar(
                new Credenciais("pessoa@example.com", "errada"), "api"
        )).isInstanceOf(AutenticacaoInvalidaException.class);
        verify(repository).atualizarProtecaoLogin("u1", 1, AGORA, null);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void refreshELogoutRejeitamTokenMalformado(String token) {
        assertThatThrownBy(() -> service.renovar(token, "api"))
                .isInstanceOf(AutenticacaoInvalidaException.class);
        assertThatThrownBy(() -> service.encerrar(token, "api"))
                .isInstanceOf(AutenticacaoInvalidaException.class);
    }

    @Test
    void refreshRejeitaAusenteExpiradoRevogadoEUsuarioInativo() {
        when(tokens.calcularHashRefreshToken("refresh")).thenReturn("hash-token");
        when(repository.buscarRefreshTokenParaAtualizacao("hash-token")).thenReturn(
                Optional.empty(),
                Optional.of(refresh(usuario(true, 0, null, null), AGORA.minusSeconds(1), null)),
                Optional.of(refresh(usuario(true, 0, null, null), AGORA.plusSeconds(60), AGORA)),
                Optional.of(refresh(usuario(false, 0, null, null), AGORA.plusSeconds(60), null))
        );

        for (int tentativa = 0; tentativa < 4; tentativa++) {
            assertThatThrownBy(() -> service.renovar("refresh", "api"))
                    .isInstanceOf(AutenticacaoInvalidaException.class);
        }
    }

    @Test
    void refreshValidoRevogaAnteriorEGeraNovaSessao() {
        var usuario = usuario(true, 0, null, null);
        var atual = refresh(usuario, AGORA.plusSeconds(60), null);
        when(tokens.calcularHashRefreshToken("refresh")).thenReturn("hash-token");
        when(repository.buscarRefreshTokenParaAtualizacao("hash-token")).thenReturn(Optional.of(atual));
        when(tokens.emitirAccessToken("u1", "e1", PapelAcesso.COLLABORATOR, AGORA))
                .thenReturn(new TokenProvider.AccessToken("access-2", AGORA.plusSeconds(300)));
        when(tokens.gerarRefreshToken(AGORA))
                .thenReturn(new TokenProvider.RefreshToken("refresh-2", "hash-2", AGORA.plusSeconds(600)));

        assertThat(service.renovar("refresh", "api").accessToken()).isEqualTo("access-2");
        verify(repository).revogarRefreshToken(atual.id(), AGORA);
    }

    @Test
    void logoutAusenteOuJaRevogadoENaoRevogaNovamente() {
        when(tokens.calcularHashRefreshToken("refresh")).thenReturn("hash-token");
        var revogado = refresh(usuario(true, 0, null, null), AGORA.plusSeconds(60), AGORA.minusSeconds(1));
        when(repository.buscarRefreshTokenParaAtualizacao("hash-token"))
                .thenReturn(Optional.empty(), Optional.of(revogado));

        assertThatCode(() -> service.encerrar("refresh", null)).doesNotThrowAnyException();
        assertThatCode(() -> service.encerrar("refresh", " ")).doesNotThrowAnyException();
        verify(repository, never()).revogarRefreshToken(any(), any());
    }

    @Test
    void logoutAtivoRevogaToken() {
        when(tokens.calcularHashRefreshToken("refresh")).thenReturn("hash-token");
        var ativo = refresh(usuario(true, 0, null, null), AGORA.plusSeconds(60), null);
        when(repository.buscarRefreshTokenParaAtualizacao("hash-token")).thenReturn(Optional.of(ativo));

        service.encerrar("refresh", "origem-" + "x".repeat(200));

        verify(repository).revogarRefreshToken(ativo.id(), AGORA);
    }

    @Test
    void consultaExigeFiltroNaoNulo() {
        assertThatThrownBy(() -> service.consultar(null)).isInstanceOf(NullPointerException.class);
    }

    private AutenticacaoService novo(int tentativas, Duration janela, Duration bloqueio) {
        return new AutenticacaoService(repository, tokens, senhas, Clock.systemUTC(), tentativas, janela, bloqueio);
    }

    private AutenticacaoRepository.Usuario usuario(
            boolean ativo, int tentativas, Instant inicio, Instant bloqueadoAte
    ) {
        return new AutenticacaoRepository.Usuario(
                "u1", "e1", "pessoa@example.com", "hash", ativo, PapelAcesso.COLLABORATOR,
                tentativas, inicio, bloqueadoAte
        );
    }

    private AutenticacaoRepository.RefreshToken refresh(
            AutenticacaoRepository.Usuario usuario, Instant expiraEm, Instant revogadoEm
    ) {
        return new AutenticacaoRepository.RefreshToken(UUID.randomUUID(), usuario, expiraEm, revogadoEm);
    }
}
