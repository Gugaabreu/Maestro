package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase.AtualizarUsuario;
import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase.CadastrarUsuario;
import espm.qsoftaigovernance.identidade.application.DadosUsuarioInvalidosException;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdministrarUsuarioServiceBranchTests {

    private static final Instant AGORA = Instant.parse("2026-10-09T12:00:00Z");
    private EstruturaOrganizacionalUseCase organizacao;
    private GerenciaOrganizacionalUseCase gerencia;
    private UsuarioAdministracaoRepository usuarios;
    private AdministrarUsuarioService service;

    @BeforeEach
    void preparar() {
        organizacao = mock(EstruturaOrganizacionalUseCase.class);
        gerencia = mock(GerenciaOrganizacionalUseCase.class);
        usuarios = mock(UsuarioAdministracaoRepository.class);
        service = new AdministrarUsuarioService(
                organizacao, gerencia, usuarios, Clock.fixed(AGORA, ZoneOffset.UTC)
        );
    }

    @Test
    void cadastroRejeitaComandoEPerfisInvalidos() {
        assertThatThrownBy(() -> service.cadastrar(null)).isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(cadastro(null, "senha-segura-1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(cadastro(PapelAcesso.PLATFORM_ADMIN, "senha-segura-1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(cadastro(PapelAcesso.MANAGER, "senha-segura-1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void cadastroCanonizaTenantUserENormalizaNomeEmail() {
        var colaborador = colaborador("u1", "d1", true);
        when(organizacao.cadastrarColaborador(eq("e1"), any())).thenReturn(colaborador);
        when(usuarios.criar("u1", "e1", "Pessoa Teste", "pessoa@example.com", "senha-segura-1", true,
                PapelAcesso.COLLABORATOR)).thenReturn(usuario(PapelAcesso.COLLABORATOR, true));

        var resultado = service.cadastrar(new CadastrarUsuario(
                "u1", "e1", "d1", "c1", "Pleno", LocalDate.of(2025, 1, 1), null,
                "  Pessoa   Teste  ", " PESSOA@EXAMPLE.COM ", "senha-segura-1", PapelAcesso.TENANT_USER, true
        ));

        assertThat(resultado.perfil()).isEqualTo(PapelAcesso.COLLABORATOR);
        assertThat(resultado.email()).isEqualTo("pessoa@example.com");
    }

    @Test
    void cadastroUsaIdentificadorQuandoNomeAusente() {
        var colaborador = colaborador("u1", "d1", true);
        when(organizacao.cadastrarColaborador(eq("e1"), any())).thenReturn(colaborador);
        when(usuarios.criar("u1", "e1", "u1", "pessoa@example.com", "senha-segura-1", true,
                PapelAcesso.COLLABORATOR)).thenReturn(usuario(PapelAcesso.COLLABORATOR, true));

        service.cadastrar(new CadastrarUsuario(
                "u1", "e1", "d1", "c1", "Pleno", LocalDate.of(2025, 1, 1), null,
                " ", "pessoa@example.com", "senha-segura-1", PapelAcesso.COLLABORATOR, true
        ));
        verify(usuarios).criar("u1", "e1", "u1", "pessoa@example.com", "senha-segura-1", true,
                PapelAcesso.COLLABORATOR);
    }

    @Test
    void cadastroRejeitaEmailNomeESenhaInvalidos() {
        assertThatThrownBy(() -> service.cadastrar(cadastro(PapelAcesso.COLLABORATOR, null)))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(cadastro(PapelAcesso.COLLABORATOR, "curta")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(cadastro(PapelAcesso.COLLABORATOR, "x".repeat(73))))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        var base = cadastro(PapelAcesso.COLLABORATOR, "senha-segura-1");
        assertThatThrownBy(() -> service.cadastrar(new CadastrarUsuario(
                base.id(), base.empresaId(), base.departamentoId(), base.cargoId(), base.senioridade(),
                base.dataContratacao(), base.centroCusto(), "x".repeat(201), base.email(), base.senha(),
                base.perfil(), base.ativo()
        ))).isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.cadastrar(new CadastrarUsuario(
                base.id(), base.empresaId(), base.departamentoId(), base.cargoId(), base.senioridade(),
                base.dataContratacao(), base.centroCusto(), base.nomeCompleto(), "sem-arroba", base.senha(),
                base.perfil(), base.ativo()
        ))).isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void atualizacaoRejeitaUsuarioAusenteETransicoesDePerfil() {
        assertThatThrownBy(() -> service.atualizar("e1", "u1", null))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(PapelAcesso.COLLABORATOR, true, "d1")))
                .isInstanceOf(UsuarioNaoEncontradoException.class);

        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.COLLABORATOR, true)));
        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(PapelAcesso.MANAGER, true, "d1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(PapelAcesso.PLATFORM_ADMIN, true, "d1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(null, true, "d1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);

        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.MANAGER, true)));
        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(PapelAcesso.COLLABORATOR, true, "d1")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void gerenteNaoPodeTrocarDepartamentoPeloFluxoComum() {
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.MANAGER, true)));
        when(organizacao.consultarColaborador("e1", "u1")).thenReturn(Optional.of(colaborador("u1", "d1", true)));

        assertThatThrownBy(() -> service.atualizar("e1", "u1", atualizacao(PapelAcesso.MANAGER, true, "d2")))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    @Test
    void gerentePodeSerAtualizadoNoMesmoDepartamentoEDesativado() {
        var colaboradorAtual = colaborador("u1", "d1", true);
        var colaboradorAtualizado = colaborador("u1", "d1", false);
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.MANAGER, true)));
        when(organizacao.consultarColaborador("e1", "u1")).thenReturn(Optional.of(colaboradorAtual));
        when(organizacao.atualizarColaborador(eq("e1"), eq("u1"), any())).thenReturn(colaboradorAtualizado);
        when(usuarios.atualizar(
                eq("u1"), eq("e1"), eq("Pessoa Teste"), eq("pessoa@example.com"),
                org.mockito.ArgumentMatchers.isNull(), eq(false), eq(PapelAcesso.MANAGER)
        )).thenReturn(usuario(PapelAcesso.MANAGER, false));

        var resultado = service.atualizar("e1", "u1", atualizacao(PapelAcesso.MANAGER, false, "d1"));

        assertThat(resultado.ativo()).isFalse();
        verify(gerencia).removerCondicaoPrincipal("e1", "u1");
        verify(usuarios).revogarRefreshTokens("u1", AGORA);
    }

    @Test
    void gerenteAtivoNoMesmoDepartamentoMantemCondicaoPrincipal() {
        var colaborador = colaborador("u1", "d1", true);
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.MANAGER, true)));
        when(organizacao.consultarColaborador("e1", "u1")).thenReturn(Optional.of(colaborador));
        when(organizacao.atualizarColaborador(eq("e1"), eq("u1"), any())).thenReturn(colaborador);
        when(usuarios.atualizar(any(), any(), any(), any(), any(), eq(true), eq(PapelAcesso.MANAGER)))
                .thenReturn(usuario(PapelAcesso.MANAGER, true));

        service.atualizar("e1", "u1", atualizacao(PapelAcesso.MANAGER, true, "d1"));

        verify(gerencia, never()).removerCondicaoPrincipal(any(), any());
    }

    @Test
    void colaboradorPodeSerAtualizadoComSenhaOpcionalPreenchida() {
        var colaborador = colaborador("u1", "d1", true);
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.COLLABORATOR, true)));
        when(organizacao.atualizarColaborador(eq("e1"), eq("u1"), any())).thenReturn(colaborador);
        when(usuarios.atualizar(
                eq("u1"), eq("e1"), eq("u1"), eq("pessoa@example.com"),
                eq("nova-senha-segura"), eq(true), eq(PapelAcesso.COLLABORATOR)
        )).thenReturn(usuario(PapelAcesso.COLLABORATOR, true));
        var base = atualizacao(PapelAcesso.COLLABORATOR, true, "d1");
        var comando = new AtualizarUsuario(
                base.departamentoId(), base.cargoId(), base.senioridade(), base.dataContratacao(),
                base.centroCusto(), null, base.email(), "nova-senha-segura", base.perfil(), base.ativo()
        );

        service.atualizar("e1", "u1", comando);

        verify(usuarios).atualizar(
                "u1", "e1", "u1", "pessoa@example.com", "nova-senha-segura", true,
                PapelAcesso.COLLABORATOR
        );
    }

    @Test
    void desativarGerenteRemovePrincipalERevogaSessoes() {
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.MANAGER, true)));

        service.alterarStatus("e1", "u1", false);

        verify(gerencia).removerCondicaoPrincipal("e1", "u1");
        verify(usuarios).alterarStatus("e1", "u1", false);
        verify(usuarios).revogarRefreshTokens("u1", AGORA);
    }

    @Test
    void ativarColaboradorNaoAlteraGerencia() {
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.COLLABORATOR, false)));
        service.alterarStatus("e1", "u1", true);
        verify(gerencia, never()).removerCondicaoPrincipal(any(), any());
    }

    @Test
    void consultaDistingueAusenciaCompletaDeInconsistencia() {
        when(organizacao.consultarColaborador("e1", "u1")).thenReturn(Optional.empty());
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.empty());
        assertThat(service.consultar("e1", "u1")).isEmpty();

        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.of(usuario(PapelAcesso.COLLABORATOR, true)));
        assertThatThrownBy(() -> service.consultar("e1", "u1"))
                .isInstanceOf(UsuarioNaoEncontradoException.class);

        when(organizacao.consultarColaborador("e1", "u1")).thenReturn(Optional.of(colaborador("u1", "d1", true)));
        when(usuarios.consultar("e1", "u1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.consultar("e1", "u1"))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    @Test
    void consultaRetornaDetalheQuandoCadastrosSaoConsistentes() {
        when(organizacao.consultarColaborador("e1", "u1"))
                .thenReturn(Optional.of(colaborador("u1", "d1", true)));
        when(usuarios.consultar("e1", "u1"))
                .thenReturn(Optional.of(usuario(PapelAcesso.COLLABORATOR, true)));

        assertThat(service.consultar("e1", "u1")).isPresent();
    }

    @Test
    void validacaoDistingueEmailNuloVazioLongoESemArroba() {
        var base = cadastro(PapelAcesso.COLLABORATOR, "senha-segura-1");
        for (String email : new String[]{null, " ", "x".repeat(321), "sem-arroba"}) {
            var comando = new CadastrarUsuario(
                    base.id(), base.empresaId(), base.departamentoId(), base.cargoId(), base.senioridade(),
                    base.dataContratacao(), base.centroCusto(), base.nomeCompleto(), email, base.senha(),
                    base.perfil(), base.ativo()
            );
            assertThatThrownBy(() -> service.cadastrar(comando))
                    .isInstanceOf(DadosUsuarioInvalidosException.class);
        }
    }

    @Test
    void redefinicaoDeSenhaValidaERevogaSessoes() {
        service.redefinirSenha("e1", "u1", "senha-segura-1");
        verify(usuarios).redefinirSenha("e1", "u1", "senha-segura-1");
        verify(usuarios).revogarRefreshTokens("u1", AGORA);
        assertThatThrownBy(() -> service.redefinirSenha("e1", "u1", " "))
                .isInstanceOf(DadosUsuarioInvalidosException.class);
    }

    private CadastrarUsuario cadastro(PapelAcesso perfil, String senha) {
        return new CadastrarUsuario(
                "u1", "e1", "d1", "c1", "Pleno", LocalDate.of(2025, 1, 1), null,
                "Pessoa Teste", "pessoa@example.com", senha, perfil, true
        );
    }

    private AtualizarUsuario atualizacao(PapelAcesso perfil, boolean ativo, String departamento) {
        return new AtualizarUsuario(
                departamento, "c1", "Pleno", LocalDate.of(2025, 1, 1), null,
                "Pessoa Teste", "pessoa@example.com", null, perfil, ativo
        );
    }

    private UsuarioAdministracaoRepository.Usuario usuario(PapelAcesso perfil, boolean ativo) {
        return new UsuarioAdministracaoRepository.Usuario(
                "u1", "e1", "Pessoa Teste", "pessoa@example.com", ativo, perfil
        );
    }

    private EstruturaOrganizacionalUseCase.Colaborador colaborador(String id, String departamentoId, boolean ativo) {
        var empresa = new EstruturaOrganizacionalUseCase.Empresa("e1", "Empresa", "TI", "M", 10);
        var departamento = new EstruturaOrganizacionalUseCase.Departamento(departamentoId, "Engenharia", empresa);
        var cargo = new EstruturaOrganizacionalUseCase.Cargo("c1", "Dev", empresa);
        return new EstruturaOrganizacionalUseCase.Colaborador(
                id, empresa, departamento, cargo, "Pleno", LocalDate.of(2025, 1, 1), null, ativo
        );
    }
}
