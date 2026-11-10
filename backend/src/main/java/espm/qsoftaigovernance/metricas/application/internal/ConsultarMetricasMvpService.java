package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultarEvidenciaFinOpsLote;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Cobertura;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Metrica;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.LocalDate;
import java.util.List;

@Service
public class ConsultarMetricasMvpService implements ConsultarMetricasMvpUseCase, ConsultarEvidenciaFinOpsLote {
    private static final String VERSAO = "1.0-rc7";
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal COBERTURA_MINIMA_UTILIDADE = BigDecimal.valueOf(20);
    private static final int AMOSTRA_MINIMA_AGREGADA = 10;
    private static final int AMOSTRA_MINIMA_COLABORADOR = 5;
    private static final int ESCALA = 8;
    private final MetricasMvpRepository repository;
    private final ConsultarMetricasSegurancaUseCase seguranca;
    private final EscopoEmpresaUseCase escopo;
    private final AuditarConsultaPrivilegiadaUseCase auditoria;

    public ConsultarMetricasMvpService(
            MetricasMvpRepository repository,
            ConsultarMetricasSegurancaUseCase seguranca,
            EscopoEmpresaUseCase escopo,
            AuditarConsultaPrivilegiadaUseCase auditoria
    ) {
        this.repository = repository;
        this.seguranca = seguranca;
        this.escopo = escopo;
        this.auditoria = auditoria;
    }

    @Override
    public ResultadoMetricasMvp consultar(String empresaId, ConsultaMetricasSeguranca consultaSolicitada) {
        var contexto = escopo.exigirConsultaMetricas(empresaId, consultaSolicitada.departamentoId());
        var consultaEfetiva = new ConsultaMetricasSeguranca(
                consultaSolicitada.inicioInclusivo(), consultaSolicitada.fimExclusivo(),
                consultaSolicitada.ferramentaId(), contexto.departamentoId(), contexto.funcionarioId()
        );
        var resultado = calcular(empresaId, consultaEfetiva);
        auditarConsultaPrivilegiada(contexto, empresaId);
        return resultado;
    }

    @Override
    public ResultadoMetricasMvp consultarMeuUso(String empresaId, ConsultaMetricasSeguranca consultaSolicitada) {
        var contexto = escopo.exigirConsultaUsoPessoal(empresaId);
        var consultaEfetiva = new ConsultaMetricasSeguranca(
                consultaSolicitada.inicioInclusivo(), consultaSolicitada.fimExclusivo(), null, null,
                contexto.funcionarioId()
        );
        return calcular(empresaId, consultaEfetiva);
    }

    private ResultadoMetricasMvp calcular(String empresaId, ConsultaMetricasSeguranca consultaEfetiva) {
        var resumo = repository.resumir(empresaId, consultaEfetiva);
        var utilidade = repository.resumirUtilidade(empresaId, consultaEfetiva);
        var resultadoSeguranca = seguranca.consultar(empresaId, consultaEfetiva);
        return new ResultadoMetricasMvp(VERSAO, consultaEfetiva.inicioInclusivo(), consultaEfetiva.fimExclusivo(),
                metricas(resumo, resultadoSeguranca, utilidade, consultaEfetiva));
    }

    @Override
    public ResultadoMetricasMvp consultarCustoSemModeloC01(LocalDate mesFinal) {
        var inicio = mesFinal.minusMonths(2).atStartOfDay();
        var fim = mesFinal.plusMonths(1).atStartOfDay();
        var consulta = new ConsultaMetricasSeguranca(inicio, fim, null, null, null);
        var custo = new ContextoCusto(repository.resumir("C01", consulta), consulta);
        return new ResultadoMetricasMvp(VERSAO, inicio, fim, List.of(custoSemModelo(custo)));
    }

    private void auditarConsultaPrivilegiada(EscopoEmpresaUseCase.ContextoMetricas contexto, String empresaId) {
        if (contexto.usuarioIdAuditoria() != null) {
            auditoria.registrarPermitido(
                    contexto.usuarioIdAuditoria(), null, empresaId, "metrics-platform-admin-scope"
            );
        }
    }

    private static List<Metrica> metricas(MetricasMvpRepository.Resumo resumo,
                                           ResultadoMetricasSeguranca seguranca,
                                           MetricasMvpRepository.ResumoUtilidade utilidade,
                                           ConsultaMetricasSeguranca consulta) {
        var coberturaUso = cobertura(resumo.chamadas(), resumo.chamadas(), "Fonte ai_usage_logs.");
        var custo = new ContextoCusto(resumo, consulta);
        return List.of(
                chamadas(resumo, coberturaUso), usuariosAtivos(resumo), tokensPorChamada(resumo),
                chamadasComSucesso(resumo), custoTotal(custo), custoPorChamada(custo),
                orcamentoConsumido(custo), custoSemModelo(custo), daSeguranca(seguranca.met09()),
                daSeguranca(seguranca.met10()), utilidadePercebida(utilidade, consulta)
        );
    }

    private static Metrica utilidadePercebida(
            MetricasMvpRepository.ResumoUtilidade resumo, ConsultaMetricasSeguranca consulta
    ) {
        var percentualCobertura = percentual(resumo.registrosAvaliados(), resumo.registrosElegiveis());
        var amostraMinima = consulta.funcionarioId() == null
                ? AMOSTRA_MINIMA_AGREGADA : AMOSTRA_MINIMA_COLABORADOR;
        var conclusiva = resumo.registrosAvaliados() >= amostraMinima
                && percentualCobertura != null
                && percentualCobertura.compareTo(COBERTURA_MINIMA_UTILIDADE) >= 0;
        var cobertura = new Cobertura(resumo.registrosElegiveis(), resumo.registrosAvaliados(),
                percentualCobertura, conclusiva,
                "Registros bem-sucedidos com request_count > 0; mínimo de " + amostraMinima
                        + " avaliações e 20% de cobertura. Período definido por occurred_at.");
        var valor = conclusiva ? resumo.somaNotas().divide(
                BigDecimal.valueOf(resumo.registrosAvaliados()), ESCALA, RoundingMode.HALF_UP) : null;
        return new Metrica("MET-11", valor, "MEDIA_LIKERT_1_A_5",
                conclusiva ? Estado.CONCLUSIVO : Estado.INCONCLUSIVO, cobertura);
    }

    private static Metrica chamadas(MetricasMvpRepository.Resumo resumo, Cobertura cobertura) {
        return metrica("MET-01", BigDecimal.valueOf(resumo.chamadas()), "CHAMADAS", true, cobertura);
    }

    private static Metrica usuariosAtivos(MetricasMvpRepository.Resumo resumo) {
        return metrica("MET-02", percentual(resumo.usuariosAtivosComUso(), resumo.usuariosAtivos()), "PERCENTUAL",
                resumo.usuariosAtivos() > 0,
                cobertura(resumo.usuariosAtivos(), resumo.usuariosAtivos(), "Snapshot de elegibilidade de employees.active."));
    }

    private static Metrica tokensPorChamada(MetricasMvpRepository.Resumo resumo) {
        var coberturaTokens = cobertura(resumo.chamadas(), resumo.chamadasComTokens(), "Tokens de entrada e saida presentes.");
        return metrica("MET-03", dividir(resumo.tokensEntrada().add(resumo.tokensSaida()), resumo.chamadas()),
                "TOKENS_POR_CHAMADA", resumo.chamadas() > 0 && coberturaTokens.completa(), coberturaTokens);
    }

    private static Metrica chamadasComSucesso(MetricasMvpRepository.Resumo resumo) {
        var coberturaStatus = cobertura(resumo.chamadas(), resumo.chamadasComStatus(), "Status da requisicao presente.");
        return metrica("MET-04", percentual(resumo.chamadasComSucesso(), resumo.chamadas()), "PERCENTUAL",
                resumo.chamadas() > 0 && coberturaStatus.completa(), coberturaStatus);
    }

    private static Metrica custoTotal(ContextoCusto custo) {
        return metrica("MET-05", valorSeDisponivel(custo, custo.resumo().custoUsd()), "USD",
                custo.disponivel(), custo.cobertura());
    }

    private static Metrica custoPorChamada(ContextoCusto custo) {
        var disponivel = custo.disponivel() && custo.resumo().chamadas() > 0;
        var valor = disponivel ? dividir(custo.resumo().custoUsd(), custo.resumo().chamadas()) : null;
        return metrica("MET-06", valor, "USD_POR_CHAMADA", disponivel, custo.cobertura());
    }

    private static Metrica orcamentoConsumido(ContextoCusto custo) {
        var resumo = custo.resumo();
        var disponivel = custo.disponivel() && resumo.registrosOrcamento() > 0 && resumo.orcamentoUsd().signum() > 0;
        var valor = disponivel ? percentual(resumo.custoUsd(), resumo.orcamentoUsd()) : null;
        return metrica("MET-07", valor, "PERCENTUAL", disponivel,
                cobertura(resumo.registrosOrcamento(), resumo.registrosOrcamento(), "Orcamento USD do contrato."));
    }

    private static Metrica custoSemModelo(ContextoCusto custo) {
        var disponivel = custo.disponivel() && custo.resumo().custoUsd().signum() > 0;
        var valor = disponivel ? percentual(custo.resumo().custoSemModeloUsd(), custo.resumo().custoUsd()) : null;
        return metrica("MET-08", valor, "PERCENTUAL_CUSTO_SEM_MODELO", disponivel, custo.cobertura());
    }

    private static BigDecimal valorSeDisponivel(ContextoCusto custo, BigDecimal valor) {
        return custo.disponivel() ? valor : null;
    }

    private static Metrica daSeguranca(ResultadoMetricasSeguranca.MetricaUsoForaPolitica metrica) {
        return daSeguranca(metrica.metricId(), metrica.valor(), metrica.unidade(), metrica.status(), metrica.cobertura());
    }

    private static Metrica daSeguranca(ResultadoMetricasSeguranca.MetricaEventosSeguranca metrica) {
        return daSeguranca(metrica.metricId(), metrica.valor(), metrica.unidade(), metrica.status(), metrica.cobertura());
    }

    private static Metrica daSeguranca(String id, BigDecimal valor, String unidade,
                                       ResultadoMetricasSeguranca.StatusCalculo status,
                                       ResultadoMetricasSeguranca.Cobertura cobertura) {
        return new Metrica(id, valor, unidade, estado(status), new Cobertura(cobertura.total(),
                cobertura.comDadosObrigatorios(), cobertura.percentual(), cobertura.completa(), cobertura.observacao()));
    }

    private static Estado estado(ResultadoMetricasSeguranca.StatusCalculo status) {
        return status == ResultadoMetricasSeguranca.StatusCalculo.DISPONIVEL ? Estado.CONCLUSIVO : Estado.INCONCLUSIVO;
    }

    private static Metrica metrica(String id, BigDecimal valor, String unidade, boolean disponivel, Cobertura cobertura) {
        return new Metrica(id, disponivel ? valor : null, unidade,
                disponivel ? Estado.CONCLUSIVO : Estado.INCONCLUSIVO, cobertura);
    }

    private static Cobertura cobertura(long total, long validos, String observacao) {
        return new Cobertura(total, validos, percentual(validos, total), total > 0 && total == validos, observacao);
    }

    private static boolean periodoMensal(ConsultaMetricasSeguranca consulta) {
        return consulta.inicioInclusivo().toLocalTime().equals(LocalTime.MIDNIGHT)
                && consulta.fimExclusivo().toLocalTime().equals(LocalTime.MIDNIGHT)
                && consulta.inicioInclusivo().getDayOfMonth() == 1 && consulta.fimExclusivo().getDayOfMonth() == 1;
    }

    private static BigDecimal percentual(long numerador, long denominador) {
        return denominador == 0 ? null : BigDecimal.valueOf(numerador).multiply(CEM)
                .divide(BigDecimal.valueOf(denominador), ESCALA, RoundingMode.HALF_UP);
    }

    private static BigDecimal percentual(BigDecimal numerador, BigDecimal denominador) {
        return denominador.signum() == 0 ? null : numerador.multiply(CEM)
                .divide(denominador, ESCALA, RoundingMode.HALF_UP);
    }

    private static BigDecimal dividir(BigDecimal numerador, long denominador) {
        return denominador == 0 ? null : numerador.divide(BigDecimal.valueOf(denominador), ESCALA, RoundingMode.HALF_UP);
    }

    private record ContextoCusto(MetricasMvpRepository.Resumo resumo, boolean disponivel, Cobertura cobertura) {
        ContextoCusto(MetricasMvpRepository.Resumo resumo, ConsultaMetricasSeguranca consulta) {
            this(resumo, custoDisponivel(resumo, consulta), coberturaCusto(resumo, consulta));
        }
    }

    private static boolean custoDisponivel(MetricasMvpRepository.Resumo resumo, ConsultaMetricasSeguranca consulta) {
        return periodoMensal(consulta) && consulta.departamentoId() == null && consulta.funcionarioId() == null
                && resumo.registrosFaturamento() > 0
                && resumo.registrosFaturamento() == resumo.registrosFaturamentoUsd();
    }

    private static Cobertura coberturaCusto(MetricasMvpRepository.Resumo resumo, ConsultaMetricasSeguranca consulta) {
        var observacao = consulta.funcionarioId() != null
                ? "Faturamento sem dimensao confiavel de colaborador."
                : consulta.departamentoId() == null ? "Faturamento USD no periodo."
                : "Faturamento sem dimensao confiavel de departamento.";
        return cobertura(resumo.registrosFaturamento(), resumo.registrosFaturamentoUsd(), observacao);
    }
}
