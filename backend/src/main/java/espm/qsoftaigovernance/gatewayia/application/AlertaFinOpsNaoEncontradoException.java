package espm.qsoftaigovernance.gatewayia.application;

public class AlertaFinOpsNaoEncontradoException extends RuntimeException {
    public AlertaFinOpsNaoEncontradoException() {
        super("Alerta FinOps não encontrado no escopo autorizado");
    }
}
