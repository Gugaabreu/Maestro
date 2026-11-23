package espm.qsoftaigovernance.dashboards.interfaces;

import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase.Base;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase.Guia;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase.Origem;
import espm.qsoftaigovernance.dashboards.application.PerfilUsoGuiaUseCase.Sugestao;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.util.LinkedMultiValueMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PerfilUsoGuiaControllerTests {
    @Test
    void usaOMesCompletoAnteriorQuandoPeriodoNaoFoiInformado() {
        var periodos = new java.util.ArrayList<LocalDate>();
        var controller = controller((empresa, periodo) -> {
            periodos.add(periodo);
            return guia(periodo);
        });

        var resposta = controller.consultarGuia("C01", new LinkedMultiValueMap<>());

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(periodos).containsExactly(LocalDate.of(2026, 10, 1));
    }

    @Test
    void aceitaPeriodoValidoEMapeiaAsSugestoes() {
        var parametros = periodo("2026-07-01");
        var controller = controller((empresa, periodo) -> guia(periodo));

        var resposta = controller.consultarGuia("C01", parametros);

        assertThat(resposta.getBody()).satisfies(body -> {
            assertThat(body.period()).isEqualTo(LocalDate.of(2026, 7, 1));
            assertThat(body.suggestions()).singleElement().satisfies(sugestao -> {
                assertThat(sugestao.lessonCode()).isEqualTo("ML-P04");
                assertThat(sugestao.source()).isEqualTo("REGRA_CATALOGO");
                assertThat(sugestao.base()).isEqualTo("MODELO_ML");
                assertThat(sugestao.evidence()).isEqualTo("profile_id");
            });
        });
    }

    @Test
    void rejeitaEmpresaInvalida() {
        var controller = controller((empresa, periodo) -> guia(periodo));

        assertThatThrownBy(() -> controller.consultarGuia(" ", periodo("2026-07-01")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Empresa inválida.");
    }

    @Test
    void rejeitaParametrosExtrasOuSemPeriodo() {
        var controller = controller((empresa, periodo) -> guia(periodo));
        var extras = periodo("2026-07-01");
        extras.add("other", "value");
        var semPeriodo = new LinkedMultiValueMap<String, String>();
        semPeriodo.add("other", "value");

        assertThatThrownBy(() -> controller.consultarGuia("C01", extras))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.consultarGuia("C01", semPeriodo))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaPeriodoDuplicadoOuForaDoFormato() {
        var controller = controller((empresa, periodo) -> guia(periodo));
        var duplicado = new LinkedMultiValueMap<String, String>();
        duplicado.add("period", "2026-07-01");
        duplicado.add("period", "2026-08-01");

        assertThatThrownBy(() -> controller.consultarGuia("C01", duplicado))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.consultarGuia("C01", periodo("2026-07-15")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaAnoZeroEMesAtualOuFuturo() {
        var controller = controller((empresa, periodo) -> guia(periodo));

        assertThatThrownBy(() -> controller.consultarGuia("C01", periodo("0000-01-01")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.consultarGuia("C01", periodo("2026-11-01")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.consultarGuia("C01", periodo("2026-12-01")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void converteExcecoesEmProblemDetail() {
        var controller = controller((empresa, periodo) -> guia(periodo));

        var negado = controller.acessoNegado();
        var invalido = controller.entradaInvalida(new IllegalArgumentException("Período inválido."));

        assertThat(negado.getStatus()).isEqualTo(HttpStatus.FORBIDDEN.value());
        assertThat(negado.getProperties()).containsEntry("codigo", "ACESSO_NEGADO");
        assertThat(invalido.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(invalido.getDetail()).isEqualTo("Período inválido.");
    }

    private static LinkedMultiValueMap<String, String> periodo(String valor) {
        var parametros = new LinkedMultiValueMap<String, String>();
        parametros.add("period", valor);
        return parametros;
    }

    private static Guia guia(LocalDate periodo) {
        return new Guia(periodo, "PUBLICADO", "BL", "Flauta", "model-1", null, "SEM_COMPARACAO",
                List.of(new Sugestao("ML-P04", "Contexto", "Orientação", Origem.REGRA_CATALOGO,
                        Base.MODELO_ML, "SUI-402-PERFIL-1.0", "profile_id")));
    }

    private static PerfilUsoGuiaController controller(PerfilUsoGuiaUseCase caso) {
        return new PerfilUsoGuiaController(caso, Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC));
    }
}
