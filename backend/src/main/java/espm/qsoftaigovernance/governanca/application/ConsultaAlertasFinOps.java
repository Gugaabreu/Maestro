package espm.qsoftaigovernance.governanca.application;

import java.time.YearMonth;
import java.util.Set;

public record ConsultaAlertasFinOps(
        StatusAlertaFinOps status, Set<CategoriaAlertaFinOps> categorias,
        Set<SeveridadeAlertaFinOps> severidades, YearMonth periodoInicio,
        YearMonth periodoFim, int pagina, int tamanho
) {}
