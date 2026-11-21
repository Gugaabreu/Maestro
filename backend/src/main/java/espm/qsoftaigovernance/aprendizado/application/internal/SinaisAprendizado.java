package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
class SinaisAprendizado {
    private static final Set<String> INDICADORES = Set.of("MET-03", "MET-04");
    private final AlertasFinOpsUseCase alertas;
    private final ConsultarMetricasMvpUseCase metricas;

    SinaisAprendizado(AlertasFinOpsUseCase alertas, ConsultarMetricasMvpUseCase metricas) {
        this.alertas = alertas;
        this.metricas = metricas;
    }

    boolean dispara(Regra regra, Licao licao, String empresa, String usuario, Instant inicio, Instant agora) {
        if (!regra.ativa()) {
            return false;
        }
        Instant janela = inicio;
        if (regra.janelaDias() != null) {
            Instant limite = agora.minus(regra.janelaDias(), ChronoUnit.DAYS);
            janela = limite.isAfter(inicio) ? limite : inicio;
        }
        return switch (regra.tipo()) {
            case "OCORRENCIA" -> "ML-P01".equals(licao.codigo())
                    && alertas.existeBloqueioDeRiscoProprio(empresa, usuario, janela, agora);
            case "INDICADOR" -> indicadoresDisparam(regra, empresa, janela, agora);
            default -> false;
        };
    }

    private boolean indicadoresDisparam(Regra regra, String empresa, Instant inicio, Instant fim) {
        if (regra.condicoes().isEmpty() || !inicio.isBefore(fim)) {
            return false;
        }
        var leituras = ler(empresa, inicio, fim);
        return regra.condicoes().stream().allMatch(condicao -> atende(condicao, leituras.get(condicao.indicador())));
    }

    Map<String, BigDecimal> ler(String empresa, Instant inicio, Instant fim) {
        var consulta = new ConsultaMetricasSeguranca(
                LocalDateTime.ofInstant(inicio, ZoneOffset.UTC), LocalDateTime.ofInstant(fim, ZoneOffset.UTC),
                null, null);
        return metricas.consultarMeuUso(empresa, consulta).metricas().stream()
                .filter(metrica -> INDICADORES.contains(metrica.metricId()))
                .filter(metrica -> metrica.estado() == ResultadoMetricasMvp.Estado.CONCLUSIVO && metrica.valor() != null)
                .collect(Collectors.toMap(ResultadoMetricasMvp.Metrica::metricId, ResultadoMetricasMvp.Metrica::valor));
    }

    private static boolean atende(Condicao condicao, BigDecimal leitura) {
        if (leitura == null || condicao.limiar() == null || condicao.operador() == null) {
            return false;
        }
        int diferenca = leitura.compareTo(condicao.limiar());
        return switch (condicao.operador()) {
            case "ABAIXO" -> diferenca < 0;
            case "ACIMA" -> diferenca > 0;
            default -> false;
        };
    }
}
