package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.CONCLUSIVO;
import static espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SinaisAprendizadoTests {
    private static final Instant INICIO = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-19T12:00:00Z");
    private static final UUID TECNICA = UUID.fromString("a2f15f07-a49c-42f5-865f-5ea08156c361");
    private static final List<Condicao> CONDICOES = List.of(
            new Condicao("MET-03", "ACIMA", new BigDecimal("1200")),
            new Condicao("MET-04", "ABAIXO", new BigDecimal("85")));

    private final AlertasFinOpsUseCase alertas = mock(AlertasFinOpsUseCase.class);
    private final ConsultarMetricasMvpUseCase metricas = mock(ConsultarMetricasMvpUseCase.class);
    private final SinaisAprendizado sinais = new SinaisAprendizado(alertas, metricas);

    @Test
    void ocorrenciaConsideraSomenteOUsuarioEJanelaDefinidos() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "OCORRENCIA", true, 5, 2, List.of());
        when(alertas.existeBloqueioDeRiscoProprio("C01", "pessoa-a",
                Instant.parse("2026-11-17T12:00:00Z"), AGORA)).thenReturn(true);

        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-a", INICIO, AGORA)).isTrue();
        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-b", INICIO, AGORA)).isFalse();
        assertThat(sinais.dispara(regra, licao("ML-P02"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
        verifyNoInteractions(metricas);
    }

    @Test
    void regraDesativadaNaoConsultaIndicadores() {
        var inativa = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", false, 0, null, CONDICOES);
        assertThat(sinais.dispara(inativa, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
        verifyNoInteractions(metricas, alertas);
    }

    @Test
    void indicadorCombinadoRequerAsDuasCondicoesEZerosConclusivosSaoValidos() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(
                metrica("MET-03", "1201", CONCLUSIVO), metrica("MET-04", "0", CONCLUSIVO));
        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isTrue();

        quandoLe(
                metrica("MET-03", "1200", CONCLUSIVO), metrica("MET-04", "0", CONCLUSIVO));
        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
    }

    @Test
    void indicadorInconclusivoNaoDisparaMesmoComValorNaFonte() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(metrica("MET-03", "1250", CONCLUSIVO), metrica("MET-04", "0", INCONCLUSIVO));

        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
        assertThat(sinais.ler("C01", INICIO, AGORA)).containsOnlyKeys("MET-03");
    }

    @Test
    void regraSemCondicoesOuJanelaVaziaNaoConsultaConsumo() {
        var semCondicoes = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, List.of());
        var comCondicoes = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);

        assertThat(sinais.dispara(semCondicoes, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
        assertThat(sinais.dispara(comCondicoes, licao("ML-P03"), "C01", "pessoa-a", INICIO, INICIO)).isFalse();
        verifyNoInteractions(metricas);
    }

    @Test
    void tokensAltosSemTaxaBaixaNaoOfertamARegraCombinada() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(metrica("MET-03", "1300", CONCLUSIVO), metrica("MET-04", "85", CONCLUSIVO));

        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
    }

    @Test
    void regraComConfiguracaoIncompletaNaoOfereceLicao() {
        quandoLe(metrica("MET-03", "1300", CONCLUSIVO));
        for (var condicao : List.of(
                new Condicao("MET-03", null, new BigDecimal("1200")),
                new Condicao("MET-03", "ACIMA", null),
                new Condicao("MET-03", "DESCONHECIDO", new BigDecimal("1200")))) {
            var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, List.of(condicao));
            assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA)).isFalse();
        }
    }

    private void quandoLe(ResultadoMetricasMvp.Metrica... leituras) {
        when(metricas.consultarMeuUso(eq("C01"), any(ConsultaMetricasSeguranca.class)))
                .thenReturn(new ResultadoMetricasMvp("mvp", LocalDateTime.of(2026, 11, 1, 0, 0),
                        LocalDateTime.of(2026, 11, 19, 12, 0), List.of(leituras)));
    }

    private static ResultadoMetricasMvp.Metrica metrica(
            String id, String valor, ResultadoMetricasMvp.Estado estado
    ) {
        return new ResultadoMetricasMvp.Metrica(id, new BigDecimal(valor), "TESTE", estado, null);
    }

    private static Licao licao(String codigo) {
        return new Licao(UUID.randomUUID(), TECNICA, codigo, codigo, 210, "Teoria", "Conceito",
                "Prática", "Desafio", "CURADA", null);
    }
}
