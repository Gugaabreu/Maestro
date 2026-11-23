package espm.qsoftaigovernance.dashboards.application;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;

import java.math.BigDecimal;

/** Configuração humana por empresa; sem registro, a regra conserva o piso publicado. */
public record ConfiguracaoLimiarRecorrencia(int minimoChamadas, BigDecimal custoCriacaoUsd,
                                            int reducaoEsperadaPercentual, boolean configurado) {
    public static final int MINIMO_PADRAO = 10;
    public static final ConfiguracaoLimiarRecorrencia PADRAO =
            new ConfiguracaoLimiarRecorrencia(MINIMO_PADRAO, null, 0, false);

    public ConfiguracaoLimiarRecorrencia {
        if (minimoChamadas < 1 || minimoChamadas > 100000
                || configurado && (custoCriacaoUsd == null || custoCriacaoUsd.signum() <= 0
                || custoCriacaoUsd.compareTo(BigDecimal.valueOf(1_000_000)) > 0
                || reducaoEsperadaPercentual < 1 || reducaoEsperadaPercentual > 99)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Verifique a configuração do limiar de recorrência.");
        }
    }

    public String origem() { return configurado ? "CONFIGURADO" : "PADRAO"; }
}
