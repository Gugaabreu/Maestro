package espm.qsoftaigovernance.gatewayia.application;

public class ModeloNaoAutorizadoException extends RuntimeException {
    public ModeloNaoAutorizadoException() { super("Modelo não autorizado para a empresa"); }
}
