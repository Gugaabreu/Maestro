package espm.qsoftaigovernance.metricas.application.spi;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;

import java.util.List;

public interface MetricasSegurancaRepository {

    List<UsoClassificado> classificarUso(String empresaId, ConsultaMetricasSeguranca consulta);

    List<EventosAgrupados> agruparEventos(String empresaId, ConsultaMetricasSeguranca consulta);

    boolean existemEventosSemDepartamento(String empresaId, ConsultaMetricasSeguranca consulta);

    record UsoClassificado(
            String ferramentaId,
            String departamentoId,
            String regraAplicada,
            long chamadas,
            boolean dadosObrigatoriosPresentes
    ) {
    }

    record EventosAgrupados(
            String ferramentaId,
            String politicaId,
            String tipoEvento,
            String severidade,
            long eventos
    ) {
    }
}
