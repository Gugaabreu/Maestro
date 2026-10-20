package espm.qsoftaigovernance.identidade.application;

@FunctionalInterface
public interface AuditarAutorizacaoUseCase {

    void registrarNegado(String usuarioId, String empresaId, String origem);

    default void registrarNegado(
            String usuarioId, String empresaAutenticadaId, String empresaAlvoId, String origem
    ) {
        registrarNegado(usuarioId, empresaAutenticadaId, origem);
    }
}
