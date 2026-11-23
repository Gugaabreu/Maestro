package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarAutorizacaoUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.RecursoForaDoEscopoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Colaborador;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EscopoEmpresaJwtServiceTests {

    private static final String EMPRESA = "empresa-a";
    private static final String OUTRA_EMPRESA = "empresa-b";
    private static final String USUARIO = "usuario-1";
    private static final String DEPARTAMENTO = "departamento-1";
    private static final String FUNCIONARIO = "funcionario-1";

    private GerenciaOrganizacionalUseCase gerencia;
    private EstruturaOrganizacionalUseCase estrutura;
    private UsuarioAdministracaoRepository usuarios;
    private AuditarAutorizacaoUseCase auditoria;
    private EscopoEmpresaJwtService service;

    @BeforeEach
    void preparar() {
        gerencia = mock(GerenciaOrganizacionalUseCase.class);
        estrutura = mock(EstruturaOrganizacionalUseCase.class);
        usuarios = mock(UsuarioAdministracaoRepository.class);
        auditoria = mock(AuditarAutorizacaoUseCase.class);
        service = new EscopoEmpresaJwtService(gerencia, estrutura, usuarios, auditoria);
    }

    @AfterEach
    void limparContexto() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\u0000", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void identificadorMalformadoPreservaPrecedenciaDaValidacao(String empresaId) {
        assertThatCode(() -> service.exigirAcesso(empresaId)).doesNotThrowAnyException();
        assertThatCode(() -> service.exigirConsultaCatalogo(empresaId)).doesNotThrowAnyException();
        assertThatCode(() -> service.exigirAdministracaoCatalogo(empresaId)).doesNotThrowAnyException();
        verify(usuarios, never()).consultar(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejeitaQuandoNaoExisteJwtAutenticado() {
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void permiteTenantAdminAtivoComPapelCompativel() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);

        assertThatCode(() -> service.exigirAcesso(EMPRESA)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"COLLABORATOR", "TENANT_USER"})
    void permiteAliasesDeColaboradorCompativeis(String papelJwt) {
        autenticar(EMPRESA, papelJwt);
        usuarioAtivo(PapelAcesso.TENANT_USER);

        assertThatCode(() -> service.exigirAcesso(EMPRESA)).doesNotThrowAnyException();
    }

    @Test
    void permiteAliasesDeColaboradorEmAmbasAsCombinacoes() {
        autenticar(EMPRESA, PapelAcesso.TENANT_USER.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        assertThatCode(() -> service.exigirAcesso(EMPRESA)).doesNotThrowAnyException();

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.TENANT_USER);
        assertThatCode(() -> service.exigirAcesso(EMPRESA)).doesNotThrowAnyException();
    }

    @Test
    void acessoNegaClaimsAusentesUsuarioInexistenteEPerfilIncompativel() {
        autenticarSemPapeis(EMPRESA);
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void acessoNegaEmpresaAusenteEPapeisIncompativeisComPerfilValido() {
        autenticar(null, PapelAcesso.TENANT_ADMIN.name());
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void negaCrossTenantEPapelIncompativelEAudita() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);

        assertThatThrownBy(() -> service.exigirAcesso(OUTRA_EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        verify(auditoria).registrarNegado(USUARIO, EMPRESA, "tenant-scope");
    }

    @Test
    void negaUsuarioInativoMesmoComClaimValido() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", false, PapelAcesso.TENANT_ADMIN
                )
        ));

        assertThatThrownBy(() -> service.exigirAcesso(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void falhaDaAuditoriaNaoConverteNegativaEmPermissao() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        doThrow(new IllegalStateException("auditoria indisponivel"))
                .when(auditoria).registrarNegado(USUARIO, EMPRESA, "tenant-scope");

        assertThatThrownBy(() -> service.exigirAcesso(OUTRA_EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaMetricasRestringeGestorAoDepartamentoEPermiteAdministradoresNoEscopoCorreto() {
        autenticar(null, PapelAcesso.PLATFORM_ADMIN.name());
        when(estrutura.consultarEmpresa(EMPRESA))
                .thenReturn(Optional.of(new Empresa(EMPRESA, "Empresa", "Tecnologia", "M", 10)));
        assertThat(service.exigirConsultaMetricas(EMPRESA))
                .extracting("funcionarioId", "departamentoId").containsExactly(null, null);
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);
        assertThat(service.exigirConsultaMetricas(EMPRESA))
                .extracting("funcionarioId", "departamentoId").containsExactly(null, null);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerenteAtivo()));
        assertThat(service.exigirConsultaMetricas(EMPRESA))
                .extracting("funcionarioId", "departamentoId").containsExactly(null, DEPARTAMENTO);

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.of(colaborador(USUARIO, true)));
        assertThat(service.exigirConsultaMetricas(EMPRESA))
                .extracting("funcionarioId", "departamentoId", "departamentoPermitidoId")
                .containsExactly(USUARIO, null, DEPARTAMENTO);
    }

    @Test
    void aprendizadoResolveTitularPorPerfil() {
        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.of(colaborador(USUARIO, true)));
        assertThat(service.exigirAprendizado(EMPRESA))
                .extracting("funcionarioId", "perfil")
                .containsExactly(USUARIO, PapelAcesso.COLLABORATOR);

        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);
        assertThat(service.exigirAprendizado(EMPRESA))
                .extracting("funcionarioId", "perfil")
                .containsExactly(USUARIO, PapelAcesso.TENANT_ADMIN);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerenteAtivo()));
        assertThat(service.exigirAprendizado(EMPRESA))
                .extracting("funcionarioId", "perfil")
                .containsExactly(USUARIO, PapelAcesso.MANAGER);
    }

    @Test
    void aprendizadoNegaPerfilSemVinculoAtivoOuPapelDivergente() {
        autenticar(EMPRESA, PapelAcesso.PLATFORM_ADMIN.name());
        usuarioAtivo(PapelAcesso.PLATFORM_ADMIN);
        assertThatThrownBy(() -> service.exigirAprendizado(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.of(colaborador(USUARIO, false)));
        assertThatThrownBy(() -> service.exigirAprendizado(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exigirAprendizado(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        usuarioAtivo(PapelAcesso.MANAGER);
        assertThatThrownBy(() -> service.exigirAprendizado(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void aprendizadoNegaGestorSemVinculo() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exigirAprendizado(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaMetricasNegaColaboradorSemVinculoAtivo() {
        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.of(colaborador(USUARIO, false)));
        assertThatThrownBy(() -> service.exigirConsultaMetricas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

    }

    @Test
    void consultaMetricasValidaDepartamentoESeparaPermissaoDeFiltroDoColaborador() {
        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        when(estrutura.consultarColaborador(EMPRESA, USUARIO)).thenReturn(Optional.of(colaborador(USUARIO, true)));

        assertThat(service.exigirConsultaMetricas(EMPRESA, DEPARTAMENTO))
                .extracting("funcionarioId", "departamentoId", "departamentoPermitidoId")
                .containsExactly(USUARIO, null, DEPARTAMENTO);
        assertThatThrownBy(() -> service.exigirConsultaMetricas(EMPRESA, "departamento-externo"))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaMetricasAdministradorAceitaSomenteDepartamentoDaEmpresa() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);
        when(estrutura.consultarDepartamento(EMPRESA, DEPARTAMENTO))
                .thenReturn(Optional.of(colaborador(USUARIO, true).departamento()));

        assertThat(service.exigirConsultaMetricas(EMPRESA, DEPARTAMENTO).departamentoId())
                .isEqualTo(DEPARTAMENTO);
        assertThatThrownBy(() -> service.exigirConsultaMetricas(EMPRESA, "departamento-externo"))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaMetricasNegaAdministradorDaEmpresaEmOutroTenant() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);

        assertThatThrownBy(() -> service.exigirConsultaMetricas(OUTRA_EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        verify(auditoria).registrarNegado(USUARIO, EMPRESA, OUTRA_EMPRESA, "metrics-tenant-scope");
    }

    @Test
    void consultaCatalogoPermitePlatformAdminSemEmpresa() {
        autenticar(null, PapelAcesso.PLATFORM_ADMIN.name());

        assertThatCode(() -> service.exigirConsultaCatalogo(EMPRESA)).doesNotThrowAnyException();
        verify(usuarios, never()).consultar(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"TENANT_ADMIN", "MANAGER", "COLLABORATOR"})
    void consultaCatalogoPermitePerfisTenantEsperados(String papel) {
        var perfil = PapelAcesso.valueOf(papel);
        autenticar(EMPRESA, papel);
        usuarioAtivo(perfil);

        assertThatCode(() -> service.exigirConsultaCatalogo(EMPRESA)).doesNotThrowAnyException();
    }

    @Test
    void consultaCatalogoNegaClaimDeEmpresaAusente() {
        autenticar(null, PapelAcesso.TENANT_ADMIN.name());

        assertThatThrownBy(() -> service.exigirConsultaCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaCatalogoNegaPapelAusenteUsuarioInativoEClaimDivergente() {
        autenticarSemPapeis(EMPRESA);
        assertThatThrownBy(() -> service.exigirConsultaCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", false, PapelAcesso.MANAGER
                )
        ));
        assertThatThrownBy(() -> service.exigirConsultaCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        assertThatThrownBy(() -> service.exigirConsultaCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void consultaCatalogoNegaEmpresaDivergente() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);

        assertThatThrownBy(() -> service.exigirConsultaCatalogo(OUTRA_EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void administracaoCatalogoEPoliticasExigePlatformAdmin() {
        autenticar(EMPRESA, PapelAcesso.PLATFORM_ADMIN.name());
        assertThatCode(() -> service.exigirAdministracaoCatalogo(EMPRESA)).doesNotThrowAnyException();
        assertThatCode(() -> service.exigirAdministracaoPoliticas(EMPRESA)).doesNotThrowAnyException();

        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        assertThatThrownBy(() -> service.exigirAdministracaoCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void administracaoCatalogoNegaJwtSemPapeis() {
        autenticarSemPapeis(EMPRESA);

        assertThatThrownBy(() -> service.exigirAdministracaoCatalogo(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void alertasRetornaEscopoGlobalParaPlatformAdmin() {
        autenticar(null, PapelAcesso.PLATFORM_ADMIN.name());

        var contexto = service.exigirAcessoAlertas(EMPRESA);

        assertThat(contexto.usuarioId()).isEqualTo(USUARIO);
        assertThat(contexto.departamentoId()).isNull();
    }

    @Test
    void alertasRetornaDepartamentoDoGerenteAtivo() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerenteAtivo()));

        var contexto = service.exigirAcessoAlertas(EMPRESA);

        assertThat(contexto.departamentoId()).isEqualTo(DEPARTAMENTO);
    }

    @Test
    void alertasNegaCrossTenantEGerenteSemVinculoAtivo() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        assertThatThrownBy(() -> service.exigirAcessoAlertas(OUTRA_EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void alertasNegaClaimsAusentesUsuarioInativoEGerenteInativo() {
        autenticarSemPapeis(EMPRESA);
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", false, PapelAcesso.MANAGER
                )
        ));
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new GerenciaOrganizacionalUseCase.Gerente(colaborador(USUARIO, false), true)
        ));
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void alertasNegaIdentificadorPapelEmpresaEPerfilInvalidos() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        assertThatThrownBy(() -> service.exigirAcessoAlertas(" "))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(null, PapelAcesso.MANAGER.name());
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        assertThatThrownBy(() -> service.exigirAcessoAlertas(EMPRESA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void gerenciaPermiteSomenteSeuDepartamento() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerenteAtivo()));

        assertThatCode(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO)).doesNotThrowAnyException();
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, "departamento-2"))
                .isInstanceOf(RecursoForaDoEscopoException.class);
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, " "))
                .isInstanceOf(RecursoForaDoEscopoException.class);
    }

    @Test
    void gerenciaNegaPapelEmpresaEVinculoInvalidos() {
        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(RecursoForaDoEscopoException.class);
    }

    @Test
    void gerenciaNegaClaimsAusentesUsuarioInativoEGerenteInativo() {
        autenticarSemPapeis(EMPRESA);
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", false, PapelAcesso.MANAGER
                )
        ));
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new GerenciaOrganizacionalUseCase.Gerente(colaborador(USUARIO, false), true)
        ));
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(RecursoForaDoEscopoException.class);
    }

    @Test
    void gerenciaNegaIdentificadorEmpresaEPapelEPerfilInvalidos() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        assertThatThrownBy(() -> service.exigirGerencia(" ", DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.COLLABORATOR.name());
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(null, PapelAcesso.MANAGER.name());
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.COLLABORATOR);
        assertThatThrownBy(() -> service.exigirGerencia(EMPRESA, DEPARTAMENTO))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void funcionarioPrecisaExistirNoDepartamentoGerenciado() {
        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        when(gerencia.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(gerenteAtivo()));
        when(gerencia.consultarFuncionario(EMPRESA, DEPARTAMENTO, FUNCIONARIO))
                .thenReturn(Optional.of(colaborador(FUNCIONARIO, true)));

        assertThatCode(() -> service.exigirGerenciaSobreFuncionario(EMPRESA, DEPARTAMENTO, FUNCIONARIO))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> service.exigirGerenciaSobreFuncionario(EMPRESA, DEPARTAMENTO, "ausente"))
                .isInstanceOf(RecursoForaDoEscopoException.class);
        assertThatThrownBy(() -> service.exigirGerenciaSobreFuncionario(EMPRESA, DEPARTAMENTO, " "))
                .isInstanceOf(RecursoForaDoEscopoException.class);
    }

    @Test
    void empresaAdministradaExigeTenantAdminAtivo() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.TENANT_ADMIN);
        assertThat(service.empresaAdministrada()).isEqualTo(EMPRESA);

        autenticar(EMPRESA, PapelAcesso.MANAGER.name());
        usuarioAtivo(PapelAcesso.MANAGER);
        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void empresaAdministradaNegaClaimsAusentesUsuarioAusenteEInativo() {
        autenticarSemPapeis(EMPRESA);
        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(null, PapelAcesso.TENANT_ADMIN.name());
        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);

        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", false,
                        PapelAcesso.TENANT_ADMIN
                )
        ));
        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void empresaAdministradaNegaPerfilDivergenteMesmoComClaimDeAdmin() {
        autenticar(EMPRESA, PapelAcesso.TENANT_ADMIN.name());
        usuarioAtivo(PapelAcesso.MANAGER);

        assertThatThrownBy(() -> service.empresaAdministrada())
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    private void autenticar(String empresaId, String... papeis) {
        var builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(USUARIO)
                .issuedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .expiresAt(Instant.parse("2030-01-01T00:00:00Z"))
                .claim("roles", List.of(papeis));
        if (empresaId != null) {
            builder.claim("company_id", empresaId);
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(builder.build()));
    }

    private void autenticarSemPapeis(String empresaId) {
        var builder = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(USUARIO)
                .issuedAt(Instant.parse("2026-01-01T00:00:00Z"))
                .expiresAt(Instant.parse("2030-01-01T00:00:00Z"));
        if (empresaId != null) {
            builder.claim("company_id", empresaId);
        }
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(builder.build()));
    }

    private void usuarioAtivo(PapelAcesso perfil) {
        when(usuarios.consultar(EMPRESA, USUARIO)).thenReturn(Optional.of(
                new UsuarioAdministracaoRepository.Usuario(
                        USUARIO, EMPRESA, "Pessoa", "pessoa@example.com", true, perfil
                )
        ));
    }

    private GerenciaOrganizacionalUseCase.Gerente gerenteAtivo() {
        return new GerenciaOrganizacionalUseCase.Gerente(colaborador(USUARIO, true), true);
    }

    private Colaborador colaborador(String id, boolean ativo) {
        var empresa = new Empresa(EMPRESA, "Empresa", "Tecnologia", "M", 10);
        var departamento = new Departamento(DEPARTAMENTO, "Engenharia", empresa);
        var cargo = new Cargo("cargo-1", "Pessoa Desenvolvedora", empresa);
        return new Colaborador(
                id, empresa, departamento, cargo, "PLENO", LocalDate.of(2025, 1, 1), "CC-1", ativo
        );
    }
}
