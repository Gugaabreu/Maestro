package espm.qsoftaigovernance.governanca.application.spi;

import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AlertaFinOpsRepository {
    PaginaAlertasFinOps listar(String empresaId, ConsultaAlertasFinOps consulta);
    Optional<AlertaFinOps> consultar(String empresaId, String alertaId);
    Optional<AlertaFinOps> resolver(String empresaId, String alertaId, Instant instante);
    AlertaFinOps registrar(Condicao condicao, Instant instante);

    record Condicao(
            String empresaId, String periodo, CategoriaAlertaFinOps categoria,
            SeveridadeAlertaFinOps severidade, String titulo, String causa,
            List<AlertaFinOps.Evidencia> evidencias, String acaoRecomendada,
            String referenciaOrigem
    ) {}
}
