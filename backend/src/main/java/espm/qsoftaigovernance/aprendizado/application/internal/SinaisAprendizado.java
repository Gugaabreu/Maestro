package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.ContextoOferta;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.StatusAlertaFinOps;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
class SinaisAprendizado {
    private static final Set<String> INDICADORES = Set.of("MET-03", "MET-04");
    private static final Set<String> INDICADORES_DO_PAINEL_GESTOR =
            Set.of("MET-01", "MET-02", "MET-03", "MET-09", "MET-10", "MET-11");
    private final AlertasFinOpsUseCase alertas;
    private final ConsultarMetricasMvpUseCase metricas;
    private final ConsultarAlertasFinOpsUseCase alertasOrcamento;
    private final RankingMetricasUseCase ranking;

    SinaisAprendizado(AlertasFinOpsUseCase alertas, ConsultarMetricasMvpUseCase metricas,
                      ConsultarAlertasFinOpsUseCase alertasOrcamento, RankingMetricasUseCase ranking) {
        this.alertas = alertas;
        this.metricas = metricas;
        this.alertasOrcamento = alertasOrcamento;
        this.ranking = ranking;
    }

    boolean dispara(Regra regra, Licao licao, String empresa, String usuario, Instant inicio, Instant agora,
                    ContextoOferta contexto) {
        if (!regra.ativa()) {
            return false;
        }
        return switch (regra.tipo()) {
            case "OCORRENCIA" -> ocorrenciaDispara(licao, empresa, usuario, janela(regra, inicio, agora), agora,
                    contexto.tela());
            case "INDICADOR" -> contexto.tela() == Tela.PAINEL_COLABORADOR
                    && indicadoresDisparam(regra, empresa, janela(regra, inicio, agora), agora);
            case "TELA" -> telaDispara(licao, empresa, contexto);
            default -> false;
        };
    }

    private static Instant janela(Regra regra, Instant inicio, Instant agora) {
        if (regra.janelaDias() == null) {
            return inicio;
        }
        var limite = agora.minus(regra.janelaDias(), ChronoUnit.DAYS);
        return limite.isAfter(inicio) ? limite : inicio;
    }

    private boolean ocorrenciaDispara(Licao licao, String empresa, String usuario, Instant inicio, Instant agora,
                                       Tela tela) {
        return switch (tela) {
            case PAINEL_COLABORADOR -> "ML-P01".equals(licao.codigo())
                    && alertas.existeBloqueioDeRiscoProprio(empresa, usuario, inicio, agora);
            case PAINEL_ADMIN -> "ML-I02".equals(licao.codigo()) && possuiAlertaDeOrcamento(empresa, agora);
            case PAINEL_GESTOR -> false;
        };
    }

    private boolean possuiAlertaDeOrcamento(String empresa, Instant agora) {
        var competencia = YearMonth.from(agora.atOffset(ZoneOffset.UTC));
        var consulta = new ConsultaAlertasFinOps(StatusAlertaFinOps.ATIVO, Set.of(CategoriaAlertaFinOps.ORCAMENTO),
                Set.of(), competencia, competencia, 0, 1);
        return alertasOrcamento.listar(empresa, consulta).totalElementos() > 0;
    }

    private boolean telaDispara(Licao licao, String empresa, ContextoOferta contexto) {
        if (contexto.tela() != Tela.PAINEL_GESTOR) {
            return false;
        }
        if ("ML-I01".equals(licao.codigo())) {
            return rankingDisponivel(empresa, contexto);
        }
        if (!"ML-G01".equals(licao.codigo())) return false;
        var consulta = new ConsultaMetricasSeguranca(
                contexto.from().atStartOfDay(), contexto.to().atStartOfDay(), null, null);
        return metricas.consultar(empresa, consulta).metricas().stream()
                .filter(metrica -> INDICADORES_DO_PAINEL_GESTOR.contains(metrica.metricId()))
                .anyMatch(metrica -> metrica.estado() == ResultadoMetricasMvp.Estado.INCONCLUSIVO);
    }

    private boolean rankingDisponivel(String empresa, ContextoOferta contexto) {
        var consulta = new ConsultaRanking(contexto.from().atStartOfDay(), contexto.to().atStartOfDay(), null);
        return ranking.consultarRanking(empresa, consulta).colaboradores().stream()
                .anyMatch(colaborador -> colaborador.estadoDados() == ResultadoRanking.EstadoDados.ELEGIVEL);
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
