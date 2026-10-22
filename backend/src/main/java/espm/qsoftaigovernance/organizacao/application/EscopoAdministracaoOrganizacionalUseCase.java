package espm.qsoftaigovernance.organizacao.application;

import java.util.Optional;

/**
 * Contrato público para restringir operações administrativas ao escopo
 * organizacional permitido pela identidade autenticada.
 */
public interface EscopoAdministracaoOrganizacionalUseCase {

    /**
     * Retorna a empresa à qual a administração está restrita.
     * Um resultado vazio representa administração global.
     */
    Optional<String> empresaRestrita();

    /** Garante que a empresa informada pertence ao escopo administrativo atual. */
    void exigirEmpresa(String empresaId);
}
