package espm.qsoftaigovernance.metricas.application;

public interface ConsultarMetricasMvpUseCase {
    ResultadoMetricasMvp consultar(String empresaId, ConsultaMetricasSeguranca consulta);
}
