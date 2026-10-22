package espm.qsoftaigovernance.identidade.infrastructure.security;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.organizacao.application.EscopoAdministracaoOrganizacionalUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/** Resolve o recorte das telas administrativas sem confiar em filtros enviados pelo navegador. */
@Component
public class EscopoAdministracaoOrganizacionalService implements EscopoAdministracaoOrganizacionalUseCase {

    private final EscopoEmpresaUseCase escopoEmpresa;

    public EscopoAdministracaoOrganizacionalService(EscopoEmpresaUseCase escopoEmpresa) {
        this.escopoEmpresa = escopoEmpresa;
    }

    /** Vazio significa administração global; preenchido limita todas as operações ao tenant autenticado. */
    @Override
    public Optional<String> empresaRestrita() {
        var autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (!(autenticacao instanceof JwtAuthenticationToken jwtAuthentication)) throw acessoNegado();
        var papeis = jwtAuthentication.getToken().getClaimAsStringList("roles");
        if (papeis != null && papeis.contains(PapelAcesso.PLATFORM_ADMIN.name())) return Optional.empty();
        if (papeis != null && papeis.contains(PapelAcesso.TENANT_ADMIN.name())) {
            return Optional.of(escopoEmpresa.empresaAdministrada());
        }
        throw acessoNegado();
    }

    @Override
    public void exigirEmpresa(String empresaId) {
        empresaRestrita().ifPresent(permitida -> {
            if (!permitida.equals(empresaId)) throw acessoNegado();
        });
    }

    private static ResponseStatusException acessoNegado() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Operação fora do escopo administrativo autenticado");
    }
}
