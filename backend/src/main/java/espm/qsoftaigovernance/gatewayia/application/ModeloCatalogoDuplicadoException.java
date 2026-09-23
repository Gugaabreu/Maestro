package espm.qsoftaigovernance.gatewayia.application;

public class ModeloCatalogoDuplicadoException extends RuntimeException {
    public ModeloCatalogoDuplicadoException() { super("Modelo já cadastrado no catálogo"); }
}
