package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.ContextoOferta;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase.Tela;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Condicao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Licao;
import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository.Regra;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps.ORCAMENTO;
import static espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps.AVISO;
import static espm.qsoftaigovernance.governanca.application.StatusAlertaFinOps.ATIVO;
import static espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.CONCLUSIVO;
import static espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado.INCONCLUSIVO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class SinaisAprendizadoTests {
    private static final Instant INICIO = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant AGORA = Instant.parse("2026-11-19T12:00:00Z");
    private static final ContextoOferta COLABORADOR = new ContextoOferta(Tela.PAINEL_COLABORADOR, null, null);
    private static final ContextoOferta ADMIN = new ContextoOferta(Tela.PAINEL_ADMIN, null, null);
    private static final ContextoOferta GESTOR = new ContextoOferta(
            Tela.PAINEL_GESTOR, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 1));
    private static final UUID TECNICA = UUID.fromString("a2f15f07-a49c-42f5-865f-5ea08156c361");
    private static final List<Condicao> CONDICOES = List.of(
            new Condicao("MET-03", "ACIMA", new BigDecimal("1200")),
            new Condicao("MET-04", "ABAIXO", new BigDecimal("85")));

    private final AlertasFinOpsUseCase alertas = mock(AlertasFinOpsUseCase.class);
    private final ConsultarMetricasMvpUseCase metricas = mock(ConsultarMetricasMvpUseCase.class);
    private final ConsultarAlertasFinOpsUseCase alertasOrcamento = mock(ConsultarAlertasFinOpsUseCase.class);
    private final RankingMetricasUseCase ranking = mock(RankingMetricasUseCase.class);
    private final SinaisAprendizado sinais = new SinaisAprendizado(alertas, metricas, alertasOrcamento, ranking);

    @Test
    void ocorrenciaConsideraSomenteOUsuarioEJanelaDefinidos() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "OCORRENCIA", true, 5, 2, List.of());
        when(alertas.existeBloqueioDeRiscoProprio("C01", "pessoa-a",
                Instant.parse("2026-11-17T12:00:00Z"), AGORA)).thenReturn(true);

        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isTrue();
        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-b", INICIO, AGORA, COLABORADOR)).isFalse();
        assertThat(sinais.dispara(regra, licao("ML-P02"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
        verifyNoInteractions(metricas);
    }

    @Test
    void regraDesativadaNaoConsultaIndicadores() {
        var inativa = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", false, 0, null, CONDICOES);
        assertThat(sinais.dispara(inativa, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
        verifyNoInteractions(metricas, alertas);
    }

    @Test
    void indicadorCombinadoRequerAsDuasCondicoesEZerosConclusivosSaoValidos() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(
                metrica("MET-03", "1201", CONCLUSIVO), metrica("MET-04", "0", CONCLUSIVO));
        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isTrue();

        quandoLe(
                metrica("MET-03", "1200", CONCLUSIVO), metrica("MET-04", "0", CONCLUSIVO));
        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
    }

    @Test
    void indicadorInconclusivoNaoDisparaMesmoComValorNaFonte() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(metrica("MET-03", "1250", CONCLUSIVO), metrica("MET-04", "0", INCONCLUSIVO));

        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
        assertThat(sinais.ler("C01", INICIO, AGORA)).containsOnlyKeys("MET-03");
    }

    @Test
    void regraSemCondicoesOuJanelaVaziaNaoConsultaConsumo() {
        var semCondicoes = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, List.of());
        var comCondicoes = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);

        assertThat(sinais.dispara(semCondicoes, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
        assertThat(sinais.dispara(comCondicoes, licao("ML-P03"), "C01", "pessoa-a", INICIO, INICIO, COLABORADOR)).isFalse();
        verifyNoInteractions(metricas);
    }

    @Test
    void tokensAltosSemTaxaBaixaNaoOfertamARegraCombinada() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, CONDICOES);
        quandoLe(metrica("MET-03", "1300", CONCLUSIVO), metrica("MET-04", "85", CONCLUSIVO));

        assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
    }

    @Test
    void regraComConfiguracaoIncompletaNaoOfereceLicao() {
        quandoLe(metrica("MET-03", "1300", CONCLUSIVO));
        for (var condicao : List.of(
                new Condicao("MET-03", null, new BigDecimal("1200")),
                new Condicao("MET-03", "ACIMA", null),
                new Condicao("MET-03", "DESCONHECIDO", new BigDecimal("1200")))) {
            var regra = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 0, null, List.of(condicao));
            assertThat(sinais.dispara(regra, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isFalse();
        }
    }

    @Test
    void telaDoGestorUsaSomenteIndicadoresExibidosNoPeriodoDoPainel() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "TELA", true, 1, null, List.of());
        var consulta = new ConsultaMetricasSeguranca(
                GESTOR.from().atStartOfDay(), GESTOR.to().atStartOfDay(), null, null);
        when(metricas.consultar("C01", consulta)).thenReturn(
                new ResultadoMetricasMvp("mvp", consulta.inicioInclusivo(), consulta.fimExclusivo(),
                        List.of(metrica("MET-11", null, INCONCLUSIVO))),
                new ResultadoMetricasMvp("mvp", consulta.inicioInclusivo(), consulta.fimExclusivo(),
                        List.of(metrica("MET-04", null, INCONCLUSIVO), metrica("MET-09", "0", CONCLUSIVO))));

        assertThat(sinais.dispara(regra, licao("ML-G01"), "C01", "pessoa-a", INICIO, AGORA, GESTOR)).isTrue();
        assertThat(sinais.dispara(regra, licao("ML-G01"), "C01", "pessoa-a", INICIO, AGORA, GESTOR)).isFalse();
        verify(metricas, times(2)).consultar("C01", consulta);
        verifyNoInteractions(alertas, alertasOrcamento);
    }

    @Test
    void telaDeGestorConsultaSomenteARegraDeGraficosConfigurada() {
        var regraTela = new Regra(UUID.randomUUID(), TECNICA, "TELA", true, 1, null, List.of());
        var regraOcorrencia = new Regra(UUID.randomUUID(), TECNICA, "OCORRENCIA", true, 1, null, List.of());
        var regraIndicador = new Regra(UUID.randomUUID(), TECNICA, "INDICADOR", true, 1, null, CONDICOES);

        assertThat(sinais.dispara(regraTela, licao("ML-G01"), "C01", "pessoa-a", INICIO, AGORA, ADMIN)).isFalse();
        assertThat(sinais.dispara(regraTela, licao("ML-G02"), "C01", "pessoa-a", INICIO, AGORA, GESTOR)).isFalse();
        assertThat(sinais.dispara(regraOcorrencia, licao("ML-I02"), "C01", "pessoa-a", INICIO, AGORA, GESTOR)).isFalse();
        assertThat(sinais.dispara(regraIndicador, licao("ML-P03"), "C01", "pessoa-a", INICIO, AGORA, GESTOR)).isFalse();
        verifyNoInteractions(metricas, alertas, alertasOrcamento, ranking);
    }

    @Test
    void insightDeRankingExigeAoMenosUmColaboradorElegivelNoDepartamentoDoGestor() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "TELA", true, 1, null, List.of());
        var consulta = new ConsultaRanking(GESTOR.from().atStartOfDay(), GESTOR.to().atStartOfDay(), null);
        when(ranking.consultarRanking("C01", consulta)).thenReturn(rankingCom(ResultadoRanking.EstadoDados.ELEGIVEL));

        assertThat(sinais.dispara(regra, licao("ML-I01"), "C01", "gestor", INICIO, AGORA, GESTOR)).isTrue();
        verify(ranking).consultarRanking("C01", consulta);
        verifyNoInteractions(metricas, alertas, alertasOrcamento);
    }

    @Test
    void insightDeRankingNaoDisparaSemDadosElegiveisOuForaDoPainelDoGestor() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "TELA", true, 1, null, List.of());
        var consulta = new ConsultaRanking(GESTOR.from().atStartOfDay(), GESTOR.to().atStartOfDay(), null);
        when(ranking.consultarRanking("C01", consulta)).thenReturn(
                rankingCom(ResultadoRanking.EstadoDados.INELEGIVEL_DADOS_INSUFICIENTES));

        assertThat(sinais.dispara(regra, licao("ML-I01"), "C01", "gestor", INICIO, AGORA, GESTOR)).isFalse();
        assertThat(sinais.dispara(regra, licao("ML-I01"), "C01", "admin", INICIO, AGORA, ADMIN)).isFalse();
        verify(ranking).consultarRanking("C01", consulta);
        verifyNoInteractions(metricas, alertas, alertasOrcamento);
    }

    @Test
    void ofertaDeOrcamentoExigeAlertaAtivoDaEmpresaNaCompetenciaDaOferta() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "OCORRENCIA", true, 1, null, List.of());
        var competencia = YearMonth.of(2026, 11);
        var consulta = new ConsultaAlertasFinOps(ATIVO, Set.of(ORCAMENTO), Set.of(), competencia, competencia, 0, 1);
        var alerta = new AlertaFinOps(UUID.randomUUID().toString(), competencia.toString(), ORCAMENTO, AVISO, ATIVO,
                "Orçamento requer atenção", "Orçamento de teste", List.of(), "Revisar orçamento",
                "budget:teste:2026-11", AGORA, AGORA, null);
        when(alertasOrcamento.listar("C01", consulta)).thenReturn(new PaginaAlertasFinOps(
                List.of(alerta), 0, 1, 1, 1, new PaginaAlertasFinOps.TotaisPorStatus(1, 0)));
        when(alertasOrcamento.listar("C02", consulta)).thenReturn(new PaginaAlertasFinOps(
                List.of(), 0, 1, 0, 0, new PaginaAlertasFinOps.TotaisPorStatus(0, 0)));

        assertThat(sinais.dispara(regra, licao("ML-I02"), "C01", "pessoa-a", INICIO, AGORA, ADMIN)).isTrue();
        assertThat(sinais.dispara(regra, licao("ML-I02"), "C02", "pessoa-b", INICIO, AGORA, ADMIN)).isFalse();
        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-a", INICIO, AGORA, ADMIN)).isFalse();

        verify(alertasOrcamento).listar("C01", consulta);
        verify(alertasOrcamento).listar("C02", consulta);
        verifyNoMoreInteractions(alertasOrcamento);
        verifyNoInteractions(metricas, alertas);
    }

    @Test
    void ocorrenciaComJanelaLongaMantemInicioDaCompetencia() {
        var regra = new Regra(UUID.randomUUID(), TECNICA, "OCORRENCIA", true, 1, 30, List.of());
        when(alertas.existeBloqueioDeRiscoProprio("C01", "pessoa-a", INICIO, AGORA)).thenReturn(true);

        assertThat(sinais.dispara(regra, licao("ML-P01"), "C01", "pessoa-a", INICIO, AGORA, COLABORADOR)).isTrue();
        verify(alertas).existeBloqueioDeRiscoProprio("C01", "pessoa-a", INICIO, AGORA);
    }

    private void quandoLe(ResultadoMetricasMvp.Metrica... leituras) {
        when(metricas.consultarMeuUso(eq("C01"), any(ConsultaMetricasSeguranca.class)))
                .thenReturn(new ResultadoMetricasMvp("mvp", LocalDateTime.of(2026, 11, 1, 0, 0),
                        LocalDateTime.of(2026, 11, 19, 12, 0), List.of(leituras)));
    }

    private static ResultadoMetricasMvp.Metrica metrica(
            String id, String valor, ResultadoMetricasMvp.Estado estado
    ) {
        return new ResultadoMetricasMvp.Metrica(id, valor == null ? null : new BigDecimal(valor), "TESTE", estado, null);
    }

    private static Licao licao(String codigo) {
        return new Licao(UUID.randomUUID(), TECNICA, codigo, codigo, 210, "Teoria", "Conceito",
                "Prática", "Desafio", "CURADA", null);
    }

    private static ResultadoRanking rankingCom(ResultadoRanking.EstadoDados estado) {
        return new ResultadoRanking("ranking-v2-zscore-1", GESTOR.from().atStartOfDay(),
                GESTOR.to().atStartOfDay(), PesosRanking.PADRAO, estado == ResultadoRanking.EstadoDados.ELEGIVEL ? 1 : 0,
                List.of(new ResultadoRanking.Colaborador("E01", "Pessoa sintética", estado == ResultadoRanking.EstadoDados.ELEGIVEL ? 1 : null,
                        estado == ResultadoRanking.EstadoDados.ELEGIVEL, null, estado, List.of())));
    }
}
