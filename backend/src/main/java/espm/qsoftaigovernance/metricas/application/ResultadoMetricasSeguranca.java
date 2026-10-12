package espm.qsoftaigovernance.metricas.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ResultadoMetricasSeguranca(
        String formulaVersion,
        LocalDateTime inicioInclusivo,
        LocalDateTime fimExclusivo,
        MetricaUsoForaPolitica met09,
        MetricaEventosSeguranca met10
) {
    public record MetricaUsoForaPolitica(
            String metricId,
            String regra,
            long chamadasTotais,
            long chamadasForaPolitica,
            BigDecimal valor,
            String unidade,
            StatusCalculo status,
            Cobertura cobertura,
            List<EvidenciaUsoForaPolitica> evidencias
    ) {
    }

    public record MetricaEventosSeguranca(
            String metricId,
            String regra,
            long eventos,
            long chamadasTotais,
            BigDecimal valor,
            String unidade,
            StatusCalculo status,
            Cobertura cobertura,
            List<EvidenciaEventoSeguranca> evidencias
    ) {
    }

    public record Cobertura(
            long total,
            long comDadosObrigatorios,
            BigDecimal percentual,
            boolean completa,
            String observacao
    ) {
    }

    public record EvidenciaUsoForaPolitica(
            String ferramentaId,
            String departamentoId,
            String regraAplicada,
            long chamadas,
            long chamadasForaPolitica
    ) {
    }

    public record EvidenciaEventoSeguranca(
            String ferramentaId,
            String politicaId,
            String tipoEvento,
            String severidade,
            long eventos
    ) {
    }

    public enum StatusCalculo {
        DISPONIVEL,
        INDISPONIVEL
    }
}
