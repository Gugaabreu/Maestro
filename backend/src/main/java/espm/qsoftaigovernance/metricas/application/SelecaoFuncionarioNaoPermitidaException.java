package espm.qsoftaigovernance.metricas.application;

/** Impede que a identidade autenticada selecione outro colaborador na consulta de métricas. */
public class SelecaoFuncionarioNaoPermitidaException extends RuntimeException {

    public SelecaoFuncionarioNaoPermitidaException() {
        super("A identidade da consulta de métricas deve ser derivada da sessão autenticada");
    }
}
