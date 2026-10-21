package espm.qsoftaigovernance.metricas.application.internal;

import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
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
    void normalizaMet09ComDirecaoInversaEAtribuiDesempateDeterministico() {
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
        assertThat(resultado.colaboradores().getFirst().pontuacaoFinal()).isEqualByComparingTo("1.00000000");
        assertThat(resultado.colaboradores().get(1).pontuacaoFinal()).isEqualByComparingTo("0.28571429");
        assertThat(resultado.colaboradores().getFirst().dentroDoTop()).isTrue();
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
    void calculaTopDoisComVinteColaboradoresElegiveis() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(pesos.consultar("EMP")).thenReturn(Optional.of(new PesosRanking(3, 3, 3, true)));
        var colaboradores = java.util.stream.IntStream.range(0, 20)
                .mapToObj(indice -> dados(String.format("FUNC-%02d", indice), "Nome", String.valueOf(indice + 1), "90", "1"))
                .toList();
        when(repositorio.listar(eq("EMP"), any())).thenReturn(colaboradores);

        var resultado = service(repositorio, pesos, escopo).consultarRanking("EMP", CONSULTA);

        assertThat(resultado.quantidadePosicoes()).isEqualTo(2);
        assertThat(resultado.colaboradores()).filteredOn(item -> item.dentroDoTop()).hasSize(2);
    }

    @Test
    void alterarPesosMudaAOrdenacaoSemTransferirCalculoAoCliente() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirConsultaRanking("EMP", null)).thenReturn(contextoEmpresa());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of(
                dados("TOKENS", "Mais tokens", "100", "50", "0"),
                dados("SUCESSO", "Mais sucesso", "10", "100", "0")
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
    void preservaDepartamentoImpostoPeloGestorEAuditaAdministradorDaPlataforma() {
        var repositorio = mock(RankingMetricasRepository.class);
        var pesos = mock(PesosRankingRepository.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        var auditoria = mock(AuditarConsultaPrivilegiadaUseCase.class);
        var contexto = new EscopoEmpresaUseCase.ContextoMetricas(null, "DEP-REAL", "DEP-REAL", "ADMIN-PLATAFORMA");
        when(escopo.exigirConsultaRanking("EMP", "DEP-FORJADO")).thenReturn(contexto);
        when(pesos.consultar("EMP")).thenReturn(Optional.empty());
        when(repositorio.listar(eq("EMP"), any())).thenReturn(List.of());

        service(repositorio, pesos, escopo, auditoria).consultarRanking("EMP", new ConsultaRanking(
                CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP-FORJADO"));

        verify(repositorio).listar(eq("EMP"), eq(new ConsultaRanking(CONSULTA.inicioInclusivo(), CONSULTA.fimExclusivo(), "DEP-REAL")));
        verify(auditoria).registrarPermitido("ADMIN-PLATAFORMA", null, "EMP", "ranking-platform-admin-scope");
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

    private static RankingMetricasRepository.MetricasColaborador dados(String id, String nome, String met03, String met04, String met09) {
        return new RankingMetricasRepository.MetricasColaborador(id, nome, new BigDecimal(met03), true,
                new BigDecimal(met04), true, new BigDecimal(met09), true);
    }

    private static EscopoEmpresaUseCase.ContextoMetricas contextoEmpresa() {
        return new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null);
    }

    private static RankingMetricasService service(RankingMetricasRepository repositorio, PesosRankingRepository pesos,
                                                  EscopoEmpresaUseCase escopo) {
        return service(repositorio, pesos, escopo, mock(AuditarConsultaPrivilegiadaUseCase.class));
    }

    private static RankingMetricasService service(RankingMetricasRepository repositorio, PesosRankingRepository pesos,
                                                  EscopoEmpresaUseCase escopo, AuditarConsultaPrivilegiadaUseCase auditoria) {
        return new RankingMetricasService(repositorio, pesos, escopo, auditoria);
    }
}
