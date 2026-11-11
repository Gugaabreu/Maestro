package espm.qsoftaigovernance.gatewayia;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.internal.GerarRespostaIaService;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.infrastructure.TraceIdFilter;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TraceIdLoggingIntegrationTests {

    private static final String TRACE_ID = "trace-e2e-modulos-001";
    private static final String SENHA = "SENHA-SENTINELA-NAO-LOGAR";
    private static final String JWT = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJzZW50aW5lbGEifQ.assinatura-sentinela";
    private static final String CHAVE_API = "sk-chave-sentinela-nao-logar";
    private static final String PROMPT = "PROMPT-SENTINELA-NAO-LOGAR";
    private static final String RESPOSTA = "RESPOSTA-SENTINELA-NAO-LOGAR";

    @Test
    void rastreiaHttpEGatewaySemVazarDadosSensiveis() throws Exception {
        var filtro = new TraceIdFilter();
        var servico = novoServico();
        var request = new MockHttpServletRequest("POST", "/api/v1/gateway-ia/respostas");
        request.addHeader("X-Trace-Id", TRACE_ID);
        request.addHeader("Authorization", "Bearer " + JWT);
        request.addHeader("X-Api-Key", CHAVE_API);
        request.addHeader("X-Debug-Password", SENHA);
        var response = new MockHttpServletResponse();

        var http = capturar(TraceIdFilter.class);
        var gateway = capturar(GerarRespostaIaService.class);
        try {
            filtro.doFilter(request, response, (requisicao, resposta) -> {
                var resultado = servico.gerar(
                        new ContextoUsoIa("TENANT-1", "USER-1", null),
                        new SolicitacaoIa(CHAVE_API, PROMPT, 20)
                );
                assertThat(resultado.provedor()).isEqualTo("provedor-controlado");
                assertThat(resultado.requisicaoId()).isEqualTo("req-1");
                assertThat(resultado.resultado()).isEqualTo(RespostaIa.Resultado.CONCLUIDA);
                assertThat(resultado.texto()).isEqualTo(RESPOSTA);
            });

            var eventos = java.util.stream.Stream.concat(
                    http.appender().list.stream(), gateway.appender().list.stream()).toList();
            assertThat(eventos).hasSizeGreaterThanOrEqualTo(3);
            assertThat(eventos).allSatisfy(evento ->
                    assertThat(evento.getMDCPropertyMap()).containsEntry("traceId", TRACE_ID));
            assertThat(http.appender().list).allSatisfy(evento ->
                    assertThat(evento.getMDCPropertyMap()).containsEntry("module", "http"));
            assertThat(gateway.appender().list).allSatisfy(evento ->
                    assertThat(evento.getMDCPropertyMap()).containsEntry("module", "gatewayia"));
            assertThat(conteudo(eventos))
                    .doesNotContain(SENHA, JWT, CHAVE_API, PROMPT, RESPOSTA);
            assertThat(response.getHeader("X-Trace-Id")).isEqualTo(TRACE_ID);
        } finally {
            remover(http);
            remover(gateway);
        }
    }

    private static GerarRespostaIaService novoServico() {
        ProvedorIa provedor = new ProvedorIa() {
            @Override
            public Identificacao identificar(SolicitacaoIa solicitacao) {
                return new Identificacao("provedor-controlado", solicitacao.modelo());
            }

            @Override
            public RespostaIa gerar(SolicitacaoIa solicitacao) {
                return new RespostaIa(
                        "provedor-controlado", "req-1", "modelo-controlado",
                        RespostaIa.Resultado.CONCLUIDA, RESPOSTA,
                        RespostaIa.MotivoTermino.NAO_APLICAVEL, null, null, Duration.ZERO
                );
            }
        };
        return new GerarRespostaIaService(
                provedor, metadado -> { }, Clock.systemUTC(),
                (tenant, ferramenta, modeloId, fornecedor, modelo) -> { },
                (contexto, solicitacao) -> { }, (contexto, solicitacao) -> { },
                new espm.qsoftaigovernance.governanca.application.MetricasOperacionais(
                        new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
    }

    private static Captura capturar(Class<?> tipo) {
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        var logger = (Logger) LoggerFactory.getLogger(tipo);
        var nivelAnterior = logger.getLevel();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);
        return new Captura(logger, nivelAnterior, appender);
    }

    private static void remover(Captura captura) {
        captura.logger().detachAppender(captura.appender());
        captura.logger().setLevel(captura.nivelAnterior());
        captura.appender().stop();
    }

    private static String conteudo(List<ILoggingEvent> eventos) {
        return eventos.stream()
                .map(evento -> evento.getFormattedMessage() + evento.getMDCPropertyMap()
                        + evento.getKeyValuePairs())
                .reduce("", String::concat);
    }

    private record Captura(Logger logger, Level nivelAnterior, ListAppender<ILoggingEvent> appender) {
    }
}
