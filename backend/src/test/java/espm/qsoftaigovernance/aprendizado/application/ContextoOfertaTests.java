package espm.qsoftaigovernance.aprendizado.application;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.ContextoOferta;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContextoOfertaTests {

    @ParameterizedTest
    @ValueSource(strings = {"PAINEL_COLABORADOR", "PAINEL_ADMIN"})
    void painelSemJanelaAceitaSomenteATela(String tela) {
        assertThatCode(() -> new ContextoOferta(Tela.valueOf(tela), null, null))
                .doesNotThrowAnyException();
    }

    @Test
    void painelSemJanelaRecusaDatas() {
        rejeita(Tela.PAINEL_COLABORADOR, LocalDate.of(2026, 8, 1), null);
        rejeita(Tela.PAINEL_COLABORADOR, null, LocalDate.of(2026, 10, 1));
        rejeita(Tela.PAINEL_ADMIN, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 1));
    }

    @Test
    void gestorExigeJanelaCompleta() {
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR, null, null))
                .isInstanceOf(AprendizadoException.class);
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR,
                LocalDate.of(2026, 8, 1), null))
                .isInstanceOf(AprendizadoException.class);
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR,
                null, LocalDate.of(2026, 10, 1)))
                .isInstanceOf(AprendizadoException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 6})
    void gestorAceitaJanelasDoPainel(int meses) {
        var from = LocalDate.of(2026, 1, 1);
        assertThatCode(() -> new ContextoOferta(Tela.PAINEL_GESTOR, from, from.plusMonths(meses)))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4, 5, 7})
    void gestorRecusaJanelasForaDoPainel(int meses) {
        var from = LocalDate.of(2026, 1, 1);
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR, from, from.plusMonths(meses)))
                .isInstanceOf(AprendizadoException.class);
    }

    @Test
    void gestorRecusaDatasQueNaoComecamNoPrimeiroDiaDoMes() {
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR,
                LocalDate.of(2026, 1, 2), LocalDate.of(2026, 3, 1)))
                .isInstanceOf(AprendizadoException.class);
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 2)))
                .isInstanceOf(AprendizadoException.class);
    }

    @Test
    void gestorRecusaJanelaInvertida() {
        assertThatThrownBy(() -> new ContextoOferta(Tela.PAINEL_GESTOR,
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 1, 1)))
                .isInstanceOf(AprendizadoException.class);
    }

    @Test
    void telaNulaERecusada() {
        assertThatThrownBy(() -> new ContextoOferta(null, null, null))
                .isInstanceOf(AprendizadoException.class);
    }

    private static void rejeita(Tela tela, LocalDate from, LocalDate to) {
        assertThatThrownBy(() -> new ContextoOferta(tela, from, to))
                .isInstanceOf(AprendizadoException.class);
    }
}
