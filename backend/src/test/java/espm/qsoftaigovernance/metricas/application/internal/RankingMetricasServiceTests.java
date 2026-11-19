package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking.Colaborador;
import espm.qsoftaigovernance.metricas.application.spi.PesosRankingRepository;
import espm.qsoftaigovernance.metricas.application.spi.RankingMetricasRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RankingMetricasServiceTests {
    private static final ConsultaRanking CONSULTA = new ConsultaRanking(
            LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0), null
    );

    @Test
    void normalizaMet03EMet09ComoMenorMelhorECalculaZScore() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(1, 1, 5, true)));
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("FUNC-B", "Bia", "20", "90", "20"), dados("FUNC-A", "Ana", "20", "90", "10")
        ));

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.quantidadePosicoes()).isEqualTo(1);
        assertThat(resultado.colaboradores()).extracting(item -> item.funcionarioId()).containsExactly("FUNC-A", "FUNC-B");
        assertThat(resultado.formulaVersion()).isEqualTo("ranking-v2-zscore-1");
        assertThat(resultado.colaboradores().getFirst().pontuacaoFinal()).isEqualByComparingTo("0.71428571");
        assertThat(resultado.colaboradores().get(1).pontuacaoFinal()).isEqualByComparingTo("-0.71428571");
        assertThat(resultado.colaboradores().getFirst().dentroDoTop()).isTrue();
        assertThat(resultado.colaboradores().get(1).dentroDoTop()).isFalse();
    }

    @Test
    void desempataPontuacoesIguaisPeloIdentificadorDoFuncionario() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(3, 3, 3, true)));
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("FUNC-B", "Bia", "20", "90", "10"),
                dados("FUNC-A", "Ana", "20", "90", "10")
        ));

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.colaboradores()).extracting(item -> item.funcionarioId())
                .containsExactly("FUNC-A", "FUNC-B");
        assertThat(resultado.colaboradores()).extracting(item -> item.pontuacaoFinal())
                .allMatch(pontuacao -> pontuacao.compareTo(BigDecimal.ZERO) == 0);
        assertThat(resultado.colaboradores()).extracting(item -> item.posicao()).containsOnly(1);
        assertThat(resultado.colaboradores()).extracting(item -> item.dentroDoTop()).containsOnly(true);
    }

    @Test
    void naoConverteDadosAusentesEmZeroEMarcaColaboradorInelegivel() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("FUNC-1", "Com dados", "10", "90", "2"),
                new RankingMetricasRepository.MetricasColaborador("FUNC-2", "Sem tokens", null, false,
                        new BigDecimal("80"), true, new BigDecimal("1"), true)
        ));

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.pesos()).isEqualTo(PesosRanking.PADRAO);
        assertThat(resultado.colaboradores().get(1).estadoDados().name()).isEqualTo("INELEGIVEL_DADOS_INSUFICIENTES");
        assertThat(resultado.colaboradores().get(1).pontuacaoFinal()).isNull();
        assertThat(resultado.colaboradores().get(1).metricasInconclusivas()).containsExactly("MET-03");
    }

    @Test
    void calculaQuantidadeDePosicoesNosLimitesDeCadaFaixa() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(3, 3, 3, true)));
        var service = service(repositorio, pesos, escopo);
        for (var caso : List.of(new int[]{1, 1}, new int[]{5, 1}, new int[]{6, 2}, new int[]{10, 2},
                new int[]{11, 3}, new int[]{16, 3}, new int[]{19, 3}, new int[]{20, 4},
                new int[]{39, 4}, new int[]{40, 5}, new int[]{59, 5}, new int[]{60, 6},
                new int[]{79, 6}, new int[]{80, 7}, new int[]{99, 7})) {
            var colaboradores = java.util.stream.IntStream.range(0, caso[0])
                    .mapToObj(indice -> dados(String.format("FUNC-%02d", indice), "Nome",
                            String.valueOf(indice + 1), "90", "1"))
                    .toList();
            when(repositorio.listar(eq("EMP"), any())).thenReturn(colaboradores);

            var resultado = service.consultarRanking("EMP", CONSULTA);

            assertThat(resultado.quantidadePosicoes()).isEqualTo(caso[1]);
            assertThat(resultado.colaboradores()).filteredOn(item -> item.dentroDoTop()).hasSize(caso[1]);
        }
    }

    @Test
    void incluiTodosOsEmpatadosNaPosicaoLimiteDoTopK() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(5, 1, 1, true)));
        var colaboradores = new java.util.ArrayList<RankingMetricasRepository.MetricasColaborador>();
        colaboradores.add(dados("FUNC-00", "Primeiro", "0", "90", "0"));
        colaboradores.add(dados("FUNC-01", "Segundo", "1", "90", "0"));
        colaboradores.add(dados("FUNC-02", "Empate A", "2", "90", "0"));
        colaboradores.add(dados("FUNC-03", "Empate B", "2", "90", "0"));
        colaboradores.add(dados("FUNC-04", "Empate C", "2", "90", "0"));
        for (int valor = 4; valor <= 18; valor++) {
            colaboradores.add(dados(String.format("FUNC-%02d", valor + 1), "Pessoa", String.valueOf(valor), "90", "0"));
        }
        when(repositorio.listar(eq("EMP"), any())).thenReturn(colaboradores);

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.quantidadePosicoes()).isEqualTo(4);
        assertThat(resultado.colaboradores()).filteredOn(Colaborador::dentroDoTop).hasSize(5);
        assertThat(resultado.colaboradores()).filteredOn(item -> item.posicao() == 3)
                .extracting(Colaborador::funcionarioId).containsExactly("FUNC-02", "FUNC-03", "FUNC-04");
    }

    @Test
    void alterarPesosMudaAOrdenacaoSemTransferirCalculoAoCliente() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("TOKENS", "Menos tokens", "10", "50", "0"),
                dados("SUCESSO", "Mais sucesso", "100", "100", "0")
        ));
        when(pesos.consultar("EMP")).thenReturn(
                Optional.of(new PesosRanking(5, 1, 1, true)),
                Optional.of(new PesosRanking(1, 5, 1, true))
        );
        var service = service(repositorio, pesos, escopo);

        var priorizandoTokens = service.consultarRanking("EMP", CONSULTA);
        var priorizandoSucesso = service.consultarRanking("EMP", CONSULTA);

        assertThat(priorizandoTokens.colaboradores().getFirst().funcionarioId()).isEqualTo("TOKENS");
        assertThat(priorizandoSucesso.colaboradores().getFirst().funcionarioId()).isEqualTo("SUCESSO");
    }

    @Test
    void rejeitaPesosForaDaEscalaLikert() {
        assertThatThrownBy(() -> new PesosRanking(0, 3, 3, true))
                .isInstanceOf(espm.qsoftaigovernance.metricas.application.RankingInvalidoException.class);
        assertThatThrownBy(() -> new PesosRanking(3, 6, 3, true))
                .isInstanceOf(espm.qsoftaigovernance.metricas.application.RankingInvalidoException.class);
    }

    @Test
    void rejeitaAdministradorDaPlataformaParaRanking() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var contexto = new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP-REAL", "DEP-REAL", "ADMIN-PLATAFORMA");
        when(escopo.exigirConsultaRanking("EMP", "DEP-FORJADO")).thenReturn(contexto);

        assertThatThrownBy(() -> service(repositorio, pesos, escopo).consultarRanking("EMP", new ConsultaRanking(
                CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP-FORJADO")))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        verify(repositorio, org.mockito.Mockito.never()).listar(any(), any());
    }

    @Test
    void gestorUsaSomenteODepartamentoImpostoPeloBackend() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var contexto = new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP-REAL", "DEP-REAL", null);
        when(escopo.exigirConsultaRanking("EMP", "DEP-FORJADO")).thenReturn(contexto);
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of());

        service(repositorio, pesos, escopo).consultarRanking("EMP", new ConsultaRanking(
                CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP-FORJADO"));

        verify(repositorio).listar(eq("EMP"), eq(new ConsultaRanking(CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP-REAL")));
    }

    @Test
    void salvaPesosConfiguradosSomenteDepoisDeAutorizarAdministracao() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var solicitados = new PesosRanking(5, 2, 1, false);

        var resultado = service(repositorio, pesos, escopo).salvarPesos("EMP", solicitados);

        assertThat(resultado).isEqualTo(new PesosRanking(5, 2, 1, true));
        verify(escopo).exigirAdministracaoRanking("EMP");
        verify(pesos).salvar("EMP", resultado);
    }

    @Test
    void rejeitaConsultaEPesosAusentes() {
        var service = service(mock(RankingMetricasRepository.class), mock(PesosRankingRepository.class),
                mock(EscopoEmpresaUseCase.class));

        assertThatThrownBy(() -> service.consultarRanking("EMP", null))
                .isInstanceOf(espm.qsoftaigovernance.metricas.application.RankingInvalidoException.class);
        assertThatThrownBy(() -> service.salvarPesos("EMP", null))
                .isInstanceOf(espm.qsoftaigovernance.metricas.application.RankingInvalidoException.class);
    }

    @Test
    void exigeDepartamentoParaRankingAdministrativo() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));

        assertThatThrownBy(() -> service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA))
                .isInstanceOf(espm.qsoftaigovernance.metricas.application.RankingInvalidoException.class)
                .hasMessageContaining("departamento");
    }

    @Test
    void informaTodasAsMetricasPendentesEZeroPosicoesSemElegiveis() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                new RankingMetricasRepository.MetricasColaborador("FUNC-1", "Sem dados", null, false,
                        null, false, null, false)
        ));

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.quantidadePosicoes()).isZero();
        assertThat(resultado.colaboradores().getFirst().metricasInconclusivas())
                .containsExactly("MET-03", "MET-04", "MET-09");
    }

    @Test
    void marcaComoInelegivelMetricasPresentesComCoberturaIncompleta() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                new RankingMetricasRepository.MetricasColaborador("FUNC-03", "Tokens parciais",
                        new BigDecimal("10"), false, new BigDecimal("90"), true, new BigDecimal("1"), true),
                new RankingMetricasRepository.MetricasColaborador("FUNC-04", "Sucesso parcial",
                        new BigDecimal("10"), true, new BigDecimal("90"), false, new BigDecimal("1"), true),
                new RankingMetricasRepository.MetricasColaborador("FUNC-09", "Politica parcial",
                        new BigDecimal("10"), true, new BigDecimal("90"), true, new BigDecimal("1"), false)
        ));

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.quantidadePosicoes()).isZero();
        assertThat(resultado.colaboradores()).extracting(Colaborador::funcionarioId)
                .containsExactly("FUNC-03", "FUNC-04", "FUNC-09");
        assertThat(resultado.colaboradores()).extracting(Colaborador::metricasInconclusivas)
                .containsExactly(List.of("MET-03"), List.of("MET-04"), List.of("MET-09"));
    }

    @Test
    void informaQuandoOColaboradorAutenticadoEstaNoTopDoProprioDepartamento() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP", "FUNC-1"));
        when(repositorio.departamentoDoColaborador("EMP", "FUNC-1")).thenReturn(Optional.of("DEP"));
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar("EMP", new ConsultaRanking(
                CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP")))
                .thenReturn(List.of(dados("FUNC-1", "Ana", "10", "90", "1")));

        var dentroDoTop = service(repositorio, pesos, escopo)
                .colaboradorEstaNoTop("EMP", "FUNC-1", CONSULTA);

        assertThat(dentroDoTop).isTrue();
    }

    @Test
    void informaQuandoOutroColaboradorOcupaOTop() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP", "FUNC-ALVO"));
        when(repositorio.departamentoDoColaborador("EMP", "FUNC-ALVO")).thenReturn(Optional.of("DEP"));
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(5, 1, 1, true)));
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("FUNC-ALVO", "Alvo", "100", "90", "1"),
                dados("FUNC-TOP", "Top", "10", "90", "1"),
                dados("FUNC-2", "Segundo", "20", "90", "1"),
                dados("FUNC-3", "Terceiro", "30", "90", "1")
        ));

        var dentroDoTop = service(repositorio, pesos, escopo)
                .colaboradorEstaNoTop("EMP", "FUNC-ALVO", CONSULTA);

        assertThat(dentroDoTop).isFalse();
    }

    @Test
    void retornaFalsoQuandoOColaboradorNaoPossuiDepartamentoAtivo() {
        var repositorio = mock(RankingMetricasRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP", "FUNC"));
        when(repositorio.departamentoDoColaborador("EMP", "FUNC")).thenReturn(Optional.empty());

        assertThat(service(repositorio, mock(PesosRankingRepository.class), escopo)
                .colaboradorEstaNoTop("EMP", "FUNC", CONSULTA)).isFalse();
    }

    @Test
    void impedeConsultarStatusDeOutraEmpresaOuOutroColaborador() {
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP", "FUNC"));
        var service = service(mock(RankingMetricasRepository.class), mock(PesosRankingRepository.class), escopo);

        assertThatThrownBy(() -> service.colaboradorEstaNoTop("OUTRA-EMP", "FUNC", CONSULTA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        assertThatThrownBy(() -> service.colaboradorEstaNoTop("EMP", "OUTRO-FUNC", CONSULTA))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    private static RankingMetricasRepository.MetricasColaborador dados(String id, String nome, String met03, String met04, String met09) {
        return new RankingMetricasRepository.MetricasColaborador(id, nome, new BigDecimal(met03), true,
                new BigDecimal(met04), true, new BigDecimal(met09), true);
    }

    private static EscopoEmpresaUseCase.ContextoMetricas contextoEmpresa() {
        return new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP", null, null);
    }

    private static RankingMetricasService service(RankingMetricasRepository repositorio, PesosRankingRepository pesos,
                                                  EscopoEmpresaUseCase escopo) {
        return new RankingMetricasService(repositorio, pesos, escopo);
    }
}
