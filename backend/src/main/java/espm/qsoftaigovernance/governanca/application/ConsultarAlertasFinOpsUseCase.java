package espm.qsoftaigovernance.governanca.application;

public interface ConsultarAlertasFinOpsUseCase {
    PaginaAlertasFinOps listar(String empresaId, ConsultaAlertasFinOps consulta);
    AlertaFinOps detalhar(String empresaId, String alertaId);
    AlertaFinOps resolver(String empresaId, String alertaId);
}
