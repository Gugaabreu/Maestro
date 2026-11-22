package espm.qsoftaigovernance.aprendizado.infrastructure.geracao;

import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.Falha;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.LicaoMestra;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao.Motivo;
import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaVioladaException;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessResourceFailureException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeradorLicaoGatewayIaTests {

    private static final String MARCADOR_JSON = "Material curado (JSON):\n";
    private static final String JSON_VALIDO = """
            {"teoria":"Teoria curada","conceito":"Conceito curado",
             "pratica":"Prática adaptada","desafio":"Desafio adaptado [formato] tabela"}
            """;
    private static final LicaoMestra MESTRA = new LicaoMestra(
            "Teoria curada", "Conceito curado", "Prática curada", "Desafio curado [formato] tabela",
            List.of("[formato]"), List.of("tabela"));

    @Mock
    private BiFunction<ContextoUsoIa, SolicitacaoIa, RespostaIa> provedorDeTeste;

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void enviaSomenteContextoPedagogicoEAuditaNaPlataforma() {
        when(provedorDeTeste.apply(any(ContextoUsoIa.class), any(SolicitacaoIa.class)))
                .thenReturn(concluida(JSON_VALIDO));
        var gerador = novoGerador();

        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-plataforma")) {
            var resultado = gerador.gerar("ML-P01", "COLLABORATOR", MESTRA);
            assertThat(resultado.teoria()).isEqualTo("Teoria curada");
            assertThat(resultado.conceito()).isEqualTo("Conceito curado");
            assertThat(resultado.pratica()).isEqualTo("Prática adaptada");
            assertThat(resultado.desafio()).isEqualTo("Desafio adaptado [formato] tabela");
            assertThat(resultado.modelo()).isEqualTo("gpt-4o-mini-2024-07-18");
            assertThat(resultado.traceId()).isEqualTo("trace-plataforma");
        }

        var contexto = ArgumentCaptor.forClass(ContextoUsoIa.class);
        var solicitacao = ArgumentCaptor.forClass(SolicitacaoIa.class);
        verify(provedorDeTeste).apply(contexto.capture(), solicitacao.capture());

        assertThat(contexto.getValue()).isEqualTo(
                new ContextoUsoIa("MAESTRO", "MAESTRO-APRENDIZADO", CategoriaRisco.BAIXO));
        assertThat(solicitacao.getValue().ferramentaId()).isEqualTo("T13");
        assertThat(solicitacao.getValue().modeloId()).isEqualTo("M20");
        assertThat(solicitacao.getValue().modelo()).isEqualTo("gpt-4o-mini");
        assertThat(solicitacao.getValue().maximoTokensSaida()).isEqualTo(1024);
        assertThat(solicitacao.getValue().respostaComoObjetoJson()).isTrue();

        var entrada = solicitacao.getValue().entrada();
        assertThat(entrada).contains("Copie literalmente teoria e conceito", MARCADOR_JSON)
                .doesNotContain("MAESTRO-APRENDIZADO", "trace-plataforma");
        var materialEnviado = json.readTree(entrada.substring(entrada.indexOf(MARCADOR_JSON) + MARCADOR_JSON.length()));
        assertThat(materialEnviado).isEqualTo(json.readTree("""
                {"codigoTecnica":"ML-P01","perfil":"COLLABORATOR","conteudoCurado":{
                  "teoria":"Teoria curada","conceito":"Conceito curado",
                  "pratica":"Prática curada","desafio":"Desafio curado [formato] tabela",
                  "marcadoresObrigatorios":["[formato]"],"termosChave":["tabela"]}}
                """));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "texto livre",
            "[]",
            "{\"teoria\":\"a\"}",
            "{\"teoria\":\"a\",\"conceito\":1,\"pratica\":\"c\",\"desafio\":\"d\"}",
            "{\"teoria\":\"a\",\"conceito\":\"b\",\"pratica\":\"c\",\"desafio\":\"d\",\"outro\":\"e\"}",
            "{\"teoria\":\"a\",\"conceito\":\"b\",\"pratica\":\"c\",\"desafio\":\"d\",\"desafio\":\"e\"}",
            JSON_VALIDO + "{}"
    })
    void recusaSaidaForaDaEstrutura(String saida) {
        when(provedorDeTeste.apply(any(ContextoUsoIa.class), any(SolicitacaoIa.class)))
                .thenReturn(concluida(saida));

        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-invalida")) {
            assertThatThrownBy(() -> novoGerador().gerar("ML-P01", "COLLABORATOR", MESTRA))
                    .isInstanceOfSatisfying(Falha.class,
                            falha -> assertThat(falha.motivo()).isEqualTo(Motivo.RESPOSTA_INVALIDA));
        }
    }

    @Test
    void naoUsaTextoParcialQuandoGatewayAtingeLimite() {
        when(provedorDeTeste.apply(any(ContextoUsoIa.class), any(SolicitacaoIa.class)))
                .thenReturn(new RespostaIa("OpenAI", "req-externa", "gpt-4o-mini", Resultado.INCOMPLETA,
                        JSON_VALIDO, MotivoTermino.LIMITE_TOKENS_SAIDA, null, null, Duration.ZERO));

        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-limite")) {
            assertThatThrownBy(() -> novoGerador().gerar("ML-P01", "COLLABORATOR", MESTRA))
                    .isInstanceOfSatisfying(Falha.class,
                            falha -> assertThat(falha.motivo()).isEqualTo(Motivo.INDISPONIVEL));
        }
    }

    @ParameterizedTest
    @MethodSource("falhasDoGateway")
    void converteFalhasSemPropagarDetalhesExternos(RuntimeException erro) {
        when(provedorDeTeste.apply(any(ContextoUsoIa.class), any(SolicitacaoIa.class))).thenThrow(erro);

        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-falha")) {
            assertThatThrownBy(() -> novoGerador().gerar("ML-G01", "MANAGER", MESTRA))
                    .isInstanceOfSatisfying(Falha.class, falha -> {
                        assertThat(falha.motivo()).isEqualTo(Motivo.INDISPONIVEL);
                        assertThat(falha.getMessage()).isEqualTo("INDISPONIVEL");
                        assertThat(falha.getCause()).isNull();
                    });
        }
    }

    static Stream<RuntimeException> falhasDoGateway() {
        return Stream.of(
                new FalhaProvedorIaException(FalhaProvedorIaException.Tipo.CONFIGURACAO, false, null),
                new FalhaProvedorIaException(FalhaProvedorIaException.Tipo.TEMPO_ESGOTADO, true, null),
                new ModeloCatalogoNaoEncontradoException(),
                new ModeloNaoAutorizadoException(),
                new PoliticaVioladaException("p1", "categoria", "detalhe da política"),
                new DataAccessResourceFailureException("detalhe da infraestrutura"));
    }

    @Test
    void naoChamaGatewaySemRastreabilidade() {
        assertThatThrownBy(() -> novoGerador().gerar("ML-P01", "COLLABORATOR", MESTRA))
                .isInstanceOfSatisfying(Falha.class,
                        falha -> assertThat(falha.motivo()).isEqualTo(Motivo.INDISPONIVEL));
        verifyNoInteractions(provedorDeTeste);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 129})
    void naoChamaGatewayComTraceQueNaoPodeSerGravado(int tamanhoTrace) {
        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "x".repeat(tamanhoTrace))) {
            assertThatThrownBy(() -> novoGerador().gerar("ML-P01", "COLLABORATOR", MESTRA))
                    .isInstanceOfSatisfying(Falha.class,
                            falha -> assertThat(falha.motivo()).isEqualTo(Motivo.INDISPONIVEL));
        }
        verifyNoInteractions(provedorDeTeste);
    }

    @ParameterizedTest
    @MethodSource("contextosNaoPermitidos")
    void naoEnviaContextoAusenteOuForaDaListaPermitida(String codigoTecnica, String perfil) {
        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-contexto-invalido")) {
            assertThatThrownBy(() -> novoGerador().gerar(codigoTecnica, perfil, MESTRA))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(provedorDeTeste);
    }

    static Stream<Arguments> contextosNaoPermitidos() {
        return Stream.of(
                Arguments.of(null, "COLLABORATOR"),
                Arguments.of("C01/ML-P01", "COLLABORATOR"),
                Arguments.of("ML-P01", null),
                Arguments.of("ML-P01", "Departamento da empresa"));
    }

    @Test
    void naoPermiteConfigurarIdentidadeDeEmpresaParaGeracao() {
        assertThatThrownBy(() -> new GeradorLicaoGatewayIa(gateway(), json, "C01", "EMP-01", 1024))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(provedorDeTeste);
    }

    @Test
    void descartaVarianteComIdentificadorDeModeloQueNaoCabeNaProcedencia() {
        var modeloInvalido = "m".repeat(201);
        when(provedorDeTeste.apply(any(ContextoUsoIa.class), any(SolicitacaoIa.class)))
                .thenReturn(new RespostaIa("OpenAI", "req-externa", modeloInvalido, Resultado.CONCLUIDA,
                        JSON_VALIDO, MotivoTermino.NAO_APLICAVEL, null, null, Duration.ZERO));

        try (var trace = MDC.putCloseable(TraceContext.MDC_KEY, "trace-modelo-longo")) {
            assertThatThrownBy(() -> novoGerador().gerar("ML-G01", "MANAGER", MESTRA))
                    .isInstanceOfSatisfying(Falha.class,
                            falha -> assertThat(falha.motivo()).isEqualTo(Motivo.RESPOSTA_INVALIDA));
        }
    }

    private GeradorLicaoGatewayIa novoGerador() {
        return new GeradorLicaoGatewayIa(gateway(), json, "MAESTRO", "MAESTRO-APRENDIZADO", 1024);
    }

    private GerarRespostaIaUseCase gateway() {
        return provedorDeTeste::apply;
    }

    private static RespostaIa concluida(String texto) {
        return new RespostaIa("OpenAI", "req-externa", "gpt-4o-mini-2024-07-18", Resultado.CONCLUIDA,
                texto, MotivoTermino.NAO_APLICAVEL, null, null, Duration.ZERO);
    }
}
