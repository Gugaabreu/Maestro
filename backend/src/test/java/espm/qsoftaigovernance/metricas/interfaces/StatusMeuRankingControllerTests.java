package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StatusMeuRankingControllerTests {
    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 9, 1, 0, 0);
    private static final LocalDateTime FIM = LocalDateTime.of(2026, 10, 1, 0, 0);

    @Test
    void informaSomenteSeOColaboradorAutenticadoEstaNoTop() {
        var ranking = mock(RankingMetricasUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("EMP", "FUNC"));
        when(ranking.colaboradorEstaNoTop("EMP", "FUNC", new ConsultaRanking(INICIO, FIM, null)))
                .thenReturn(true);

        var resposta = new StatusMeuRankingController(ranking, escopo).consultar("EMP", INICIO, FIM);

        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).isEqualTo(new StatusMeuRankingController.StatusRanking(true));
        verify(ranking).colaboradorEstaNoTop("EMP", "FUNC", new ConsultaRanking(INICIO, FIM, null));
    }

    @Test
    void rejeitaEmpresaDiferenteDaIdentidadeAutenticada() {
        var ranking = mock(RankingMetricasUseCase.class);
        var escopo = mock(EscopoEmpresaUseCase.class);
        when(escopo.exigirAvaliacaoUtilidade())
                .thenReturn(new EscopoEmpresaUseCase.ContextoAvaliacaoUtilidade("OUTRA-EMP", "FUNC"));

        assertThatThrownBy(() -> new StatusMeuRankingController(ranking, escopo)
                .consultar("EMP", INICIO, FIM))
                .isInstanceOf(RankingInvalidoException.class)
                .hasMessageContaining("Empresa inválida");
    }

    @Test
    void rejeitaEmpresaOuPeriodoInvalidosAntesDeConsultarIdentidade() {
        var controller = new StatusMeuRankingController(
                mock(RankingMetricasUseCase.class), mock(EscopoEmpresaUseCase.class));

        assertThatThrownBy(() -> controller.consultar(" ", INICIO, FIM))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", null, FIM))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", INICIO, null))
                .isInstanceOf(RankingInvalidoException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", FIM, INICIO))
                .isInstanceOf(RankingInvalidoException.class);
    }
}
