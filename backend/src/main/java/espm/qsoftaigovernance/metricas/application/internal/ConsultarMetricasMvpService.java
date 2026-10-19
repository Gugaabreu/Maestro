package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Cobertura;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Metrica;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class ConsultarMetricasMvpService implements ConsultarMetricasMvpUseCase {
    private static final String VERSAO = "1.0-rc5";
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final int ESCALA = 8;
    private final MetricasMvpRepository repository;
    private final ConsultarMetricasSegurancaUseCase seguranca;

    public ConsultarMetricasMvpService(MetricasMvpRepository repository, ConsultarMetricasSegurancaUseCase seguranca) {
        this.repository = repository;
        this.seguranca = seguranca;
    }

    @Override
    public ResultadoMetricasMvp consultar(String empresaId, ConsultaMetricasSeguranca consulta) {
        var resumo = repository.resumir(empresaId, consulta);
        var seg = seguranca.consultar(empresaId, consulta);
        var custoDisponivel = periodoMensal(consulta) && consulta.departamentoId() == null && resumo.registrosFaturamento() > 0
                && resumo.registrosFaturamento() == resumo.registrosFaturamentoUsd();
        var coberturaUso = cobertura(resumo.chamadas(), resumo.chamadas(), "Fonte ai_usage_logs.");
        var coberturaCusto = cobertura(resumo.registrosFaturamento(), resumo.registrosFaturamentoUsd(),
                consulta.departamentoId() == null ? "Faturamento em USD no período." : "Faturamento não possui dimensão de departamento confiável.");
        var metricas = List.of(
                metrica("MET-01", BigDecimal.valueOf(resumo.chamadas()), "CHAMADAS", true, coberturaUso),
                metrica("MET-02", percentual(resumo.usuariosAtivosComUso(), resumo.usuariosAtivos()), "PERCENTUAL", resumo.usuariosAtivos() > 0,
                        cobertura(resumo.usuariosAtivos(), resumo.usuariosAtivos(), "employees.active é o snapshot de elegibilidade.")),
                metrica("MET-03", dividir(resumo.tokensEntrada().add(resumo.tokensSaida()), resumo.chamadas()), "TOKENS_POR_CHAMADA", resumo.chamadas() > 0, coberturaUso),
                metrica("MET-04", percentual(resumo.chamadasComSucesso(), resumo.chamadas()), "PERCENTUAL", resumo.chamadas() > 0, coberturaUso),
                metrica("MET-05", custoDisponivel ? resumo.custoUsd() : null, "USD", custoDisponivel, coberturaCusto),
                metrica("MET-06", custoDisponivel ? dividir(resumo.custoUsd(), resumo.chamadas()) : null, "USD_POR_CHAMADA",
                        custoDisponivel && resumo.chamadas() > 0, coberturaCusto),
                metrica("MET-07", custoDisponivel ? percentual(resumo.custoUsd(), resumo.orcamentoUsd()) : null, "PERCENTUAL",
                        custoDisponivel && resumo.registrosOrcamento() > 0 && resumo.orcamentoUsd().signum() > 0,
                        cobertura(resumo.registrosOrcamento(), resumo.registrosOrcamento(), "Orçamento em USD por convenção do contrato.")),
                metrica("MET-08", custoDisponivel ? percentual(resumo.custoSemModeloUsd(), resumo.custoUsd()) : null,
                        "PERCENTUAL_CUSTO_SEM_MODELO", custoDisponivel && resumo.custoUsd().signum() > 0, coberturaCusto),
                daSeguranca(seg.met09().metricId(), seg.met09().valor(), seg.met09().unidade(), seg.met09().status().name(), seg.met09().cobertura()),
                daSeguranca(seg.met10().metricId(), seg.met10().valor(), seg.met10().unidade(), seg.met10().status().name(), seg.met10().cobertura())
        );
        return new ResultadoMetricasMvp(VERSAO, consulta.inicioInclusivo(), consulta.fimExclusivo(), metricas);
    }

    private static Metrica daSeguranca(String id, BigDecimal valor, String unidade, String status,
                                       espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.Cobertura cobertura) {
        return new Metrica(id, valor, unidade, "DISPONIVEL".equals(status) ? Estado.CONCLUSIVO : Estado.INCONCLUSIVO,
                new Cobertura(cobertura.total(), cobertura.comDadosObrigatorios(), cobertura.percentual(), cobertura.completa(), cobertura.observacao()));
    }
    private static Metrica metrica(String id, BigDecimal valor, String unidade, boolean disponivel, Cobertura cobertura) {
        return new Metrica(id, disponivel ? valor : null, unidade, disponivel ? Estado.CONCLUSIVO : Estado.INCONCLUSIVO, cobertura);
    }
    private static Cobertura cobertura(long total, long validos, String observacao) {
        return new Cobertura(total, validos, percentual(validos, total), total > 0 && total == validos, observacao);
    }
    private static boolean periodoMensal(ConsultaMetricasSeguranca consulta) {
        return consulta.inicioInclusivo().toLocalTime().equals(java.time.LocalTime.MIDNIGHT)
                && consulta.fimExclusivo().toLocalTime().equals(java.time.LocalTime.MIDNIGHT)
                && consulta.inicioInclusivo().getDayOfMonth() == 1 && consulta.fimExclusivo().getDayOfMonth() == 1;
    }
    private static BigDecimal percentual(long n, long d) { return d == 0 ? null : BigDecimal.valueOf(n).multiply(CEM).divide(BigDecimal.valueOf(d), ESCALA, RoundingMode.HALF_UP); }
    private static BigDecimal percentual(BigDecimal n, BigDecimal d) { return d.signum() == 0 ? null : n.multiply(CEM).divide(d, ESCALA, RoundingMode.HALF_UP); }
    private static BigDecimal dividir(BigDecimal n, long d) { return d == 0 ? null : n.divide(BigDecimal.valueOf(d), ESCALA, RoundingMode.HALF_UP); }
}
