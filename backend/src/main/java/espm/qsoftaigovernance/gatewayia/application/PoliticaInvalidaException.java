package espm.qsoftaigovernance.gatewayia.application;

public class PoliticaInvalidaException extends RuntimeException {
    public PoliticaInvalidaException() { super("A política de IA é inválida"); }
}
