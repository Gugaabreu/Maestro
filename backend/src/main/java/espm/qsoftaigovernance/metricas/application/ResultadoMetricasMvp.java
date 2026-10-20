package espm.qsoftaigovernance.metricas.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Contrato agregado e seguro para o dashboard: não contém prompts, respostas ou identificadores pessoais. */
public record ResultadoMetricasMvp(
        String formulaVersion, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo, List<Metrica> metricas
) {
    public ResultadoMetricasMvp { metricas = List.copyOf(metricas); }

    public record Metrica(
            String metricId, BigDecimal valor, String unidade, Estado estado, Cobertura cobertura
    ) { }

    public record Cobertura(long total, long comDadosObrigatorios, BigDecimal percentual, boolean completa,
                            String observacao) { }

    public enum Estado { CONCLUSIVO, INCONCLUSIVO }
}
