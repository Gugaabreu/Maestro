package espm.qsoftaigovernance.metricas.application.spi;

import espm.qsoftaigovernance.metricas.application.ConsultaRanking;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Porta de leitura por colaborador, limitada à empresa e ao escopo já autorizado. */
public interface RankingMetricasRepository {
    List<MetricasColaborador> listar(String empresaId, ConsultaRanking consulta);

    Optional<String> departamentoDoColaborador(String empresaId, String funcionarioId);

    record MetricasColaborador(
            String funcionarioId,
            String nome,
            BigDecimal met03,
            boolean met03Completa,
            BigDecimal met04,
            boolean met04Completa,
            BigDecimal met09,
            boolean met09Completa
    ) { }
}
