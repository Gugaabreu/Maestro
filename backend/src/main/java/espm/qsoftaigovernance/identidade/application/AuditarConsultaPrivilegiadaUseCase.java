package espm.qsoftaigovernance.identidade.application;

/** Registra consultas administrativas concluídas antes que a resposta seja entregue ao cliente. */
@FunctionalInterface
public interface AuditarConsultaPrivilegiadaUseCase {

    void registrarPermitido(String usuarioId, String empresaId, String origem);
}
