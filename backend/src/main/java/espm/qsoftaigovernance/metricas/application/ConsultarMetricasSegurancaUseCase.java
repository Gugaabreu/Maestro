package espm.qsoftaigovernance.metricas.application;

public interface ConsultarMetricasSegurancaUseCase {

    ResultadoMetricasSeguranca consultar(String empresaId, ConsultaMetricasSeguranca consulta);
}
