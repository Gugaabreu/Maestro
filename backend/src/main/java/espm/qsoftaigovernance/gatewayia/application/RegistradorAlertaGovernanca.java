package espm.qsoftaigovernance.gatewayia.application;

import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;

@FunctionalInterface
public interface RegistradorAlertaGovernanca {
    void registrarModeloNaoAutorizado(ContextoUsoIa contexto, SolicitacaoIa solicitacao);
}
