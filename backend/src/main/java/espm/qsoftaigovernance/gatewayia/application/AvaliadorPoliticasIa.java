package espm.qsoftaigovernance.gatewayia.application;

import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;

@FunctionalInterface
public interface AvaliadorPoliticasIa {
    void avaliar(ContextoUsoIa contexto, SolicitacaoIa solicitacao);
}
