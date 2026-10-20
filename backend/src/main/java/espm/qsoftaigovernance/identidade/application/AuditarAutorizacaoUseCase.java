package espm.qsoftaigovernance.identidade.application;

@FunctionalInterface
public interface AuditarAutorizacaoUseCase {

    void registrarNegado(String usuarioId, String empresaId, String origem);
}
