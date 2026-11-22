package espm.qsoftaigovernance.dashboards.application.internal;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Grupo;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Evidencia;
import espm.qsoftaigovernance.dashboards.application.spi.PerfisIaRepository.Contagem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.stream.Stream;

import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.AXES_MODEL_VERSION;
import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.KMEANS_MODEL_VERSION;
import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.MODEL_VERSION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Geração por eixos (4 perfis), a versão servida por MODEL_VERSION. */
class PerfisPorEixosTests {
    private static final List<String> EIXOS = List.of("BL", "BR", "EL", "ER");

    @Test
    void catalogoDaVersaoPorEixosTemQuatroSiglasNomesEInstrumentosDistintos() {
        assertThat(ConsultarPerfisIaUseCase.perfisPublicados(AXES_MODEL_VERSION)).containsExactlyElementsOf(EIXOS);
        assertThat(ConsultarPerfisIaUseCase.perfisPublicados(KMEANS_MODEL_VERSION)).containsExactly("P01", "P02");
        assertThat(MODEL_VERSION).isEqualTo(AXES_MODEL_VERSION);

        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil("ER")).isEqualTo("Violoncelo");
        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil("EL")).isEqualTo("Harpa");
        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil("BR")).isEqualTo("Violino");
        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil("BL")).isEqualTo("Flauta");
        assertThat(EIXOS.stream().map(ConsultarPerfisIaUseCase::nomeDoPerfil).distinct()).hasSize(4);

        assertThat(ConsultarPerfisIaUseCase.nomeDoPerfil("ER")).isEqualTo("pedidos mais longos; uso distribuído em mais dias");
        assertThat(ConsultarPerfisIaUseCase.nomeDoPerfil("BL")).isEqualTo("pedidos mais curtos; uso concentrado em menos dias");
        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil("P01")).isNull();
        assertThat(ConsultarPerfisIaUseCase.instrumentoDoPerfil(null)).isNull();
        assertThat(ConsultarPerfisIaUseCase.nomeDoPerfil(null)).isNull();
        assertThatThrownBy(() -> ConsultarPerfisIaUseCase.nomeDoPerfil("XX")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void distribuiQuatroGruposEmOrdemEstavelIgnorandoPerfisDeOutraGeracao() {
        var grupos = ConsultarPerfisIaService.distribuir(List.of(
                new Contagem("ER", 7), new Contagem("BR", 5), new Contagem("P01", 50),
                new Contagem(null, 3), new Contagem("EL", 8), new Contagem("BL", 10)), AXES_MODEL_VERSION);

        assertThat(grupos).extracting(Grupo::profileId).containsExactlyElementsOf(EIXOS);
        assertThat(grupos).extracting(Grupo::profileCount).containsExactly(10L, 5L, 8L, 7L);
        assertThat(grupos).extracting(Grupo::eligibleCount).containsOnly(30L);
        assertThat(grupos.stream().map(Grupo::profileShare).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isCloseTo(BigDecimal.ONE, org.assertj.core.data.Offset.offset(new BigDecimal("1e-12")));
    }

    @Test
    void suprimeDistribuicaoPorEixosAbaixoDaAmostraMinima() {
        var grupos = ConsultarPerfisIaService.distribuir(List.of(
                new Contagem("ER", 10), new Contagem("EL", 9), new Contagem("BR", 5), new Contagem("BL", 5)),
                AXES_MODEL_VERSION);

        assertThat(grupos).singleElement().satisfies(grupo -> {
            assertThat(grupo.sampleDecision()).isEqualTo("INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION");
            assertThat(grupo.profileId()).isNull();
            assertThat(grupo.eligibleCount()).isNull();
        });
    }

    @Test
    void predominanciaComQuatroPerfisEhPluralidadeMesmoAbaixoDeMetade() {
        var maioria = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("BL", 10), new Contagem("BR", 5), new Contagem("EL", 8), new Contagem("ER", 7)),
                AXES_MODEL_VERSION);

        assertThat(maioria.estado()).isEqualTo("DISPONIVEL");
        assertThat(maioria.profileId()).isEqualTo("BL");
        assertThat(maioria.profileCount()).isEqualTo(10L);
        assertThat(maioria.eligibleCount()).isEqualTo(30L);
        assertThat(maioria.profileShare())
                .isEqualByComparingTo(BigDecimal.TEN.divide(BigDecimal.valueOf(30), MathContext.DECIMAL64));
        assertThat(maioria.regraId()).isEqualTo("REVISAR_USO_EQUIPE");
        assertThat(maioria.justificativa()).contains("pedidos mais curtos", "menos dias");
    }

    @Test
    void empateEntreOsDoisMaioresDeQuatroNaoInventaPredominancia() {
        var empate = ConsultarPerfisIaService.perfilPredominante(List.of(
                new Contagem("ER", 9), new Contagem("EL", 9), new Contagem("BR", 2), new Contagem("BL", 1)),
                AXES_MODEL_VERSION);

        assertThat(empate.estado()).isEqualTo("EMPATE");
        assertThat(empate.profileId()).isNull();
        assertThat(empate.acao()).isNull();
    }

    @Test
    void cadaPerfilPorEixosTemOrientacaoPropriaParaAEquipe() {
        var justificativas = Stream.of("ER", "EL", "BR", "BL")
                .map(perfil -> CatalogoRecomendacoesPiloto.orientacaoMaioria(perfil, BigDecimal.ONE, 1, 1).justificativa())
                .toList();

        assertThat(justificativas).doesNotHaveDuplicates();
        assertThat(justificativas.get(0)).contains("pedidos mais longos", "mais dias");
        assertThat(justificativas.get(1)).contains("pedidos mais longos", "menos dias");
        assertThat(justificativas.get(2)).contains("pedidos mais curtos", "mais dias");
        assertThat(justificativas.get(3)).contains("pedidos mais curtos", "menos dias");
        assertThat(justificativas).noneMatch(texto -> texto.contains("ferramentas"));
    }

    @Test
    void recomendacaoPessoalPorEixosUsaSomenteAsFeaturesDaGeracao() {
        var perfil = new Inferencia("ELIGIBLE", "FIVE_OR_MORE_REQUESTS", "EL",
                new BigDecimal("850"), null, null, new BigDecimal("14"), null);

        var snapshot = CatalogoRecomendacoesPiloto.pessoal("C01-DEP", perfil, true);

        assertThat(snapshot.acoes()).extracting(acao -> acao.regraId())
                .containsExactly(CatalogoRecomendacoesPiloto.REVISAR_USO, CatalogoRecomendacoesPiloto.EXPLORAR);
        assertThat(snapshot.acoes()).allSatisfy(acao -> assertThat(acao.profileId()).isEqualTo("EL"));
        var evidencias = snapshot.acoes().getFirst().evidencias();
        assertThat(evidencias).extracting(Evidencia::chave)
                .containsExactly("usage_evidence_band", "tokens_per_request_3m", "active_days_3m");
        assertThat(evidencias.getLast().valor()).isEqualTo(new BigDecimal("14"));
        assertThat(evidencias.getLast().unidade()).isEqualTo("DIAS");
    }

    @Test
    void recomendacaoPessoalDoKmeansNaoGanhaEvidenciaDeDiasAtivos() {
        var perfil = new Inferencia("ELIGIBLE", "FIVE_OR_MORE_REQUESTS", "P02",
                new BigDecimal("100"), 3, new BigDecimal("0.9"), null, null);

        var evidencias = CatalogoRecomendacoesPiloto.pessoal("C01-DEP", perfil, false).acoes().getFirst().evidencias();

        assertThat(evidencias).extracting(Evidencia::chave).containsExactly(
                "usage_evidence_band", "tokens_per_request_3m", "distinct_tools_3m", "success_rate_3m");
    }

    @Test
    void comAChaveNosEixosOsPerfisKmeansNaoEntramMaisNaContagem() {
        var contagens = List.of(new Contagem("P01", 40), new Contagem("P02", 20));

        assertThat(ConsultarPerfisIaService.perfilPredominante(contagens).estado()).isEqualTo("SEM_PERFIS_ELEGIVEIS");
        assertThat(ConsultarPerfisIaService.distribuir(contagens)).singleElement()
                .extracting(Grupo::sampleDecision).isEqualTo("INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION");
        assertThat(ConsultarPerfisIaService.distribuir(List.of(new Contagem("ER", 20), new Contagem("BL", 10))))
                .extracting(Grupo::profileId).containsExactly("BL", "BR", "EL", "ER");
    }
}
