package espm.qsoftaigovernance.aprendizado.application.internal;

import espm.qsoftaigovernance.aprendizado.application.ConsultarCatalogoEficaciaUseCase;
import espm.qsoftaigovernance.aprendizado.application.spi.CatalogoEficaciaRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConsultarCatalogoEficaciaServiceTests {
    private final CatalogoEficaciaRepository repositorio = mock(CatalogoEficaciaRepository.class);
    private final EscopoEmpresaUseCase escopo = mock(EscopoEmpresaUseCase.class);
    private final ConsultarCatalogoEficaciaService servico = new ConsultarCatalogoEficaciaService(repositorio, escopo);
    private final LocalDate inicio = LocalDate.of(2026, 8, 1);
    private final LocalDate fim = LocalDate.of(2026, 11, 1);

    @Test
    void gestorVeSomenteDepartamentoAutorizadoESuprimeGrupoPequeno() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, "D01", "D01", null));
        when(repositorio.consultar("C01", "D01", inicio, fim)).thenReturn(List.of(
                observacao("1", 5, 1, 1), observacao("1", 4, 1, 1), observacao("1", 5, 1, 1), observacao("1", 5, 1, 1)));

        var resultado = servico.consultar("C01", inicio, fim);

        assertThat(resultado.escopo()).isEqualTo("DEPARTAMENTO");
        assertThat(resultado.licoes().getFirst().classificacao()).isEqualTo("SEM_EVIDENCIA");
        assertThat(resultado.licoes().getFirst().alcance().suprimida()).isTrue();
        assertThat(resultado.licoes().getFirst().alcance().oferecidas()).isNull();
        assertThat(resultado.licoes().getFirst().utilidade().suprimida()).isTrue();
        assertThat(resultado.licoes().getFirst().utilidade().denominador()).isNull();
        assertThat(resultado.licoes().getFirst().taxaSucesso().denominador()).isNull();
        assertThat(resultado.licoes().getFirst().evidencia()).doesNotContain("4");
        verify(repositorio).consultar("C01", "D01", inicio, fim);
    }

    @Test
    void adminVeEmpresaESeparaVersoesDaLicao() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(List.of(
                observacao("1", 5, 1, 1), observacao("2", 5, 1, 1)));

        var resultado = servico.consultar("C01", inicio, fim);

        assertThat(resultado.escopo()).isEqualTo("EMPRESA");
        assertThat(resultado.licoes()).extracting(item -> item.versao()).containsExactly("1", "2");
    }

    @Test
    void cincoConclusoesClassificamAjudouSemAfirmarCausalidade() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(java.util.stream.IntStream.range(0, 5)
                .mapToObj(i -> observacao("1", 5, 1, 1)).toList());

        var resultado = servico.consultar("C01", inicio, fim);

        var item = resultado.licoes().getFirst();
        assertThat(item.classificacao()).isEqualTo("AJUDOU");
        assertThat(item.utilidade().denominador()).isEqualTo(5);
        assertThat(item.desafio().denominador()).isEqualTo(5);
        assertThat(resultado.ressalvaCausalidade()).contains("não prova");
    }

    @Test
    void cincoOfertasComUmaConclusaoSuprimemTodasAsContagensDeAlcance() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var licaoId = java.util.UUID.randomUUID();
        var observacoes = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, i == 0, i == 0, i == 0 ? 5 : null,
                        i == 0 ? 1 : 0, i == 0 ? 1 : 0, null, null, null, null)).toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(observacoes);

        var alcance = servico.consultar("C01", inicio, fim).licoes().getFirst().alcance();

        assertThat(alcance.suprimida()).isTrue();
        assertThat(alcance.oferecidas()).isNull();
        assertThat(alcance.iniciadas()).isNull();
        assertThat(alcance.concluidas()).isNull();
        assertThat(alcance.denominador()).isNull();
    }

    @Test
    void periodoSemDadosRetornaCatalogoVazio() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(List.of());
        assertThat(servico.consultar("C01", inicio, fim).licoes()).isEmpty();
    }

    @Test
    void identificaDemonstracaoESegregaDadosSinteticosDosReais() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var real = observacao("1", 5, 1, 1);
        var demo = new CatalogoEficaciaRepository.Observacao(real.licaoId(), real.codigo(), real.titulo(),
                real.versao(), real.papel(), real.origem(), true, real.oferecida(), real.iniciada(),
                real.concluida(), real.utilidade(), real.tentativas(), real.aprovadas(),
                real.sucessoAntes(), real.sucessoDepois(), real.tokensAntes(), real.tokensDepois());
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(List.of(real, demo));

        var itens = servico.consultar("C01", inicio, fim).licoes();

        assertThat(itens).hasSize(2);
        assertThat(itens).extracting(item -> item.demonstracao()).containsExactlyInAnyOrder(false, true);
    }

    @Test
    void colaboradorNaoPodeConsultarAgregado() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas("E01", null, "D01", null));
        assertThatThrownBy(() -> servico.consultar("C01", inicio, fim))
                .isInstanceOf(espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException.class);
        verifyNoInteractions(repositorio);
    }

    @Test
    void plataformaNaoPodeConsultarCatalogoDeTenant() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, "PLATFORM-ADMIN"));

        assertThatThrownBy(() -> servico.consultar("C01", inicio, fim))
                .isInstanceOf(espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException.class);
        verifyNoInteractions(repositorio);
    }

    @Test
    void rejeitaPeriodosAusentesInvertidosOuMaioresQueUmAno() {
        assertThatThrownBy(() -> servico.consultar("C01", null, fim))
                .isInstanceOf(espm.qsoftaigovernance.aprendizado.application.AprendizadoException.class);
        assertThatThrownBy(() -> servico.consultar("C01", inicio, null))
                .isInstanceOf(espm.qsoftaigovernance.aprendizado.application.AprendizadoException.class);
        assertThatThrownBy(() -> servico.consultar("C01", inicio, inicio))
                .isInstanceOf(espm.qsoftaigovernance.aprendizado.application.AprendizadoException.class);
        assertThatThrownBy(() -> servico.consultar("C01", fim, inicio))
                .isInstanceOf(espm.qsoftaigovernance.aprendizado.application.AprendizadoException.class);
        assertThatThrownBy(() -> servico.consultar("C01", LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 3)))
                .isInstanceOf(espm.qsoftaigovernance.aprendizado.application.AprendizadoException.class);
        verifyNoInteractions(escopo, repositorio);
    }

    @Test
    void evidenciaNegativaClassificaNaoAjudou() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var licaoId = java.util.UUID.randomUUID();
        var negativas = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, true, true, 2, 1, 0, BigDecimal.valueOf(80), BigDecimal.valueOf(70),
                        BigDecimal.valueOf(90), BigDecimal.valueOf(105))).toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(negativas);
        assertThat(servico.consultar("C01", inicio, fim).licoes().getFirst().classificacao())
                .isEqualTo("NAO_AJUDOU");
    }

    @Test
    void evidenciaNegativaSemJanelasComparaveisPermaneceSemEvidencia() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var licaoId = java.util.UUID.randomUUID();
        var negativas = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, true, true, 2, 1, 0,
                        null, null, null, null)).toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(negativas);
        assertThat(servico.consultar("C01", inicio, fim).licoes().getFirst().classificacao())
                .isEqualTo("SEM_EVIDENCIA");
    }

    @Test
    void cincoConclusoesSemAvaliacoesPermanecemSemEvidencia() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var licaoId = java.util.UUID.randomUUID();
        var semAvaliacoes = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, true, true, null, 1, 1,
                        BigDecimal.valueOf(70), BigDecimal.valueOf(80),
                        BigDecimal.valueOf(100), BigDecimal.valueOf(90))).toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(semAvaliacoes);

        var item = servico.consultar("C01", inicio, fim).licoes().getFirst();

        assertThat(item.classificacao()).isEqualTo("SEM_EVIDENCIA");
        assertThat(item.utilidade().suprimida()).isTrue();
    }

    @Test
    void cincoConclusoesSemTentativasPermanecemSemEvidencia() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var resultado = catalogoComCincoObservacoes(4, 0, 0,
                BigDecimal.valueOf(70), BigDecimal.valueOf(80),
                BigDecimal.valueOf(100), BigDecimal.valueOf(90));

        assertThat(resultado.classificacao()).isEqualTo("SEM_EVIDENCIA");
        assertThat(resultado.desafio().suprimida()).isTrue();
    }

    @Test
    void ausenciaDeUmaDasComparacoesMantemClassificacaoSemEvidencia() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));

        var semSucesso = catalogoComCincoObservacoes(4, 1, 1,
                null, null, BigDecimal.valueOf(100), BigDecimal.valueOf(90));
        var semTokens = catalogoComCincoObservacoes(4, 1, 1,
                BigDecimal.valueOf(70), BigDecimal.valueOf(80), null, null);

        assertThat(semSucesso.classificacao()).isEqualTo("SEM_EVIDENCIA");
        assertThat(semSucesso.taxaSucesso().suprimida()).isTrue();
        assertThat(semTokens.classificacao()).isEqualTo("SEM_EVIDENCIA");
        assertThat(semTokens.tokensPorChamada().suprimida()).isTrue();
    }

    @Test
    void reducaoDeTokensPodeClassificarAjudouMesmoSemAltaRelevanteDeSucesso() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));

        var item = catalogoComCincoObservacoes(4, 1, 1,
                BigDecimal.valueOf(80), BigDecimal.valueOf(80),
                BigDecimal.valueOf(100), BigDecimal.valueOf(90));

        assertThat(item.classificacao()).isEqualTo("AJUDOU");
    }

    @Test
    void sinaisNaFaixaIntermediariaPermanecemSemEvidencia() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));

        var item = catalogoComCincoObservacoes(3, 5, 3,
                BigDecimal.valueOf(80), BigDecimal.valueOf(80),
                BigDecimal.valueOf(100), BigDecimal.valueOf(100));

        assertThat(item.classificacao()).isEqualTo("SEM_EVIDENCIA");
    }

    @Test
    void baseZeroMantemVariacaoPublicavelSemInventarPercentual() {
        when(escopo.exigirConsultaMetricas("C01"))
                .thenReturn(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
        var licaoId = java.util.UUID.randomUUID();
        var observacoes = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, true, true, 4, 1, 1,
                        BigDecimal.ZERO, BigDecimal.valueOf(80), BigDecimal.valueOf(100), BigDecimal.valueOf(100)))
                .toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(observacoes);

        var variacao = servico.consultar("C01", inicio, fim).licoes().getFirst().taxaSucesso();

        assertThat(variacao.suprimida()).isFalse();
        assertThat(variacao.variacaoPercentual()).isNull();
    }

    private ConsultarCatalogoEficaciaUseCase.Item catalogoComCincoObservacoes(
            int nota, int tentativas, int aprovadas,
            BigDecimal sucessoAntes, BigDecimal sucessoDepois,
            BigDecimal tokensAntes, BigDecimal tokensDepois
    ) {
        var licaoId = java.util.UUID.randomUUID();
        var observacoes = java.util.stream.IntStream.range(0, 5).mapToObj(i ->
                new CatalogoEficaciaRepository.Observacao(licaoId, "ML-P01", "Dados fictícios", "1",
                        "MANAGER", "CURADA", false, true, true, true, nota, tentativas, aprovadas,
                        sucessoAntes, sucessoDepois, tokensAntes, tokensDepois)).toList();
        when(repositorio.consultar("C01", null, inicio, fim)).thenReturn(observacoes);
        return servico.consultar("C01", inicio, fim).licoes().getFirst();
    }

    private static CatalogoEficaciaRepository.Observacao observacao(String versao, int nota, int tentativas, int aprovadas) {
        return new CatalogoEficaciaRepository.Observacao(java.util.UUID.nameUUIDFromBytes(versao.getBytes()),
                "ML-P01", "Dados fictícios", versao, "MANAGER", "CURADA",
                false, true, true, true, nota, tentativas, aprovadas,
                BigDecimal.valueOf(70), BigDecimal.valueOf(80), BigDecimal.valueOf(100), BigDecimal.valueOf(90));
    }
}
