package espm.qsoftaigovernance.dashboards.application.spi;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PerfisIaRepository {
    Optional<Inferencia> consultar(String empresa, String colaborador, LocalDate periodo);

    List<Contagem> agrupar(String empresa, String departamento, LocalDate periodo);

    record Contagem(String profileId, long quantidade) { }
}
