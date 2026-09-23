package espm.qsoftaigovernance.gatewayia.application;

public class ModeloCatalogoNaoEncontradoException extends RuntimeException {
    public ModeloCatalogoNaoEncontradoException() { super("Modelo não encontrado no catálogo"); }
}
