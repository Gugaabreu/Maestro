package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.DadosUsuarioInvalidosException;
import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase.AlterarSenha;
import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase.AtualizarApresentacao;
import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase.Perfil;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.SenhaAtualIncorretaException;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.spi.MeuPerfilRepository;
import espm.qsoftaigovernance.identidade.application.spi.VerificadorSenha;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GerenciarMeuPerfilServiceBranchTests {

    private static final Instant AGORA = Instant.parse("2026-10-09T12:00:00Z");
    private MeuPerfilRepository repository;
    private VerificadorSenha senhas;
    private GerenciarMeuPerfilService service;

    @BeforeEach
    void preparar() {
        repository = mock(MeuPerfilRepository.class);
        senhas = mock(VerificadorSenha.class);
        service = new GerenciarMeuPerfilService(repository, senhas, Clock.fixed(AGORA, ZoneOffset.UTC));
    }

    @Test
    void consultaRejeitaIdentificadorAusenteOuUsuarioInexistente() {
        assertThatThrownBy(() -> service.consultar(null)).isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.consultar(" ")).isInstanceOf(UsuarioNaoEncontradoException.class);
        when(repository.consultar("ausente")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.consultar("ausente")).isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    @Test
    void consultaRetornaPerfilPersistido() {
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        assertThat(service.consultar("u1").id()).isEqualTo("u1");
    }

    @Test
    void atualizacaoRejeitaComandoAusenteENomeLongo() {
        assertThatThrownBy(() -> service.atualizarApresentacao("u1", null))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        assertThatThrownBy(() -> service.atualizarApresentacao(
                "u1", new AtualizarApresentacao("x".repeat(101), null)
        )).isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void atualizacaoNormalizaNomeEAceitaAvatarValido() {
        var avatar = "data:image/png;base64,YQ==";
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        when(repository.atualizarApresentacao("u1", "Rô", avatar)).thenReturn(perfil());

        service.atualizarApresentacao("u1", new AtualizarApresentacao("  Rô  ", avatar));

        verify(repository).atualizarApresentacao("u1", "Rô", avatar);
    }

    @Test
    void atualizacaoConverteNomeEAvatarVaziosEmNulo() {
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        when(repository.atualizarApresentacao("u1", null, null)).thenReturn(perfil());

        service.atualizarApresentacao("u1", new AtualizarApresentacao(" ", " "));

        verify(repository).atualizarApresentacao("u1", null, null);
    }

    @Test
    void avatarRejeitaFormatoBase64ETamanhoDeDataUrlInvalidos() {
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        assertThatThrownBy(() -> service.atualizarApresentacao(
                "u1", new AtualizarApresentacao(null, "data:image/gif;base64,YQ==")
        )).isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarApresentacao(
                "u1", new AtualizarApresentacao(null, "data:image/png;base64,A===")
        )).isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.atualizarApresentacao(
                "u1", new AtualizarApresentacao(null, "x".repeat(1_500_001))
        )).isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void alteracaoDeSenhaRejeitaComandoECamposInvalidos() {
        assertThatThrownBy(() -> service.alterarSenha("u1", null))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        for (String senha : new String[]{null, " ", "curta", "x".repeat(73)}) {
            assertThatThrownBy(() -> service.alterarSenha("u1", new AlterarSenha(senha, "nova-senha-segura")))
                    .isInstanceOf(DadosUsuarioInvalidosException.class);
            assertThatThrownBy(() -> service.alterarSenha("u1", new AlterarSenha("senha-atual-segura", senha)))
                    .isInstanceOf(DadosUsuarioInvalidosException.class);
        }
    }

    @Test
    void alteracaoRejeitaSenhaAtualIncorretaENovaIgual() {
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        when(senhas.corresponde("senha-atual-segura", "hash")).thenReturn(false, true);
        assertThatThrownBy(() -> service.alterarSenha(
                "u1", new AlterarSenha("senha-atual-segura", "nova-senha-segura")
        )).isInstanceOf(SenhaAtualIncorretaException.class);

        when(senhas.corresponde("nova-senha-segura", "hash")).thenReturn(true);
        assertThatThrownBy(() -> service.alterarSenha(
                "u1", new AlterarSenha("senha-atual-segura", "nova-senha-segura")
        )).isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void alteracaoValidaPersisteSenhaERevogaSessoes() {
        when(repository.consultar("u1")).thenReturn(Optional.of(persistido()));
        when(senhas.corresponde("senha-atual-segura", "hash")).thenReturn(true);
        when(senhas.corresponde("nova-senha-segura", "hash")).thenReturn(false);

        service.alterarSenha("u1", new AlterarSenha("senha-atual-segura", "nova-senha-segura"));

        verify(repository).alterarSenha("u1", "nova-senha-segura", AGORA);
    }

    private MeuPerfilRepository.PerfilPersistido persistido() {
        return new MeuPerfilRepository.PerfilPersistido(perfil(), "hash");
    }

    private Perfil perfil() {
        return new Perfil(
                "u1", "Pessoa Teste", null, null, "pessoa@example.com", "e1", "Empresa",
                "d1", "Engenharia", "Dev", "Pleno", LocalDate.of(2025, 1, 1), "CC-1",
                "Gestor", PapelAcesso.COLLABORATOR, true, AGORA
        );
    }
}
