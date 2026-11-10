package espm.qsoftaigovernance.metricas.application.spi;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;

import java.math.BigDecimal;

/** Porta de leitura agregada; a infraestrutura nunca retorna dados de prompt ou resposta. */
public interface MetricasMvpRepository {
    Resumo resumir(String empresaId, ConsultaMetricasSeguranca consulta);

    ResumoUtilidade resumirUtilidade(String empresaId, ConsultaMetricasSeguranca consulta);

    record Resumo(
            long chamadas, long chamadasComSucesso, long chamadasComStatus,
            BigDecimal tokensEntrada, BigDecimal tokensSaida, long chamadasComTokens,
            long usuariosAtivosComUso, long usuariosAtivos,
            long registrosFaturamento, long registrosFaturamentoUsd, BigDecimal custoUsd,
            BigDecimal custoSemModeloUsd, long registrosOrcamento, BigDecimal orcamentoUsd
    ) { }

    record ResumoUtilidade(long registrosElegiveis, long registrosAvaliados, BigDecimal somaNotas) { }
}
