package espm.qsoftaigovernance.identidade.application.internal;

import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase.AtualizarGerente;
import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase.PromoverGerente;
import espm.qsoftaigovernance.identidade.application.GerenteConflitoException;
import espm.qsoftaigovernance.identidade.application.GerenteInvalidoException;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.ConflitoOrganizacionalException;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Colaborador;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GerenciarGerenteServiceBranchTests {

    private static final String EMPRESA = "empresa-1";
    private static final String USUARIO = "usuario-1";
    private static final String DEPARTAMENTO = "departamento-1";
    private static final Instant AGORA = Instant.parse("2026-10-12T12:00:00Z");

    private UsuarioAdministracaoRepository usuarios;
    private GerenciaOrganizacionalUseCase organizacao;
    private GerenciarGerenteService service;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioAdministracaoRepository.class);
        organizacao = mock(GerenciaOrganizacionalUseCase.class);
        service = new GerenciarGerenteService(
                usuarios, organizacao, Clock.fixed(AGORA, ZoneOffset.UTC)
        );
    }

    @ParameterizedTest
    @MethodSource("promocoesInvalidas")
    void promoverRejeitaComandoOuFuncionarioAusente(PromoverGerente comando) {
        assertThatThrownBy(() -> service.promover(EMPRESA, comando))
                .isInstanceOf(GerenteInvalidoException.class)
                .hasMessage("O funcionário que será promovido é obrigatório");
        verify(usuarios, never()).consultar(EMPRESA, USUARIO);
    }

    @Test
    void promoverRejeitaUsuarioAusenteInativoOuComPerfilIncompativel() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(usuario(false, PapelAcesso.COLLABORATOR)))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.MANAGER)));

        assertThatThrownBy(() -> service.promover(EMPRESA, new PromoverGerente(USUARIO, true)))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.promover(EMPRESA, new PromoverGerente(USUARIO, true)))
                .isInstanceOf(GerenteInvalidoException.class)
                .hasMessage("Somente um funcionário ativo pode ser promovido a gerente");
        assertThatThrownBy(() -> service.promover(EMPRESA, new PromoverGerente(USUARIO, true)))
                .isInstanceOf(GerenteConflitoException.class)
                .hasMessage("Somente COLLABORATOR pode ser promovido a gerente");
    }

    @ParameterizedTest
    @MethodSource("perfisPromoviveis")
    void promoverAtualizaPerfilRevogaTokensERetornaDetalhe(PapelAcesso perfilAtual) {
        var atual = usuario(true, perfilAtual);
        var gerente = gerente(true);
        var atualizado = usuario(true, PapelAcesso.MANAGER);
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(atual));
        when(organizacao.promover(EMPRESA, USUARIO, true)).thenReturn(gerente);
        when(usuarios.alterarPerfil(EMPRESA, USUARIO, PapelAcesso.MANAGER)).thenReturn(atualizado);

        var resultado = service.promover(EMPRESA, new PromoverGerente(USUARIO, true));

        assertThat(resultado.id()).isEqualTo(USUARIO);
        assertThat(resultado.perfil()).isEqualTo(PapelAcesso.MANAGER);
        assertThat(resultado.principal()).isTrue();
        verify(usuarios).revogarRefreshTokens(USUARIO, AGORA);
    }

    @Test
    void promoverTraduzConflitoOrganizacional() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.COLLABORATOR)));
        when(organizacao.promover(EMPRESA, USUARIO, false))
                .thenThrow(new ConflitoOrganizacionalException());

        assertThatThrownBy(() -> service.promover(EMPRESA, new PromoverGerente(USUARIO, false)))
                .isInstanceOf(GerenteConflitoException.class)
                .hasCauseInstanceOf(ConflitoOrganizacionalException.class);
    }

    @ParameterizedTest
    @MethodSource("atualizacoesInvalidas")
    void atualizarRejeitaComandoOuDepartamentoAusente(AtualizarGerente comando) {
        assertThatThrownBy(() -> service.atualizar(EMPRESA, USUARIO, comando))
                .isInstanceOf(GerenteInvalidoException.class)
                .hasMessage("O departamento de destino é obrigatório");
    }

    @Test
    void atualizarRejeitaUsuarioAusenteInativoOuQueNaoEhGerente() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(usuario(false, PapelAcesso.MANAGER)))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.COLLABORATOR)));
        var comando = new AtualizarGerente(DEPARTAMENTO, false);

        assertThatThrownBy(() -> service.atualizar(EMPRESA, USUARIO, comando))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.atualizar(EMPRESA, USUARIO, comando))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.atualizar(EMPRESA, USUARIO, comando))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    @Test
    void atualizarRetornaDetalheETraduzConflito() {
        var usuario = usuario(true, PapelAcesso.MANAGER);
        var comando = new AtualizarGerente(DEPARTAMENTO, true);
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(usuario));
        when(organizacao.atualizar(EMPRESA, USUARIO, DEPARTAMENTO, true))
                .thenReturn(gerente(true))
                .thenThrow(new ConflitoOrganizacionalException());

        assertThat(service.atualizar(EMPRESA, USUARIO, comando).principal()).isTrue();
        assertThatThrownBy(() -> service.atualizar(EMPRESA, USUARIO, comando))
                .isInstanceOf(GerenteConflitoException.class)
                .hasCauseInstanceOf(ConflitoOrganizacionalException.class);
    }

    @Test
    void despromoverRejeitaAusenteOuPerfilIncorreto() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(usuario(true, PapelAcesso.COLLABORATOR)));

        assertThatThrownBy(() -> service.despromover(EMPRESA, USUARIO))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.despromover(EMPRESA, USUARIO))
                .isInstanceOf(GerenteConflitoException.class)
                .hasMessage("Somente MANAGER pode ser despromovido para COLLABORATOR");
    }

    @Test
    void despromoverRemoveVinculoAtualizaPerfilERevogaTokens() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.MANAGER)));

        service.despromover(EMPRESA, USUARIO);

        verify(organizacao).despromover(EMPRESA, USUARIO);
        verify(usuarios).alterarPerfil(EMPRESA, USUARIO, PapelAcesso.COLLABORATOR);
        verify(usuarios).revogarRefreshTokens(USUARIO, AGORA);
    }

    @Test
    void despromoverReparaGerenteLegadoSemVinculoOrganizacional() {
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.MANAGER)));
        doThrow(new RecursoOrganizacionalNaoEncontradoException("Gerente"))
                .when(organizacao).despromover(EMPRESA, USUARIO);

        service.despromover(EMPRESA, USUARIO);

        verify(usuarios).alterarPerfil(EMPRESA, USUARIO, PapelAcesso.COLLABORATOR);
        verify(usuarios).revogarRefreshTokens(USUARIO, AGORA);
    }

    @Test
    void consultarDistingueAusenciaInconsistenciaERegistroValido() {
        when(organizacao.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(gerente(false)))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(gerente(true)));
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(usuario(true, PapelAcesso.MANAGER)))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.MANAGER)));

        assertThat(service.consultar(EMPRESA, USUARIO)).isEmpty();
        assertThatThrownBy(() -> service.consultar(EMPRESA, USUARIO))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.consultar(EMPRESA, USUARIO))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThat(service.consultar(EMPRESA, USUARIO)).get()
                .extracting(item -> item.id(), item -> item.perfil(), item -> item.principal())
                .containsExactly(USUARIO, PapelAcesso.MANAGER, true);
    }

    @Test
    void consultarRejeitaUsuarioComPerfilDivergente() {
        when(organizacao.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerente(false)));
        when(usuarios.consultar(EMPRESA, USUARIO))
                .thenReturn(Optional.of(usuario(true, PapelAcesso.COLLABORATOR)));

        assertThatThrownBy(() -> service.consultar(EMPRESA, USUARIO))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    @Test
    void listarConvertePaginaERejeitaUsuarioAusenteOuComPerfilDivergente() {
        var pagina = new GerenciaOrganizacionalUseCase.PaginaGerentes(
                List.of(gerente(true)), 1, 20, 21, 2
        );
        when(organizacao.listar(EMPRESA, DEPARTAMENTO, 1, 20)).thenReturn(pagina);
        when(usuarios.consultarTodos(EMPRESA, List.of(USUARIO)))
                .thenReturn(List.of(usuario(true, PapelAcesso.MANAGER)))
                .thenReturn(List.of())
                .thenReturn(List.of(usuario(true, PapelAcesso.COLLABORATOR)));

        var resultado = service.listar(EMPRESA, DEPARTAMENTO, 1, 20);
        assertThat(resultado.itens()).singleElement().extracting(item -> item.id()).isEqualTo(USUARIO);
        assertThat(resultado.totalElementos()).isEqualTo(21);
        assertThat(resultado.totalPaginas()).isEqualTo(2);

        assertThatThrownBy(() -> service.listar(EMPRESA, DEPARTAMENTO, 1, 20))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
        assertThatThrownBy(() -> service.listar(EMPRESA, DEPARTAMENTO, 1, 20))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    private static Stream<PromoverGerente> promocoesInvalidas() {
        return Stream.of(null, new PromoverGerente(null, false), new PromoverGerente(" ", true));
    }

    private static Stream<AtualizarGerente> atualizacoesInvalidas() {
        return Stream.of(null, new AtualizarGerente(null, false), new AtualizarGerente(" ", true));
    }

    @SuppressWarnings("deprecation")
    private static Stream<Arguments> perfisPromoviveis() {
        return Stream.of(
                Arguments.of(PapelAcesso.COLLABORATOR),
                Arguments.of(PapelAcesso.TENANT_USER)
        );
    }

    private UsuarioAdministracaoRepository.Usuario usuario(boolean ativo, PapelAcesso perfil) {
        return new UsuarioAdministracaoRepository.Usuario(
                USUARIO, EMPRESA, "Pessoa Gestora", "gestor@example.com", ativo, perfil
        );
    }

    private GerenciaOrganizacionalUseCase.Gerente gerente(boolean principal) {
        var empresa = new Empresa(EMPRESA, "Empresa", "Tecnologia", "M", 100);
        var departamento = new Departamento(DEPARTAMENTO, "Engenharia", empresa);
        var cargo = new Cargo("cargo-1", "Desenvolvimento", empresa);
        var funcionario = new Colaborador(
                USUARIO, empresa, departamento, cargo, "PLENO",
                LocalDate.of(2025, 1, 1), "CC-1", true
        );
        return new GerenciaOrganizacionalUseCase.Gerente(funcionario, principal);
    }
}
