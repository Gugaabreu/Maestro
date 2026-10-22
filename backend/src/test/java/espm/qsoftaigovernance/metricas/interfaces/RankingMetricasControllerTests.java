package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RankingMetricasControllerTests {

    private static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-10-21T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void usaUltimoMesCompletoQuandoPeriodoNaoEInformado() {
        var useCase = mock(RankingMetricasUseCase.class);
        var inicio = LocalDateTime.of(2026, 9, 1, 0, 0);
        var fim = LocalDateTime.of(2026, 10, 1, 0, 0);
        when(useCase.consultarRanking("EMP-1", new ConsultaRanking(inicio, fim, null)))
                .thenReturn(resultado(inicio, fim));

        var resposta = new RankingMetricasController(useCase, RELOGIO)
                .consultarRanking("EMP-1", null, null, null);

        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).isNotNull();
        assertThat(resposta.getBody().periodo().inicioInclusivo()).isEqualTo(inicio);
        assertThat(resposta.getBody().metricas()).extracting(RankingMetricasController.MetricaUsadaResposta::direcao)
                .containsExactly("MENOR_MELHOR", "MAIOR_MELHOR", "MENOR_MELHOR");
        verify(useCase).consultarRanking("EMP-1", new ConsultaRanking(inicio, fim, null));
    }

    @Test
    void encaminhaPeriodoEDepartamentoExplicitosSemAlterarContrato() {
        var useCase = mock(RankingMetricasUseCase.class);
        var inicio = LocalDateTime.of(2026, 7, 1, 0, 0);
        var fim = LocalDateTime.of(2026, 9, 1, 0, 0);
        when(useCase.consultarRanking("EMP-1", new ConsultaRanking(inicio, fim, "DEP-1")))
                .thenReturn(resultado(inicio, fim));

        new RankingMetricasController(useCase, RELOGIO)
                .consultarRanking("EMP-1", inicio, fim, "DEP-1");

        verify(useCase).consultarRanking("EMP-1", new ConsultaRanking(inicio, fim, "DEP-1"));
    }

    @Test
    void rejeitaPeriodoParcialOuInvertido() {
        var controller = new RankingMetricasController(mock(RankingMetricasUseCase.class), RELOGIO);
        var instante = LocalDateTime.of(2026, 9, 1, 0, 0);

        assertThatThrownBy(() -> controller.consultarRanking("EMP-1", instante, null, null))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultarRanking("EMP-1", null, instante, null))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultarRanking("EMP-1", instante, instante, null))
                .isInstanceOf(RankingInvalidoException.class);
    }

    @Test
    void rejeitaIdentificadoresInvalidosAntesDeConsultarAplicacao() {
        var controller = new RankingMetricasController(mock(RankingMetricasUseCase.class), RELOGIO);

        assertThatThrownBy(() -> controller.consultarPesos(" "))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultarRanking("EMP-1", null, null, "DEP\0INVÁLIDO"))
                .isInstanceOf(RankingInvalidoException.class);
    }

    @Test
    void consultaESalvaPesosMapeandoConfiguracaoPadraoEPersonalizada() {
        var useCase = mock(RankingMetricasUseCase.class);
        when(useCase.consultarPesos("EMP-1")).thenReturn(PesosRanking.PADRAO);
        when(useCase.salvarPesos("EMP-1", new PesosRanking(5, 4, 1, true)))
                .thenReturn(new PesosRanking(5, 4, 1, true));
        var controller = new RankingMetricasController(useCase, RELOGIO);

        var padrao = controller.consultarPesos("EMP-1").getBody();
        var salvo = controller.salvarPesos("EMP-1", new RankingMetricasController.PesosRequest(5, 4, 1)).getBody();

        assertThat(padrao).isEqualTo(new RankingMetricasController.PesosResposta(3, 3, 3, false));
        assertThat(salvo).isEqualTo(new RankingMetricasController.PesosResposta(5, 4, 1, true));
    }

    private static ResultadoRanking resultado(LocalDateTime inicio, LocalDateTime fim) {
        return new ResultadoRanking("ranking-v2-zscore-1", inicio, fim, PesosRanking.PADRAO, 0, List.of());
    }
}
