package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

/** Adapter da Responses API. Nenhum tipo do fornecedor ultrapassa esta classe. */
@Component
public class OpenAiResponsesAdapter implements ProvedorIa {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpenAiResponsesAdapter.class);
    private static final String PROVEDOR = "openai";
    private final OpenAiProperties properties;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final PoliticaResilienciaOpenAi resiliencia;
    private final RespostaOpenAiMapper respostas;
    private final ErroOpenAiMapper erros;

    @Autowired
    public OpenAiResponsesAdapter(OpenAiProperties properties) {
        this(properties, JsonMapper.builder().build(), HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .build());
    }

    OpenAiResponsesAdapter(OpenAiProperties properties, JsonMapper jsonMapper, HttpClient httpClient) {
        this.properties = Objects.requireNonNull(properties, "As configurações da OpenAI são obrigatórias");
        this.jsonMapper = Objects.requireNonNull(jsonMapper, "O conversor JSON é obrigatório");
        this.httpClient = Objects.requireNonNull(httpClient, "O cliente HTTP é obrigatório");
        this.resiliencia = new PoliticaResilienciaOpenAi(properties);
        this.respostas = new RespostaOpenAiMapper(jsonMapper);
        this.erros = new ErroOpenAiMapper(jsonMapper);
    }

    @Override
    public Identificacao identificar(SolicitacaoIa solicitacao) {
        Objects.requireNonNull(solicitacao, "A solicitação de IA é obrigatória");
        return new Identificacao(
                PROVEDOR,
                solicitacao.modelo() == null ? properties.modelo() : solicitacao.modelo()
        );
    }

    @Override
    public RespostaIa gerar(SolicitacaoIa solicitacao) {
        return TraceContext.noModulo("openai-adapter", () -> gerarNoModulo(solicitacao));
    }

    private RespostaIa gerarNoModulo(SolicitacaoIa solicitacao) {
        Objects.requireNonNull(solicitacao, "A solicitação de IA é obrigatória");
        var inicio = System.nanoTime();
        LOGGER.atInfo()
                .addKeyValue("event", "ai_provider_call_started")
                .addKeyValue("provider", PROVEDOR)
                .log("Chamada ao provedor de IA iniciada");
        try {
            validarLimites(solicitacao);
            if (!properties.possuiCredencial()) {
                throw new FalhaProvedorIaException(Tipo.CONFIGURACAO, false, null);
            }
            var requisicaoHttp = criarRequisicao(solicitacao);
            var resposta = resiliencia.executar(() -> executarChamada(requisicaoHttp, inicio));
            LOGGER.atInfo()
                    .addKeyValue("event", "ai_provider_call_completed")
                    .addKeyValue("provider", PROVEDOR)
                    .addKeyValue("durationMs", (System.nanoTime() - inicio) / 1_000_000)
                    .addKeyValue("result", "success")
                    .log("Chamada ao provedor de IA concluída");
            return resposta;
        } catch (RuntimeException exception) {
            LOGGER.atWarn()
                    .addKeyValue("event", "ai_provider_call_completed")
                    .addKeyValue("provider", PROVEDOR)
                    .addKeyValue("durationMs", (System.nanoTime() - inicio) / 1_000_000)
                    .addKeyValue("result", "error")
                    .addKeyValue("errorType", exception.getClass().getSimpleName())
                    .log("Chamada ao provedor de IA concluída com erro");
            throw exception;
        }
    }

    private RespostaIa executarChamada(HttpRequest requisicao, long inicioNanos) {
        try {
            var resposta = httpClient.send(requisicao,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            var latencia = Duration.ofNanos(System.nanoTime() - inicioNanos);

            if (resposta.statusCode() < 200 || resposta.statusCode() >= 300) {
                throw erros.mapear(resposta);
            }
            return respostas.mapearResposta(resposta.body(), latencia, erros.requisicaoId(resposta));
        } catch (HttpTimeoutException exception) {
            throw new FalhaProvedorIaException(Tipo.TEMPO_ESGOTADO, true, null, exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new FalhaProvedorIaException(Tipo.PROCESSAMENTO_CANCELADO, false, null, exception);
        } catch (IOException exception) {
            throw new FalhaProvedorIaException(Tipo.INDISPONIVEL, true, null, exception);
        }
    }

    private void validarLimites(SolicitacaoIa solicitacao) {
        if (solicitacao.entrada().length() > properties.maximoCaracteresEntrada()
                || solicitacao.maximoTokensSaida() > properties.maximoTokensSaida()) {
            throw new FalhaProvedorIaException(Tipo.REQUISICAO_INVALIDA, false, null);
        }
    }

    private HttpRequest criarRequisicao(SolicitacaoIa solicitacao) {
        try {
            var corpo = jsonMapper.createObjectNode();
            corpo.put("model", solicitacao.modelo() == null ? properties.modelo() : solicitacao.modelo());
            corpo.put("input", solicitacao.entrada());
            corpo.put("max_output_tokens", solicitacao.maximoTokensSaida());
            corpo.put("store", false);

            var builder = HttpRequest.newBuilder(properties.responsesEndpoint())
                    .timeout(properties.timeout())
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(corpo), StandardCharsets.UTF_8));
            TraceContext.atual().ifPresent(traceId -> builder.header(TraceContext.HEADER, traceId));
            return builder.build();
        } catch (JacksonException exception) {
            throw new FalhaProvedorIaException(Tipo.RESPOSTA_INVALIDA, false, null, exception);
        }
    }

}
