package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.spi.TokensForaPoliticaRepository;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokensForaPoliticaControllerTests {

    @Test
    void montaSerieMensalSemFabricarTokensQuandoOsDadosSaoIncompletos() {
        var mesesConsultados = new ArrayList<Integer>();
        TokensForaPoliticaRepository repository = (empresaId, inicio, fim, departamentoId, ferramentaId) -> {
            assertThat(empresaId).isEqualTo("EMP");
            assertThat(departamentoId).isEqualTo("DEP");
            assertThat(ferramentaId).isEqualTo("TOOL");
            mesesConsultados.add(inicio.getMonthValue());
            return switch (inicio.getMonthValue()) {
                case 1 -> new TokensForaPoliticaRepository.Resumo(0, 0, 0, 0, 0);
                case 2 -> new TokensForaPoliticaRepository.Resumo(3, 2, 1, 50, 1);
                default -> new TokensForaPoliticaRepository.Resumo(4, 4, 2, 80, 0);
            };
        };
        var acessoVerificado = new boolean[1];
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoId) {
                acessoVerificado[0] = "EMP".equals(empresaId) && "DEP".equals(departamentoId);
                return new ContextoMetricas(null, departamentoId);
            }
        };

        var resposta = new TokensForaPoliticaController(repository, escopo).consultar(
                "EMP", YearMonth.of(2026, 1), YearMonth.of(2026, 3), "DEP", "TOOL");

        assertThat(acessoVerificado[0]).isTrue();
        assertThat(mesesConsultados).containsExactly(1, 2, 3);
        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).extracting(TokensForaPoliticaController.MesTokens::tokensForaPolitica)
                .containsExactly(null, null, 80L);
        assertThat(resposta.getBody()).extracting(TokensForaPoliticaController.MesTokens::classificacaoCompleta)
                .containsExactly(false, false, true);
    }

    @Test
    void aceitaConsultaSemFiltrosOpcionais() {
        TokensForaPoliticaRepository repository = (empresaId, inicio, fim, departamentoId, ferramentaId) -> {
            assertThat(departamentoId).isNull();
            assertThat(ferramentaId).isNull();
            return new TokensForaPoliticaRepository.Resumo(1, 1, 0, 0, 0);
        };
        var controller = new TokensForaPoliticaController(repository, escopoPermitido());

        assertThat(controller.consultar("EMP", YearMonth.of(2026, 1), YearMonth.of(2026, 1), null, null)
                .getBody()).hasSize(1);
    }

    @Test
    void rejeitaEmpresaPeriodoOuFiltrosInvalidos() {
        TokensForaPoliticaRepository repository = (empresaId, inicio, fim, departamentoId, ferramentaId) -> {
            throw new AssertionError("O repositório não deve ser consultado com parâmetros inválidos.");
        };
        var controller = new TokensForaPoliticaController(repository, escopoPermitido());
        var janeiro = YearMonth.of(2026, 1);

        assertThatThrownBy(() -> controller.consultar(" ", janeiro, janeiro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro.plusMonths(1), janeiro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro.plusMonths(12), null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro, " ", null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro, "DEP", " "))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    private static EscopoEmpresaUseCase escopoPermitido() {
        return new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoId) {
                return new ContextoMetricas(null, departamentoId);
            }
        };
    }
}
