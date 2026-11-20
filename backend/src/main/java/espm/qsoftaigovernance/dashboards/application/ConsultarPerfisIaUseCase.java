package espm.qsoftaigovernance.dashboards.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Resultado autorizado também disponível ao futuro motor de recomendações. */
public interface ConsultarPerfisIaUseCase {
    String MODEL_VERSION = "sui376-kmeans-1.0.0";
    String RELEASE_SCOPE = "SYNTHETIC_DEMONSTRATION_ONLY";

    Pessoal consultarProprio(String empresa, LocalDate periodo);

    Agregado consultarDistribuicao(String empresa, LocalDate periodo);

    record Pessoal(String colaboradorId, Inferencia resultado) { }

    record Inferencia(String profileStatus, String usageEvidenceBand, String profileId,
                      BigDecimal tokensPerRequest, Integer distinctTools, BigDecimal successRate) { }

    record Agregado(String departamentoId, List<Grupo> distribuicao, Maioria maioria) { }

    record Maioria(String estado, String profileId, BigDecimal profileShare, Long profileCount, Long eligibleCount,
                   String regraId, String acao, String justificativa) { }

    record Grupo(String sampleDecision, String profileId, Long eligibleCount,
                 Long profileCount, BigDecimal profileShare) { }
}
