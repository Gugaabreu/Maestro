package espm.qsoftaigovernance.gatewayia.application;

public class PoliticaNaoEncontradaException extends RuntimeException {
    public PoliticaNaoEncontradaException() { super("A política de IA não foi encontrada"); }
}
