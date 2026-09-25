package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarAutorizacaoUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.RecursoForaDoEscopoException;
import espm.qsoftaigovernance.identidade.application.spi.UsuarioAdministracaoRepository;
import espm.qsoftaigovernance.organizacao.application.GerenciaOrganizacionalUseCase;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;

/** Obtém o escopo do JWT no backend e impede que o cliente escolha outra empresa. */
@Service
public class EscopoEmpresaJwtService implements EscopoEmpresaUseCase {

    private final GerenciaOrganizacionalUseCase gerencia;
    private final UsuarioAdministracaoRepository usuarios;
    private final AuditarAutorizacaoUseCase auditoria;

    public EscopoEmpresaJwtService(
            GerenciaOrganizacionalUseCase gerencia,
            UsuarioAdministracaoRepository usuarios,
            AuditarAutorizacaoUseCase auditoria
    ) {
        this.gerencia = gerencia;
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
        if (papeis == null
                || papeis.stream().noneMatch(EscopoEmpresaJwtService::papelDeColaborador)
                || empresaAutenticada == null
                || !empresaAutenticada.equals(empresaId)
                || usuarioAtual.filter(usuario -> usuario.ativo()
                        && perfilDeColaborador(usuario.perfil())).isEmpty()) {
            throw negar(jwt, new AcessoEmpresaNegadoException(), "tenant-scope");
        }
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

    private static org.springframework.security.oauth2.jwt.Jwt token() {
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacao instanceof JwtAuthenticationToken jwtAuthentication)) {
            throw new AcessoEmpresaNegadoException();
        }
        return jwtAuthentication.getToken();
    }

    private static boolean possuiFormatoDeIdentificador(String valor) {
        if (valor == null || valor.isBlank() || valor.length() > 64) {
            return false;
        }
        for (var indice = 0; indice < valor.length(); indice++) {
            var atual = valor.charAt(indice);
            if (atual == '\0' || Character.isLowSurrogate(atual)) {
                return false;
            }
            if (Character.isHighSurrogate(atual)) {
                if (indice + 1 >= valor.length() || !Character.isLowSurrogate(valor.charAt(indice + 1))) {
                    return false;
                }
                indice++;
            }
        }
        return true;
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
}
