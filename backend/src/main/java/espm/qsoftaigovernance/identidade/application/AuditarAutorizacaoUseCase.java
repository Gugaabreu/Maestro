package espm.qsoftaigovernance.identidade.application;

@FunctionalInterface
public interface AuditarAutorizacaoUseCase {

    void registrarNegado(String usuarioId, String empresaId, String origem);

    default void registrarPermitido(String usuarioId, String empresaId, String origem) {
        throw new IllegalStateException("Auditoria de autorização permitida não configurada.");
    }
}
