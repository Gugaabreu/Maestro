package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConsultarMetricasMvpServiceTests {
    @Test
    void calculaAsOnzeMetricasComMesmaEmpresaEPeriodo() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                100, 90, 100, new BigDecimal("1000"), new BigDecimal("500"), 100, 10, 20,
                1, 1, new BigDecimal("50"), new BigDecimal("10"), 1, new BigDecimal("100")));
        when(repositorio.resumirUtilidade(any(), any()))
                .thenReturn(new MetricasMvpRepository.ResumoUtilidade(50, 15, new BigDecimal("60")));
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.formulaVersion()).isEqualTo("1.0-rc7");
        assertThat(resultado.metricas()).hasSize(11);
        assertThat(resultado.metricas()).extracting(item -> item.metricId()).containsExactly(
                "MET-01", "MET-02", "MET-03", "MET-04", "MET-05", "MET-06", "MET-07", "MET-08", "MET-09", "MET-10", "MET-11");
        assertThat(resultado.metricas().get(0).valor()).isEqualByComparingTo("100");
        assertThat(resultado.metricas().get(1).valor()).isEqualByComparingTo("50.00000000");
        assertThat(resultado.metricas().get(2).valor()).isEqualByComparingTo("15.00000000");
        assertThat(resultado.metricas().get(3).valor()).isEqualByComparingTo("90.00000000");
        assertThat(resultado.metricas().get(4).valor()).isEqualByComparingTo("50");
        assertThat(resultado.metricas().get(5).valor()).isEqualByComparingTo("0.50000000");
        assertThat(resultado.metricas().get(6).valor()).isEqualByComparingTo("50.00000000");
        assertThat(resultado.metricas().get(7).valor()).isEqualByComparingTo("20.00000000");
        assertThat(resultado.metricas().get(10).valor()).isEqualByComparingTo("4.00000000");
        assertThat(resultado.metricas().get(10).cobertura().percentual()).isEqualByComparingTo("30.00000000");
    }

    @Test
    void exigeCincoAvaliacoesNoEscopoIndividualENaoPonderaPorQuantidadeDeChamadas() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null, "USER-1");
        when(repositorio.resumir(any(), any())).thenReturn(resumoVazio());
        when(repositorio.resumirUtilidade(any(), any()))
                .thenReturn(new MetricasMvpRepository.ResumoUtilidade(20, 5, new BigDecimal("19")));
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var met11 = service(repositorio, seguranca, consulta).consultar("EMP", consulta).metricas().get(10);

        assertThat(met11.valor()).isEqualByComparingTo("3.80000000");
        assertThat(met11.estado()).isEqualTo(
                espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.CONCLUSIVO);
        assertThat(met11.cobertura().completa()).isTrue();
    }

    @Test
    void mantemMet11InconclusivaSemAmostraOuCoberturaSuficiente() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = consultaMensal();
        when(repositorio.resumir(any(), any())).thenReturn(resumoVazio());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));
        when(repositorio.resumirUtilidade(any(), any()))
                .thenReturn(new MetricasMvpRepository.ResumoUtilidade(100, 9, new BigDecimal("45")));

        var met11 = service(repositorio, seguranca, consulta).consultar("EMP", consulta).metricas().get(10);
        assertThat(met11.valor()).isNull();
        assertThat(met11.cobertura().percentual()).isEqualByComparingTo("9.00000000");
        assertThat(met11.cobertura().completa()).isFalse();
    }

    @Test
    void retornaInconclusivoParaMetricasDeCustoQuandoFonteNaoPermiteORecorte() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 2, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, "DEP-1");
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                10, 10, 10, new BigDecimal("100"), new BigDecimal("50"), 10, 1, 1,
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.metricas().subList(4, 8)).allSatisfy(metrica -> {
            assertThat(metrica.estado()).isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO);
            assertThat(metrica.valor()).isNull();
        });
    }

    @Test
    void naoTransformaDenominadorAusenteEmZero() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0,
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.metricas().get(0).valor()).isEqualByComparingTo("0");
        assertThat(resultado.metricas().subList(1, 8)).allSatisfy(metrica -> {
            assertThat(metrica.estado()).isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO);
            assertThat(metrica.valor()).isNull();
        });
    }

    @Test
    void marcaCustoComoInconclusivoParaCadaLimitacaoDaFonteFinanceira() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var mensal = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
        var porDepartamento = new ConsultaMetricasSeguranca(mensal.inicioInclusivo(), mensal.fimExclusivo(), null, "DEP-1");
        var inicioComHorario = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 12, 0), mensal.fimExclusivo(), null, null);
        var fimComHorario = new ConsultaMetricasSeguranca(mensal.inicioInclusivo(), LocalDateTime.of(2026, 8, 1, 12, 0), null, null);
        var fimForaDoMes = new ConsultaMetricasSeguranca(mensal.inicioInclusivo(), LocalDateTime.of(2026, 8, 2, 0, 0), null, null);
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                1, 1, 1, BigDecimal.ONE, BigDecimal.ONE, 1, 1, 1, 1, 0,
                BigDecimal.ONE, BigDecimal.ZERO, 1, BigDecimal.ONE));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenAnswer(invocacao -> seguranca(invocacao.getArgument(1)));

        for (var consulta : List.of(mensal, porDepartamento, inicioComHorario, fimComHorario, fimForaDoMes)) {
            var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);
            assertThat(resultado.metricas().subList(4, 8)).allSatisfy(metrica -> {
                assertThat(metrica.estado()).isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO);
                assertThat(metrica.valor()).isNull();
            });
        }
    }

    @Test
    void mantemCustoTotalValidoENaoFabricaRazoesComDenominadoresFinanceirosNulos() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 1, 1,
                BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.metricas().get(4).estado()).isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.CONCLUSIVO);
        assertThat(resultado.metricas().get(4).valor()).isEqualByComparingTo("0");
        assertThat(resultado.metricas().subList(5, 8)).allSatisfy(metrica -> {
            assertThat(metrica.estado()).isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO);
            assertThat(metrica.valor()).isNull();
        });
    }

    @Test
    void naoCalculaTokensOuSucessoComCoberturaParcialDaFonte() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                10, 8, 8, new BigDecimal("100"), new BigDecimal("50"), 9, 1, 1,
                0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.metricas().get(2).valor()).isNull();
        assertThat(resultado.metricas().get(2).cobertura().comDadosObrigatorios()).isEqualTo(9);
        assertThat(resultado.metricas().get(3).valor()).isNull();
        assertThat(resultado.metricas().get(3).cobertura().comDadosObrigatorios()).isEqualTo(8);
    }

    @Test
    void naoExpoeCustosCorporativosComoIndicadoresDoColaborador() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var consulta = new ConsultaMetricasSeguranca(
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0),
                null, null, "USER-1"
        );
        when(repositorio.resumir(any(), any())).thenReturn(new MetricasMvpRepository.Resumo(
                10, 10, 10, new BigDecimal("100"), new BigDecimal("50"), 10, 1, 1,
                1, 1, new BigDecimal("20"), BigDecimal.ZERO, 1, new BigDecimal("100")
        ));
        when(repositorio.resumirUtilidade(any(), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(any(), any())).thenReturn(seguranca(consulta));

        var resultado = service(repositorio, seguranca, consulta).consultar("EMP", consulta);

        assertThat(resultado.metricas().subList(4, 8)).allSatisfy(metrica -> {
            assertThat(metrica.estado()).isEqualTo(
                    espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO
            );
            assertThat(metrica.valor()).isNull();
        });
        assertThat(resultado.metricas().get(4).cobertura().observacao()).contains("colaborador");
    }

    @Test
    void impoeEscopoDoColaboradorMesmoQuandoAConsultaTentaForjarFiltros() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
        var solicitada = new ConsultaMetricasSeguranca(
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0),
                "TOOL-1", "DEP-FORJADO", "USER-FORJADO"
        );
        when(escopo.exigirConsultaMetricas("EMP", "DEP-FORJADO"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas("USER-1", null, "DEP-1", null));
        when(repositorio.resumir(eq("EMP"), any())).thenReturn(resumoVazio());
        when(repositorio.resumirUtilidade(eq("EMP"), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(eq("EMP"), any())).thenAnswer(invocacao -> seguranca(invocacao.getArgument(1)));

        new ConsultarMetricasMvpService(repositorio, seguranca, escopo, auditoria)
                .consultar("EMP", solicitada);

        var efetiva = ArgumentCaptor.forClass(ConsultaMetricasSeguranca.class);
        verify(repositorio).resumir(eq("EMP"), efetiva.capture());
        assertThat(efetiva.getValue().ferramentaId()).isEqualTo("TOOL-1");
        assertThat(efetiva.getValue().departamentoId()).isNull();
        assertThat(efetiva.getValue().funcionarioId()).isEqualTo("USER-1");
    }

    @Test
    void bloqueiaEscopoInvalidoAntesDeConsultarOsRepositorios() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
        var consulta = consultaMensal();
        when(escopo.exigirConsultaMetricas("EMP", null)).thenThrow(new AcessoEmpresaNegadoException());

        assertThatThrownBy(() -> new ConsultarMetricasMvpService(repositorio, seguranca, escopo, auditoria)
                .consultar("EMP", consulta)).isInstanceOf(AcessoEmpresaNegadoException.class);

        verify(repositorio, never()).resumir(any(), any());
        verify(seguranca, never()).consultar(any(), any());
    }

    @Test
    void auditaAdministradorDaPlataformaAposConcluirOCalculoEFalhaFechada() {
        var repositorio = mock(MetricasMvpRepository.class);
        var seguranca = mock(ConsultarMetricasSegurancaUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
        var consulta = consultaMensal();
        when(escopo.exigirConsultaMetricas("EMP", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, "PLATFORM-1"));
        when(repositorio.resumir(eq("EMP"), any())).thenReturn(resumoVazio());
        when(repositorio.resumirUtilidade(eq("EMP"), any())).thenReturn(utilidadeVazia());
        when(seguranca.consultar(eq("EMP"), any())).thenAnswer(invocacao -> seguranca(invocacao.getArgument(1)));

        var service = new ConsultarMetricasMvpService(repositorio, seguranca, escopo, auditoria);
        service.consultar("EMP", consulta);

        var ordem = inOrder(repositorio, seguranca, auditoria);
        ordem.verify(repositorio).resumir(eq("EMP"), any());
        ordem.verify(seguranca).consultar(eq("EMP"), any());
        ordem.verify(auditoria).registrarPermitido(
                "PLATFORM-1", null, "EMP", "metrics-platform-admin-scope"
        );

        doThrow(new IllegalStateException("auditoria indisponível")).when(auditoria)
                .registrarPermitido("PLATFORM-1", null, "EMP", "metrics-platform-admin-scope");
        assertThatThrownBy(() -> service.consultar("EMP", consulta))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("auditoria indisponível");
    }

    private static ConsultaMetricasSeguranca consultaMensal() {
        return new ConsultaMetricasSeguranca(LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null);
    }

    private static MetricasMvpRepository.Resumo resumoVazio() {
        return new MetricasMvpRepository.Resumo(0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO,
                0, 0, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO);
    }

    private static MetricasMvpRepository.ResumoUtilidade utilidadeVazia() {
        return new MetricasMvpRepository.ResumoUtilidade(0, 0, BigDecimal.ZERO);
    }

    private static ConsultarMetricasMvpService service(
            MetricasMvpRepository repositorio,
            ConsultarMetricasSegurancaUseCase seguranca,
            ConsultaMetricasSeguranca consulta
    ) {
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaMetricas("EMP", consulta.departamentoId()))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(
                        consulta.funcionarioId(), consulta.departamentoId()
                ));
        return new ConsultarMetricasMvpService(
                repositorio, seguranca, escopo, mock(AuditarConsultaPrivilegiadaUseCase.class)
        );
    }

    private static ResultadoMetricasSeguranca seguranca(ConsultaMetricasSeguranca consulta) {
        var cobertura = new ResultadoMetricasSeguranca.Cobertura(100, 100, new BigDecimal("100"), true, "ok");
        return new ResultadoMetricasSeguranca("1.0-rc1", consulta.inicioInclusivo(), consulta.fimExclusivo(),
                new ResultadoMetricasSeguranca.MetricaUsoForaPolitica("MET-09", "r", 100, 0, BigDecimal.ZERO,
                        "PERCENTUAL", ResultadoMetricasSeguranca.StatusCalculo.DISPONIVEL, cobertura, List.of()),
                new ResultadoMetricasSeguranca.MetricaEventosSeguranca("MET-10", "r", 0, 100, BigDecimal.ZERO,
                        "EVENTOS_POR_10000_CHAMADAS", ResultadoMetricasSeguranca.StatusCalculo.DISPONIVEL, cobertura, List.of()));
    }
}
