package espm.qsoftaigovernance.metricas.application;

import java.time.LocalDate;

/** Leitura interna da métrica oficial para a publicação sintética da SUI-315. */
public interface ConsultarEvidenciaFinOpsLote {
    ResultadoMetricasMvp consultarCustoSemModeloC01(LocalDate mesFinal);
}
