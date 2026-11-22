package espm.qsoftaigovernance.dashboards.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Resultado autorizado também disponível ao futuro motor de recomendações. */
public interface ConsultarPerfisIaUseCase {
    /** Geração anterior (k-means, P01/P02); continua no banco, mas não é mais servida. */
    String KMEANS_MODEL_VERSION = "sui376-kmeans-1.0.0";
    String AXES_MODEL_VERSION = "sui376-eixos-2.0.0";
    /** Versão servida pela API: a geração por eixos (4 perfis). */
    String MODEL_VERSION = AXES_MODEL_VERSION;
    String RELEASE_SCOPE = "SYNTHETIC_DEMONSTRATION_ONLY";

    /** Perfis que a versão publica, em ordem estável. */
    static List<String> perfisPublicados(String modelVersion) {
        return AXES_MODEL_VERSION.equals(modelVersion)
                ? List.of("BL", "BR", "EL", "ER")
                : List.of("P01", "P02");
    }

    /** Descrição neutra do perfil; não mede competência nem produtividade. */
    static String nomeDoPerfil(String profileId) {
        if (profileId == null) return null;
        return switch (profileId) {
            case "P01" -> "mais tokens por requisição; menor diversidade de ferramentas";
            case "P02" -> "menos tokens por requisição; maior diversidade de ferramentas";
            case "ER" -> "pedidos mais longos; uso distribuído em mais dias";
            case "EL" -> "pedidos mais longos; uso concentrado em menos dias";
            case "BR" -> "pedidos mais curtos; uso distribuído em mais dias";
            case "BL" -> "pedidos mais curtos; uso concentrado em menos dias";
            default -> throw new IllegalArgumentException("Perfil fora da versão publicada.");
        };
    }

    /** Instrumento de apresentação do perfil; nenhum vale mais que outro. */
    static String instrumentoDoPerfil(String profileId) {
        if (profileId == null) return null;
        return switch (profileId) {
            case "ER" -> "Violoncelo";
            case "EL" -> "Harpa";
            case "BR" -> "Violino";
            case "BL" -> "Flauta";
            default -> null;
        };
    }

    Pessoal consultarProprio(String empresa, LocalDate periodo);

    Agregado consultarDistribuicao(String empresa, LocalDate periodo);

    record Pessoal(String colaboradorId, Inferencia resultado) { }

    record Inferencia(String profileStatus, String usageEvidenceBand, String profileId,
                      BigDecimal tokensPerRequest, Integer distinctTools, BigDecimal successRate,
                      BigDecimal activeDays, Fronteiras fronteiras) { }

    /**
     * Cortes da empresa no período, na escala original de cada eixo. Ficam nulos
     * quando a pessoa não tem perfil ou quando o lote não publicou os cortes.
     */
    record Fronteiras(BigDecimal tokensPerRequest, BigDecimal activeDays) { }

    record Agregado(String departamentoId, List<Grupo> distribuicao, Maioria maioria) { }

    record Maioria(String estado, String profileId, BigDecimal profileShare, Long profileCount, Long eligibleCount,
                   String regraId, String acao, String justificativa) { }

    record Grupo(String sampleDecision, String profileId, Long eligibleCount,
                 Long profileCount, BigDecimal profileShare) { }
}
