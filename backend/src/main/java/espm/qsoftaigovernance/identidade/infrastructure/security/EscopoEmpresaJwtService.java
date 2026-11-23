package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarAutorizacaoUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.RecursoForaDoEscopoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/** Obtém o escopo do JWT no backend e impede que o cliente escolha outra empresa. */
@Service
public class EscopoEmpresaJwtService implements EscopoEmpresaUseCase {

    private final GerenciaOrganizacionalUseCase gerencia;
    private final EstruturaOrganizacionalUseCase estrutura;
    private final UsuarioAdministracaoRepository usuarios;
    private final AuditarAutorizacaoUseCase auditoria;

    public EscopoEmpresaJwtService(
            GerenciaOrganizacionalUseCase gerencia,
            EstruturaOrganizacionalUseCase estrutura,
            UsuarioAdministracaoRepository usuarios,
            AuditarAutorizacaoUseCase auditoria
    ) {
        this.gerencia = gerencia;
        this.estrutura = estrutura;
        this.usuarios = usuarios;
        this.auditoria = auditoria;
    }

    @Override
    public void exigirAcesso(String empresaId) {
        // Mantém a precedência do contrato: identificadores malformados são tratados como 400 pelo caso de uso.
        if (!possuiFormatoDeIdentificador(empresaId)) {
            return;
        }
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        var empresaAutenticada = jwt.getClaimAsString("company_id");
        var usuarioAtual = empresaAutenticada == null
                ? java.util.Optional.<UsuarioAdministracaoRepository.Usuario>empty()
                : usuarios.consultar(empresaAutenticada, jwt.getSubject());
        var perfilPermitido = usuarioAtual.filter(usuario -> usuario.ativo()
                && (usuario.perfil() == PapelAcesso.TENANT_ADMIN
                || perfilDeColaborador(usuario.perfil())));
        if (papeis == null || empresaAutenticada == null || !empresaAutenticada.equals(empresaId)
                || perfilPermitido.isEmpty()
                || papeis.stream().noneMatch(papel -> papelCompativel(perfilPermitido.get().perfil(), papel))) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "tenant-scope");
        }
    }

    @Override
    public void exigirConsultaCatalogo(String empresaId) {
        if (!possuiFormatoDeIdentificador(empresaId)) {
            return;
        }
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        if (papeis != null && papeis.contains(PapelAcesso.PLATFORM_ADMIN.name())) {
            return;
        }
        var empresaAutenticada = jwt.getClaimAsString("company_id");
        var usuarioAtual = empresaAutenticada == null
                ? java.util.Optional.<UsuarioAdministracaoRepository.Usuario>empty()
                : usuarios.consultar(empresaAutenticada, jwt.getSubject());
        var perfilPermitido = usuarioAtual.filter(usuario -> usuario.ativo()
                && (usuario.perfil() == PapelAcesso.TENANT_ADMIN
                || usuario.perfil() == PapelAcesso.MANAGER
                || usuario.perfil() == PapelAcesso.COLLABORATOR));
        if (papeis == null || empresaAutenticada == null || !empresaAutenticada.equals(empresaId)
                || perfilPermitido.isEmpty() || !papeis.contains(perfilPermitido.get().perfil().name())) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "catalog-tenant-scope");
        }
    }

    @Override
    public void exigirAdministracaoCatalogo(String empresaId) {
        if (!possuiFormatoDeIdentificador(empresaId)) {
            return;
        }
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        if (papeis == null || !papeis.contains(PapelAcesso.PLATFORM_ADMIN.name())) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "catalog-admin-scope");
        }
    }

    @Override
    public void exigirAdministracaoPoliticas(String empresaId) {
        exigirAdministracaoCatalogo(empresaId);
    }

    @Override
    public ContextoAlertas exigirAcessoAlertas(String empresaId) {
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        if (papeis != null && papeis.contains(PapelAcesso.PLATFORM_ADMIN.name())) {
            return new ContextoAlertas(jwt.getSubject(), null);
        }
        var empresaAutenticada = jwt.getClaimAsString("company_id");
        var usuarioAtual = empresaAutenticada == null
                ? java.util.Optional.<UsuarioAdministracaoRepository.Usuario>empty()
                : usuarios.consultar(empresaAutenticada, jwt.getSubject());
        if (!possuiFormatoDeIdentificador(empresaId)
                || papeis == null
                || !papeis.contains(PapelAcesso.MANAGER.name())
                || empresaAutenticada == null
                || !empresaAutenticada.equals(empresaId)
                || usuarioAtual.filter(usuario -> usuario.ativo()
                        && usuario.perfil() == PapelAcesso.MANAGER).isEmpty()) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "finops-alert-tenant-scope");
        }
        var gerente = gerencia.consultar(empresaId, jwt.getSubject())
                .filter(item -> item.funcionario().ativo())
                .orElseThrow(() -> negar(
                        jwt, new AcessoEmpresaNegadoException(), "finops-alert-manager-scope"
                ));
        return new ContextoAlertas(jwt.getSubject(), gerente.funcionario().departamento().id());
    }

    @Override
    public ContextoMetricas exigirConsultaMetricas(String empresaId) {
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        if (possuiPapel(papeis, PapelAcesso.PLATFORM_ADMIN)) {
            if (!possuiFormatoDeIdentificador(empresaId)
                    || estrutura.consultarEmpresa(empresaId).isEmpty()) {
                throw negarMetricas(
                        jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-platform-company-scope"
                );
            }
            return new ContextoMetricas(null, null, null, jwt.getSubject());
        }
        var usuario = usuarioAtivoDaEmpresa(jwt, empresaId);
        return switch (usuario.perfil()) {
            case TENANT_ADMIN -> contextoAdministradorEmpresa(jwt, papeis, empresaId);
            case MANAGER -> contextoGestor(jwt, papeis, empresaId);
            case COLLABORATOR -> contextoColaborador(jwt, papeis, empresaId);
            default -> throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-scope");
        };
    }

    @Override
    public ContextoAvaliacaoUtilidade exigirAvaliacaoUtilidade() {
        var jwt = token();
        var empresaId = jwt.getClaimAsString("company_id");
        var papeis = jwt.getClaimAsStringList("roles");
        var autorizado = empresaId != null
                && possuiPapel(papeis, PapelAcesso.COLLABORATOR)
                && usuarios.consultar(empresaId, jwt.getSubject())
                .filter(usuario -> usuario.ativo() && usuario.perfil() == PapelAcesso.COLLABORATOR)
                .isPresent();
        if (!autorizado) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "usage-feedback-scope");
        }
        return new ContextoAvaliacaoUtilidade(empresaId, jwt.getSubject());
    }

    @Override
    public ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoSolicitado) {
        var contexto = exigirConsultaMetricas(empresaId);
        if (departamentoSolicitado == null) return contexto;
        var jwt = token();
        if (contexto.departamentoPermitidoId() != null
                && !contexto.departamentoPermitidoId().equals(departamentoSolicitado)) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-department-scope");
        }
        if (contexto.departamentoPermitidoId() == null
                && estrutura.consultarDepartamento(empresaId, departamentoSolicitado).isEmpty()) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-department-scope");
        }
        if (contexto.departamentoPermitidoId() == null) {
            return new ContextoMetricas(
                    contexto.funcionarioId(), departamentoSolicitado, null, contexto.usuarioIdAuditoria()
            );
        }
        return contexto;
    }

    @Override
    public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
        var jwt = token();
        var usuario = usuarioAtivoDaEmpresa(jwt, empresaId);
        return switch (usuario.perfil()) {
            case MANAGER -> {
                var gerente = gerencia.consultar(empresaId, jwt.getSubject())
                        .filter(item -> item.funcionario().ativo())
                        .orElseThrow(() -> negarMetricas(
                                jwt, empresaId, new AcessoEmpresaNegadoException(), "personal-usage-manager-scope"
                        ));
                yield new ContextoUsoPessoal(gerente.funcionario().id(), gerente.funcionario().departamento().id());
            }
            case COLLABORATOR -> {
                var colaborador = estrutura.consultarColaborador(empresaId, jwt.getSubject())
                        .filter(EstruturaOrganizacionalUseCase.Colaborador::ativo)
                        .orElseThrow(() -> negarMetricas(
                                jwt, empresaId, new AcessoEmpresaNegadoException(), "personal-usage-collaborator-scope"
                        ));
                yield new ContextoUsoPessoal(colaborador.id(), colaborador.departamento().id());
            }
            default -> throw negarMetricas(
                    jwt, empresaId, new AcessoEmpresaNegadoException(), "personal-usage-scope"
            );
        };
    }

    @Override
    public ContextoAprendizado exigirAprendizado(String empresaId) {
        var jwt = token();
        var perfil = usuarioAtivoDaEmpresa(jwt, empresaId).perfil();
        if (!possuiPapel(jwt.getClaimAsStringList("roles"), perfil)) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "learning-role-scope");
        }
        var funcionario = switch (perfil) {
            case MANAGER -> gerencia.consultar(empresaId, jwt.getSubject())
                    .map(item -> item.funcionario());
            case COLLABORATOR, TENANT_ADMIN -> estrutura.consultarColaborador(empresaId, jwt.getSubject());
            default -> java.util.Optional.<EstruturaOrganizacionalUseCase.Colaborador>empty();
        };
        var titular = funcionario.filter(EstruturaOrganizacionalUseCase.Colaborador::ativo)
                .orElseThrow(() -> negarMetricas(
                        jwt, empresaId, new AcessoEmpresaNegadoException(), "learning-owner-scope"
                ));
        return new ContextoAprendizado(titular.id(), perfil);
    }

    @Override
    public ContextoMetricas exigirConsultaRanking(String empresaId, String departamentoSolicitado) {
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        if (possuiPapel(papeis, PapelAcesso.PLATFORM_ADMIN)) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "ranking-platform-scope");
        }
        var contexto = exigirConsultaMetricas(empresaId, departamentoSolicitado);
        if (contexto.funcionarioId() != null) {
            throw negarMetricas(token(), empresaId, new AcessoEmpresaNegadoException(), "ranking-collaborator-scope");
        }
        return contexto;
    }

    @Override
    public void exigirAdministracaoRanking(String empresaId) {
        var contexto = exigirConsultaMetricas(empresaId);
        if (contexto.usuarioIdAuditoria() != null || contexto.departamentoPermitidoId() != null
                || contexto.funcionarioId() != null) {
            throw negarMetricas(token(), empresaId, new AcessoEmpresaNegadoException(), "ranking-weights-admin-scope");
        }
    }

    @Override
    public String exigirAdministracaoRecorrencia(String empresaId) {
        exigirAdministracaoRanking(empresaId);
        return token().getSubject();
    }

    private ContextoMetricas contextoAdministradorEmpresa(
            org.springframework.security.oauth2.jwt.Jwt jwt, java.util.List<String> papeis, String empresaId
    ) {
        exigirPapelMetricas(jwt, papeis, PapelAcesso.TENANT_ADMIN, empresaId);
        return new ContextoMetricas(null, null, null, null);
    }

    private ContextoMetricas contextoGestor(
            org.springframework.security.oauth2.jwt.Jwt jwt, java.util.List<String> papeis, String empresaId
    ) {
        exigirPapelMetricas(jwt, papeis, PapelAcesso.MANAGER, empresaId);
        var gerente = gerencia.consultar(empresaId, jwt.getSubject())
                .filter(item -> item.funcionario().ativo())
                .orElseThrow(() -> negarMetricas(
                        jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-manager-scope"
                ));
        var departamentoId = gerente.funcionario().departamento().id();
        return new ContextoMetricas(null, departamentoId, departamentoId, null);
    }

    private ContextoMetricas contextoColaborador(
            org.springframework.security.oauth2.jwt.Jwt jwt, java.util.List<String> papeis, String empresaId
    ) {
        exigirPapelMetricas(jwt, papeis, PapelAcesso.COLLABORATOR, empresaId);
        var colaborador = estrutura.consultarColaborador(empresaId, jwt.getSubject())
                .filter(EstruturaOrganizacionalUseCase.Colaborador::ativo)
                .orElseThrow(() -> negarMetricas(
                        jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-collaborator-scope"
                ));
        return new ContextoMetricas(colaborador.id(), null, colaborador.departamento().id(), null);
    }

    private void exigirPapelMetricas(
            org.springframework.security.oauth2.jwt.Jwt jwt,
            java.util.List<String> papeis,
            PapelAcesso esperado,
            String empresaId
    ) {
        if (!possuiPapel(papeis, esperado)) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-scope");
        }
    }

    private static boolean possuiPapel(java.util.List<String> papeis, PapelAcesso papel) {
        return papeis != null && papeis.contains(papel.name());
    }

    @Override
    public void exigirGerencia(String empresaId, String departamentoId) {
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        var empresaAutenticada = jwt.getClaimAsString("company_id");
        var usuarioAtual = empresaAutenticada == null
                ? java.util.Optional.<UsuarioAdministracaoRepository.Usuario>empty()
                : usuarios.consultar(empresaAutenticada, jwt.getSubject());
        if (!possuiFormatoDeIdentificador(empresaId)
                || papeis == null
                || !papeis.contains(PapelAcesso.MANAGER.name())
                || empresaAutenticada == null
                || !empresaAutenticada.equals(empresaId)
                || usuarioAtual.filter(usuario -> usuario.ativo()
                        && usuario.perfil() == PapelAcesso.MANAGER).isEmpty()) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "manager-tenant-scope");
        }
        if (!possuiFormatoDeIdentificador(departamentoId)) {
            throw negar(jwt, new RecursoForaDoEscopoException(), "manager-department-scope");
        }
        var gerente = gerencia.consultar(empresaId, jwt.getSubject())
                .filter(item -> item.funcionario().ativo())
                .orElseThrow(() -> negar(
                        jwt, new RecursoForaDoEscopoException(), "manager-assignment-scope"
                ));
        if (!gerente.funcionario().departamento().id().equals(departamentoId)) {
            throw negar(jwt, new RecursoForaDoEscopoException(), "manager-department-scope");
        }
    }

    @Override
    public void exigirGerenciaSobreFuncionario(
            String empresaId, String departamentoId, String funcionarioId
    ) {
        exigirGerencia(empresaId, departamentoId);
        if (!possuiFormatoDeIdentificador(funcionarioId)
                || gerencia.consultarFuncionario(empresaId, departamentoId, funcionarioId).isEmpty()) {
            throw negar(token(), new RecursoForaDoEscopoException(), "manager-employee-scope");
        }
    }

    private RuntimeException negar(
            org.springframework.security.oauth2.jwt.Jwt jwt,
            RuntimeException exception,
            String origem
    ) {
        try {
            auditoria.registrarNegado(
                    jwt.getSubject(), jwt.getClaimAsString("company_id"), origem
            );
        } catch (RuntimeException auditoriaIndisponivel) {
            // A indisponibilidade da trilha não pode transformar uma negativa segura em acesso permitido.
        }
        return exception;
    }

    private RuntimeException negarMetricas(
            org.springframework.security.oauth2.jwt.Jwt jwt,
            String empresaAlvoId,
            RuntimeException exception,
            String origem
    ) {
        try {
            auditoria.registrarNegado(
                    jwt.getSubject(), jwt.getClaimAsString("company_id"), empresaAlvoId, origem
            );
        } catch (RuntimeException auditoriaIndisponivel) {
            // A indisponibilidade da trilha nao pode transformar uma negativa segura em acesso permitido.
        }
        return exception;
    }

    private UsuarioAdministracaoRepository.Usuario usuarioAtivoDaEmpresa(
            org.springframework.security.oauth2.jwt.Jwt jwt, String empresaId
    ) {
        var empresaAutenticada = jwt.getClaimAsString("company_id");
        if (!possuiFormatoDeIdentificador(empresaId) || !empresaId.equals(empresaAutenticada)) {
            throw negarMetricas(jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-tenant-scope");
        }
        return usuarios.consultar(empresaId, jwt.getSubject())
                .filter(UsuarioAdministracaoRepository.Usuario::ativo)
                .orElseThrow(() -> negarMetricas(
                        jwt, empresaId, new AcessoEmpresaNegadoException(), "metrics-user-scope"
                ));
    }

    private static org.springframework.security.oauth2.jwt.Jwt token() {
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacao instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AcessoEmpresaNegadoException();
        }
        return jwtAuthentication.getToken();
    }

    private static boolean possuiFormatoDeIdentificador(String valor) {
        return FormatoIdentificador.valido(valor, 64);
    }

    @Override
    public String empresaAdministrada() {
        var jwt = token();
        var papeis = jwt.getClaimAsStringList("roles");
        var empresaId = jwt.getClaimAsString("company_id");
        var autorizado = empresaId != null && papeis != null
                && papeis.contains(PapelAcesso.TENANT_ADMIN.name())
                && usuarios.consultar(empresaId, jwt.getSubject())
                .filter(usuario -> usuario.ativo() && usuario.perfil() == PapelAcesso.TENANT_ADMIN)
                .isPresent();
        if (!autorizado) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "tenant-admin-scope");
        }
        return empresaId;
    }

    private static boolean papelDeColaborador(String papel) {
        return PapelAcesso.COLLABORATOR.name().equals(papel)
                || PapelAcesso.TENANT_USER.name().equals(papel);
    }

    private static boolean perfilDeColaborador(PapelAcesso perfil) {
        return perfil == PapelAcesso.COLLABORATOR || perfil == PapelAcesso.TENANT_USER;
    }

    private static boolean papelCompativel(PapelAcesso perfil, String papel) {
        if (perfil == PapelAcesso.TENANT_ADMIN) {
            return PapelAcesso.TENANT_ADMIN.name().equals(papel);
        }
        return perfilDeColaborador(perfil) && papelDeColaborador(papel);
    }
}
