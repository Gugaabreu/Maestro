package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import espm.qsoftaigovernance.gatewayia.application.internal.GerarRespostaIaService;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenAiResponsesAdapterTests {

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "401,AUTENTICACAO,false", "403,ACESSO_NEGADO,false", "408,TEMPO_ESGOTADO,true",
            "409,INDISPONIVEL,true", "422,REQUISICAO_INVALIDA,false", "500,INDISPONIVEL,true"
    })
    void classificaErrosHttpSemExporCorpo(int status, Tipo tipo, boolean temporaria) {
        configurarResiliencia(Duration.ofSeconds(2), 1, Duration.ofMillis(1), 5, Duration.ofMillis(100));
        servidor.createContext("/v1/responses", e -> responder(e, status, "corpo externo sigiloso"));
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, erro -> {
                    assertThat(erro.tipo()).isEqualTo(tipo);
                    assertThat(erro.temporaria()).isEqualTo(temporaria);
                    assertThat(erro.codigoExterno()).isNull();
                    assertThat(erro.requisicaoExternaId()).isEqualTo("req_teste");
                    assertThat(erro.getMessage()).doesNotContain("sigiloso");
                });
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"rate_limit_exceeded", "insufficient_quota", "credit_balance_exhausted", "organization_spend_limit_exceeded"})
    void distingueRateLimitTemporarioDeQuotaEsgotada(String codigo) {
        configurarResiliencia(Duration.ofSeconds(2), 2, Duration.ofMillis(1), 5, Duration.ofMillis(100));
        var chamadas = new AtomicInteger();
        servidor.createContext("/v1/responses", e -> {
            chamadas.incrementAndGet();
            responder(e, 429, "{\"error\":{\"code\":\"" + codigo + "\"}}");
        });
        boolean temporario = codigo.equals("rate_limit_exceeded");
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, erro -> {
                    assertThat(erro.tipo()).isEqualTo(Tipo.LIMITE);
                    assertThat(erro.temporaria()).isEqualTo(temporario);
                });
        assertThat(chamadas.get()).isEqualTo(temporario ? 2 : 1);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"{}", "null", "{\"input_tokens\":null}", "{\"output_tokens\":2}", "{\"input_tokens\":1,\"output_tokens\":2}"})
    void aceitaUsoDeTokensParcialSemInventarTotais(String uso) {
        var raiz = jsonMapper.readTree(respostaConcluida("resp_partial"));
        ((tools.jackson.databind.node.ObjectNode) raiz).set("usage", jsonMapper.readTree(uso));
        servidor.createContext("/v1/responses", e -> responder(e, 200, raiz.toString()));
        var resposta=gerar(new SolicitacaoIa(null,"Entrada",10));
        assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
        if (resposta.usoTokens()!=null) assertThat(resposta.usoTokens().total()).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"\"dez\"", "1.5", "-1"})
    void rejeitaContadorDeTokensInvalido(String valor) {
        String corpo=respostaConcluida("resp_invalid").replace("\"input_tokens\": 1", "\"input_tokens\": " + valor);
        servidor.createContext("/v1/responses", e -> responder(e,200,corpo));
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null,"Entrada",10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, erro -> assertThat(erro.tipo()).isEqualTo(Tipo.RESPOSTA_INVALIDA));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"max_output_tokens,LIMITE_TOKENS_SAIDA", "content_filter,FILTRO_DE_CONTEUDO", "desconhecido,OUTRO"})
    void preservaMotivoDeRespostaIncompleta(String motivo, MotivoTermino esperado) {
        var corpo=respostaConcluida("resp_incomplete").replace("\"completed\"", "\"incomplete\"")
                .replace("\"usage\":", "\"incomplete_details\":{\"reason\":\""+motivo+"\"},\"usage\":");
        servidor.createContext("/v1/responses", e -> responder(e,200,corpo));
        var resposta=gerar(new SolicitacaoIa(null,"Entrada",10));
        assertThat(resposta.resultado()).isEqualTo(Resultado.INCOMPLETA);
        assertThat(resposta.motivoTermino()).isEqualTo(esperado);
    }

    @Test void concatenaTextosIgnorandoOutrosTiposDeSaida() {
        String corpo="""
                {"id":"resp_multi","model":"modelo","status":"completed","output":[
                  {"type":"reasoning"},
                  {"type":"message","content":[{"type":"other"},{"type":"output_text","text":"Primeiro"},
                    {"type":"output_text","text":2},{"type":"output_text","text":"Segundo"}]}]}
                """;
        servidor.createContext("/v1/responses",e -> responder(e,200,corpo));
        assertThat(gerar(new SolicitacaoIa(null,"Entrada",10)).texto()).isEqualTo("Primeiro\nSegundo");
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"{}", "not-json", "{\"status\":\"queued\"}",
            "{\"status\":\"completed\",\"output\":[]}",
            "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"x\"}]}]}"})
    void rejeitaRespostaSemContratoMinimo(String corpo) {
        servidor.createContext("/v1/responses",e -> responder(e,200,corpo));
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null,"Entrada",10))).isInstanceOf(FalhaProvedorIaException.class);
    }

    private static final String CHAVE = "chave-controlada-do-teste";
    private static final ContextoUsoIa CONTEXTO = new ContextoUsoIa("empresa-teste", "usuario-teste", null);

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final AtomicReference<String> autorizacaoRecebida = new AtomicReference<>();
    private final AtomicReference<String> corpoRecebido = new AtomicReference<>();
    private final AtomicReference<String> traceIdRecebido = new AtomicReference<>();
    private final ConcurrentLinkedQueue<String> idempotenciasRecebidas = new ConcurrentLinkedQueue<>();
    private HttpServer servidor;
    private HttpClient clienteHttp;
    private URI baseUrl;
    private GerarRespostaIaService servico;

    @BeforeEach
    void iniciarServidor() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.start();

        baseUrl = URI.create("http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1");
        configurarResiliencia(Duration.ofSeconds(2), 3, Duration.ofMillis(5), 5, Duration.ofMillis(100));
    }

    @AfterEach
    void encerrarServidor() {
        MDC.clear();
        servidor.stop(0);
        if (clienteHttp != null) {
            clienteHttp.close();
        }
    }

    @Test
    void devePropagarTraceIdSemEnviarConteudoSensivelEmHeadersDeObservabilidade() {
        MDC.put("traceId", "trace-gateway-001");
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200,
                respostaConcluida("resp_trace")));
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        var logger = (Logger) LoggerFactory.getLogger(OpenAiResponsesAdapter.class);
        var nivelAnterior = logger.getLevel();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);

        try {
            gerar(new SolicitacaoIa(CHAVE, "prompt que não deve virar header", 10));
            assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 4_097)))
                    .isInstanceOf(FalhaProvedorIaException.class);

            assertThat(traceIdRecebido).hasValue("trace-gateway-001");
            assertThat(appender.list).isNotEmpty().allSatisfy(evento -> {
                assertThat(evento.getMDCPropertyMap())
                        .containsEntry("traceId", "trace-gateway-001")
                        .containsEntry("module", "openai-adapter");
                assertThat(evento.getFormattedMessage() + evento.getKeyValuePairs())
                        .doesNotContain(CHAVE, "prompt que não deve virar header", "Resposta controlada");
            });
            assertThat(appender.list)
                    .anySatisfy(evento -> assertThat(evento.getKeyValuePairs().toString())
                            .contains("event=\"ai_provider_call_completed\"", "result=\"error\""));
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(nivelAnterior);
            appender.stop();
        }
    }

    @Test
    void deveExecutarChamadaEConverterRespostaParaContratoInterno() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_123",
                  "status": "completed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "output": [{
                    "type": "message",
                    "content": [{"type": "output_text", "text": "Resposta controlada"}]
                  }],
                  "usage": {"input_tokens": 11, "output_tokens": 4, "total_tokens": 15}
                }
                """));

        var resposta = gerar(new SolicitacaoIa(null, "Resuma o relatório", 120));

        assertThat(clienteHttp.connectTimeout()).contains(Duration.ofSeconds(2));
        assertThat(resposta.provedor()).isEqualTo("openai");
        assertThat(resposta.requisicaoId()).isEqualTo("resp_123");
        assertThat(resposta.modelo()).isEqualTo("gpt-4o-mini-2024-07-18");
        assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(resposta.texto()).isEqualTo("Resposta controlada");
        assertThat(resposta.motivoTermino()).isEqualTo(MotivoTermino.NAO_APLICAVEL);
        assertThat(resposta.usoTokens().entrada()).isEqualTo(11);
        assertThat(resposta.usoTokens().saida()).isEqualTo(4);
        assertThat(resposta.usoTokens().total()).isEqualTo(15);
        assertThat(resposta.custoUsd()).isNull();
        assertThat(resposta.latencia()).isGreaterThanOrEqualTo(Duration.ZERO);
        assertThat(autorizacaoRecebida).hasValue("Bearer " + CHAVE);
        assertThat(idempotenciasRecebidas).allMatch(valor -> valor != null && !valor.isBlank());

        var requisicao = jsonMapper.readTree(corpoRecebido.get());
        assertThat(requisicao.path("model").asString()).isEqualTo("gpt-4o-mini");
        assertThat(requisicao.path("input").asString()).isEqualTo("Resuma o relatório");
        assertThat(requisicao.path("max_output_tokens").asInt()).isEqualTo(120);
        assertThat(requisicao.path("store").asBoolean()).isFalse();
        assertThat(requisicao.has("text")).isFalse();
    }

    @Test
    void deveSolicitarObjetoJsonQuandoOFormatoFoiPedido() {
        servidor.createContext("/v1/responses",
                exchange -> responder(exchange, 200, respostaConcluida("resp-json")));

        gerar(new SolicitacaoIa("T13", "M20", "gpt-4o-mini", "Retorne um objeto JSON", 120, true));

        var requisicao = jsonMapper.readTree(corpoRecebido.get());
        assertThat(requisicao.path("text")).isEqualTo(jsonMapper.readTree("""
                {"format":{"type":"json_object"}}
                """));
        assertThat(requisicao.path("store").asBoolean()).isFalse();
    }

    @Test
    void deveFecharContextoSemEsperarRespostaEmAndamento() throws Exception {
        var chamadaRecebida = new CountDownLatch(1);
        var liberarResposta = new CountDownLatch(1);
        servidor.createContext("/v1/responses", exchange -> {
            chamadaRecebida.countDown();
            try {
                if (liberarResposta.await(15, TimeUnit.SECONDS)) {
                    responder(exchange, 200, respostaConcluida("resp_em_andamento"));
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });

        try (var contexto = new AnnotationConfigApplicationContext()) {
            TestPropertyValues.of(
                    "gateway.ia.openai.base-url=" + baseUrl,
                    "gateway.ia.openai.api-key=" + CHAVE,
                    "gateway.ia.openai.modelo=gpt-4o-mini",
                    "gateway.ia.openai.timeout=PT30S",
                    "gateway.ia.openai.maximo-caracteres-entrada=50000",
                    "gateway.ia.openai.maximo-tokens-saida=4096",
                    "gateway.ia.openai.maximo-tentativas=1",
                    "gateway.ia.openai.backoff-inicial=PT0.005S",
                    "gateway.ia.openai.limiar-falhas-circuito=5",
                    "gateway.ia.openai.duracao-circuito-aberto=PT0.1S"
            ).applyTo(contexto);
            contexto.register(OpenAiConfiguration.class);
            contexto.refresh();
            var cliente = contexto.getBean(HttpClient.class);
            var provedor = contexto.getBean(ProvedorIa.class);
            var chamada = CompletableFuture.supplyAsync(() -> provedor.gerar(new SolicitacaoIa(null, "Entrada", 10)));

            try {
                assertThat(chamadaRecebida.await(5, TimeUnit.SECONDS)).isTrue();
                CompletableFuture.runAsync(contexto::close).get(3, TimeUnit.SECONDS);
                assertThat(chamada).isNotDone();
            } finally {
                liberarResposta.countDown();
            }

            assertThat(chamada.get(5, TimeUnit.SECONDS).requisicaoId()).isEqualTo("resp_em_andamento");
            assertThat(cliente.awaitTermination(Duration.ofSeconds(5))).isTrue();
        }
    }

    @Test
    void deveInterromperChamadaAoExcederTimeoutERetornarErroControlado() throws Exception {
        configurarResiliencia(Duration.ofSeconds(1), 1, Duration.ofMillis(5), 5, Duration.ofMillis(100));
        var tentativas = new AtomicInteger();
        var chamadaRecebida = new CountDownLatch(1);
        var liberarResposta = new CountDownLatch(1);
        servidor.createContext("/v1/responses", exchange -> {
            tentativas.incrementAndGet();
            chamadaRecebida.countDown();
            try {
                liberarResposta.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
            responder(exchange, 200, respostaConcluida("resp_atrasada"));
        });

        var chamada = CompletableFuture.supplyAsync(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)));
        try {
            assertThat(chamadaRecebida.await(5, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> chamada.get(3, TimeUnit.SECONDS))
                    .isInstanceOfSatisfying(java.util.concurrent.ExecutionException.class, exception -> {
                        assertThat(exception.getCause())
                                .isInstanceOfSatisfying(FalhaProvedorIaException.class, falha -> {
                                    assertThat(falha.tipo()).isEqualTo(Tipo.TEMPO_ESGOTADO);
                                    assertThat(falha.temporaria()).isTrue();
                                    assertThat(falha.getMessage())
                                            .doesNotContain(CHAVE)
                                            .doesNotContain("Entrada");
                                });
                    });
            assertThat(tentativas).hasValue(1);
        } finally {
            liberarResposta.countDown();
        }
    }

    @Test
    void deveRepetirSomenteFalhaElegivelComBackoffEChaveIdempotente() {
        configurarResiliencia(Duration.ofSeconds(2), 3, Duration.ofMillis(10), 5, Duration.ofMillis(100));
        var tentativas = new AtomicInteger();
        servidor.createContext("/v1/responses", exchange -> {
            if (tentativas.incrementAndGet() < 3) {
                responder(exchange, 503, """
                        {"error": {"code": "server_overloaded", "message": "detalhe externo"}}
                        """);
                return;
            }
            responder(exchange, 200, respostaConcluida("resp_retry"));
        });

        var resposta = gerar(new SolicitacaoIa(null, "Entrada", 10));

        assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(tentativas).hasValue(3);
        assertThat(idempotenciasRecebidas).hasSize(3);
        assertThat(idempotenciasRecebidas.stream().distinct()).hasSize(1);
    }

    @Test
    void naoDeveRepetirFalhaNaoElegivel() {
        configurarResiliencia(Duration.ofSeconds(2), 3, Duration.ofMillis(5), 5, Duration.ofMillis(100));
        var tentativas = new AtomicInteger();
        servidor.createContext("/v1/responses", exchange -> {
            tentativas.incrementAndGet();
            responder(exchange, 400, """
                    {"error": {"code": "invalid_request", "message": "detalhe externo"}}
                    """);
        });

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.REQUISICAO_INVALIDA);
                    assertThat(exception.temporaria()).isFalse();
                });
        assertThat(tentativas).hasValue(1);
    }

    @Test
    void deveAbrirCircuitoEBloquearAteUmaChamadaDeRecuperacao() throws InterruptedException {
        configurarResiliencia(Duration.ofSeconds(2), 1, Duration.ofMillis(5), 2, Duration.ofMillis(80));
        var tentativas = new AtomicInteger();
        servidor.createContext("/v1/responses", exchange -> {
            var tentativa = tentativas.incrementAndGet();
            if (tentativa <= 2) {
                responder(exchange, 503, """
                        {"error": {"code": "server_overloaded", "message": "detalhe externo"}}
                        """);
                return;
            }
            responder(exchange, 200, respostaConcluida("resp_recuperada_" + tentativa));
        });

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOf(FalhaProvedorIaException.class);
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOf(FalhaProvedorIaException.class);

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.CIRCUITO_ABERTO);
                    assertThat(exception.getMessage()).doesNotContain(CHAVE);
                });
        assertThat(tentativas).hasValue(2);

        Thread.sleep(Duration.ofMillis(120));
        assertThat(gerar(new SolicitacaoIa(null, "Entrada", 10)).resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(gerar(new SolicitacaoIa(null, "Entrada", 10)).resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(tentativas).hasValue(4);
    }

    @Test
    void deveConcluirQuandoOProvedorNaoInformarUsoDeTokens() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_sem_uso",
                  "status": "completed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "output": [{
                    "type": "message",
                    "content": [{"type": "output_text", "text": "Resposta sem contadores"}]
                  }]
                }
                """));

        var resposta = gerar(new SolicitacaoIa(null, "Entrada", 20));

        assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(resposta.usoTokens()).isNull();
    }

    @Test
    void devePreservarSomenteOsContadoresInformadosPeloProvedor() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_uso_parcial",
                  "status": "completed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "output": [{
                    "type": "message",
                    "content": [{"type": "output_text", "text": "Resposta com uso parcial"}]
                  }],
                  "usage": {"input_tokens": 9}
                }
                """));

        var resposta = gerar(new SolicitacaoIa(null, "Entrada", 20));

        assertThat(resposta.usoTokens().entrada()).isEqualTo(9L);
        assertThat(resposta.usoTokens().saida()).isNull();
        assertThat(resposta.usoTokens().total()).isNull();
    }

    @Test
    void deveConverterRecusaSemExporTextoDoProvedorComoRespostaConcluida() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_recusada",
                  "status": "completed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "output": [{
                    "type": "message",
                    "content": [{"type": "refusal", "refusal": "explicação externa"}]
                  }],
                  "usage": {"input_tokens": 8, "output_tokens": 3, "total_tokens": 11}
                }
                """));

        var resposta = gerar(new SolicitacaoIa(null, "Entrada", 20));

        assertThat(resposta.resultado()).isEqualTo(Resultado.RECUSADA);
        assertThat(resposta.motivoTermino()).isEqualTo(MotivoTermino.RECUSA_DO_PROVEDOR);
        assertThat(resposta.texto()).isNull();
        assertThat(resposta.usoTokens().total()).isEqualTo(11);
    }

    @Test
    void deveConverterRespostaIncompletaESeuMotivo() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_incompleta",
                  "status": "incomplete",
                  "model": "gpt-4o-mini-2024-07-18",
                  "incomplete_details": {"reason": "max_output_tokens"},
                  "output": [{
                    "type": "message",
                    "content": [{"type": "output_text", "text": "Resposta parcial"}]
                  }],
                  "usage": null
                }
                """));

        var resposta = gerar(new SolicitacaoIa(null, "Entrada", 20));

        assertThat(resposta.resultado()).isEqualTo(Resultado.INCOMPLETA);
        assertThat(resposta.motivoTermino()).isEqualTo(MotivoTermino.LIMITE_TOKENS_SAIDA);
        assertThat(resposta.texto()).isEqualTo("Resposta parcial");
        assertThat(resposta.usoTokens()).isNull();
    }

    @Test
    void deveConverterErroDoProvedorSemExporMensagemOuCredencial() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 429, """
                {
                  "error": {
                    "code": "rate_limit_exceeded",
                    "message": "mensagem externa que não deve vazar"
                  }
                }
                """));

        assertThatThrownBy(() -> gerar(new SolicitacaoIa("gpt-4o-mini", "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.LIMITE);
                    assertThat(exception.temporaria()).isTrue();
                    assertThat(exception.codigoExterno()).isEqualTo("rate_limit_exceeded");
                    assertThat(exception.requisicaoExternaId()).isEqualTo("req_teste");
                    assertThat(exception.getMessage())
                            .doesNotContain("mensagem externa")
                            .doesNotContain(CHAVE);
                });
    }

    @Test
    void naoDeveMarcarLimiteFinanceiroComoTemporario() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 429, """
                {"error": {"code": "credit_balance_exhausted", "message": "sem créditos"}}
                """));

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.LIMITE);
                    assertThat(exception.temporaria()).isFalse();
                    assertThat(exception.codigoExterno()).isEqualTo("credit_balance_exhausted");
                });
    }

    @Test
    void deveConverterFalhaDeProcessamentoDoCorpoDoProvedor() {
        servidor.createContext("/v1/responses", exchange -> responder(exchange, 200, """
                {
                  "id": "resp_falhou",
                  "status": "failed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "error": {"code": "server_error", "message": "falha externa"},
                  "output": [],
                  "usage": null
                }
                """));

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.INDISPONIVEL);
                    assertThat(exception.temporaria()).isTrue();
                    assertThat(exception.codigoExterno()).isEqualTo("server_error");
                    assertThat(exception.requisicaoExternaId()).isEqualTo("req_teste");
                    assertThat(exception.getMessage()).doesNotContain("falha externa");
                });
    }

    @Test
    void deveRejeitarSolicitacaoAcimaDosLimitesAntesDaChamada() {
        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "x".repeat(50_001), 10)))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class, exception -> {
                    assertThat(exception.tipo()).isEqualTo(Tipo.REQUISICAO_INVALIDA);
                    assertThat(exception.temporaria()).isFalse();
                });

        assertThatThrownBy(() -> gerar(new SolicitacaoIa(null, "Entrada", 4_097)))
                .isInstanceOf(FalhaProvedorIaException.class)
                .hasMessage("A solicitação de IA é inválida");
    }

    @Test
    void deveSinalizarConfiguracaoAusenteSemEnviarRequisicao() {
        var requisicoes = new AtomicInteger();
        servidor.createContext("/v1/responses", exchange -> {
            requisicoes.incrementAndGet();
            responder(exchange, 401, "{}");
        });
        var properties = new OpenAiProperties(baseUrl, "", "gpt-4o-mini", Duration.ofSeconds(2),
                50_000, 4_096, 1, Duration.ofMillis(1), 5, Duration.ofMillis(100));
        var configuracao = new OpenAiConfiguration();
        try (var cliente = configuracao.openAiHttpClient(properties)) {
            var adapter = configuracao.openAiResponsesAdapter(properties, cliente);
            assertThatThrownBy(() -> adapter.gerar(new SolicitacaoIa(null, "Entrada sintética", 16)))
                    .isInstanceOfSatisfying(FalhaProvedorIaException.class, falha -> {
                        assertThat(falha.tipo()).isEqualTo(Tipo.CONFIGURACAO);
                        assertThat(falha.temporaria()).isFalse();
                    });
        }
        assertThat(requisicoes.get()).isZero();
    }


    private void responder(HttpExchange exchange, int status, String corpo) throws IOException {
        autorizacaoRecebida.set(exchange.getRequestHeaders().getFirst("Authorization"));
        traceIdRecebido.set(exchange.getRequestHeaders().getFirst("X-Trace-Id"));
        idempotenciasRecebidas.add(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
        corpoRecebido.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        var bytes = corpo.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.getResponseHeaders().set("x-request-id", "req_teste");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private void configurarResiliencia(
            Duration timeout,
            int maximoTentativas,
            Duration backoffInicial,
            int limiarFalhasCircuito,
            Duration duracaoCircuitoAberto
    ) {
        var properties = new OpenAiProperties(
                baseUrl,
                CHAVE,
                "gpt-4o-mini",
                timeout,
                50_000,
                4_096,
                maximoTentativas,
                backoffInicial,
                limiarFalhasCircuito,
                duracaoCircuitoAberto
        );
        if (clienteHttp != null) {
            clienteHttp.close();
        }
        var configuracao = new OpenAiConfiguration();
        clienteHttp = configuracao.openAiHttpClient(properties);
        var adapter = configuracao.openAiResponsesAdapter(properties, clienteHttp);
        servico = new GerarRespostaIaService(
                adapter, metadado -> { }, Clock.systemUTC(),
                (empresa, ferramenta, modeloId, provedor, modelo) -> { },
                (contexto, solicitacao) -> { }, (contexto, solicitacao) -> { },
                new espm.qsoftaigovernance.governanca.application.MetricasOperacionais(
                        new io.micrometer.core.instrument.simple.SimpleMeterRegistry()));
    }

    private static String respostaConcluida(String id) {
        return """
                {
                  "id": "%s",
                  "status": "completed",
                  "model": "gpt-4o-mini-2024-07-18",
                  "output": [{
                    "type": "message",
                    "content": [{"type": "output_text", "text": "Resposta controlada"}]
                  }],
                  "usage": {"input_tokens": 1, "output_tokens": 1, "total_tokens": 2}
                }
                """.formatted(id);
    }

    private static void aguardar(Duration duracao) throws IOException {
        try {
            Thread.sleep(duracao);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("Servidor simulado interrompido", exception);
        }
    }

    private RespostaIa gerar(SolicitacaoIa solicitacao) {
        return servico.gerar(CONTEXTO, solicitacao);
    }
}
