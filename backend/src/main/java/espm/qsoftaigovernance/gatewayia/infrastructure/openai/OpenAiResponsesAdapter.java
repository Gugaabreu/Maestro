package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.UsoTokens;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Adapter da Responses API. Nenhum tipo do fornecedor ultrapassa esta classe. */
@Component
public class OpenAiResponsesAdapter implements ProvedorIa {

    private static final Logger LOGGER = LoggerFactory.getLogger(OpenAiResponsesAdapter.class);
    private static final String PROVEDOR = "openai";
    private static final Set<String> LIMITES_NAO_TEMPORARIOS = Set.of(
            "credit_balance_exhausted",
            "organization_spend_limit_exceeded",
            "project_spend_limit_exceeded",
            "organization_usage_limit_exceeded",
            "insufficient_quota"
    );

    private final OpenAiProperties properties;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final PoliticaResilienciaOpenAi resiliencia;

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
                throw mapearErroHttp(resposta);
            }
            return mapearResposta(resposta.body(), latencia, requisicaoId(resposta));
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

    private RespostaIa mapearResposta(String corpo, Duration latencia, String requisicaoExternaId) {
        try {
            var raiz = jsonMapper.readTree(corpo);
            var status = textoObrigatorio(raiz, "status");
            return switch (status) {
                case "completed" -> mapearRespostaConcluida(raiz, latencia);
                case "incomplete" -> mapearRespostaIncompleta(raiz, latencia);
                case "failed" -> throw mapearFalhaDeProcessamento(raiz, requisicaoExternaId);
                case "cancelled" -> throw new FalhaProvedorIaException(
                        Tipo.PROCESSAMENTO_CANCELADO, false, null, requisicaoExternaId, null);
                default -> throw new FalhaProvedorIaException(
                        Tipo.RESPOSTA_INVALIDA, false, null, requisicaoExternaId, null);
            };
        } catch (FalhaProvedorIaException exception) {
            if (exception.requisicaoExternaId() != null || requisicaoExternaId == null) {
                throw exception;
            }
            throw new FalhaProvedorIaException(
                    exception.tipo(),
                    exception.temporaria(),
                    exception.codigoExterno(),
                    requisicaoExternaId,
                    exception);
        } catch (JacksonException | IllegalArgumentException exception) {
            throw new FalhaProvedorIaException(
                    Tipo.RESPOSTA_INVALIDA, false, null, requisicaoExternaId, exception);
        }
    }

    private RespostaIa mapearRespostaConcluida(JsonNode raiz, Duration latencia) {
        if (possuiRecusa(raiz)) {
            return novaResposta(
                    raiz, Resultado.RECUSADA, null, MotivoTermino.RECUSA_DO_PROVEDOR, extrairUso(raiz), latencia);
        }

        var texto = extrairTexto(raiz);
        if (texto == null) {
            throw new FalhaProvedorIaException(Tipo.RESPOSTA_INVALIDA, false, null);
        }
        return novaResposta(
                raiz, Resultado.CONCLUIDA, texto, MotivoTermino.NAO_APLICAVEL, extrairUso(raiz), latencia);
    }

    private RespostaIa mapearRespostaIncompleta(JsonNode raiz, Duration latencia) {
        return novaResposta(
                raiz,
                Resultado.INCOMPLETA,
                extrairTexto(raiz),
                mapearMotivoIncompleto(raiz.path("incomplete_details").path("reason").asString()),
                extrairUso(raiz),
                latencia
        );
    }

    private static RespostaIa novaResposta(
            JsonNode raiz,
            Resultado resultado,
            String texto,
            MotivoTermino motivo,
            UsoTokens usoTokens,
            Duration latencia
    ) {
        return new RespostaIa(
                PROVEDOR,
                textoObrigatorio(raiz, "id"),
                textoObrigatorio(raiz, "model"),
                resultado,
                texto,
                motivo,
                usoTokens,
                null,
                latencia
        );
    }

    private static UsoTokens extrairUso(JsonNode raiz) {
        var uso = raiz.path("usage");
        if (uso.isMissingNode() || uso.isNull()) {
            return null;
        }

        var entrada = tokenOpcional(uso, "input_tokens");
        var saida = tokenOpcional(uso, "output_tokens");
        var total = tokenOpcional(uso, "total_tokens");
        return entrada == null && saida == null && total == null
                ? null
                : new UsoTokens(entrada, saida, total);
    }

    private static Long tokenOpcional(JsonNode uso, String campo) {
        var valor = uso.path(campo);
        if (valor.isMissingNode() || valor.isNull()) {
            return null;
        }
        if (!valor.isIntegralNumber()) {
            throw new FalhaProvedorIaException(Tipo.RESPOSTA_INVALIDA, false, null);
        }
        return valor.longValue();
    }

    private static boolean possuiRecusa(JsonNode raiz) {
        for (var item : raiz.path("output")) {
            for (var conteudo : item.path("content")) {
                if ("refusal".equals(conteudo.path("type").asString())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static MotivoTermino mapearMotivoIncompleto(String motivo) {
        return switch (motivo) {
            case "max_output_tokens" -> MotivoTermino.LIMITE_TOKENS_SAIDA;
            case "content_filter" -> MotivoTermino.FILTRO_DE_CONTEUDO;
            default -> MotivoTermino.OUTRO;
        };
    }

    private FalhaProvedorIaException mapearFalhaDeProcessamento(JsonNode raiz, String requisicaoExternaId) {
        var codigo = codigoSeguro(raiz.path("error").path("code"));
        var indisponivel = "server_error".equals(codigo) || "server_is_overloaded".equals(codigo);
        return new FalhaProvedorIaException(
                indisponivel ? Tipo.INDISPONIVEL : Tipo.PROCESSAMENTO_FALHOU,
                indisponivel,
                codigo,
                requisicaoExternaId,
                null
        );
    }

    private static String extrairTexto(JsonNode raiz) {
        var texto = new StringBuilder();
        for (var item : raiz.path("output")) {
            if (!"message".equals(item.path("type").asString())) {
                continue;
            }
            for (var conteudo : item.path("content")) {
                if ("output_text".equals(conteudo.path("type").asString()) && conteudo.path("text").isString()) {
                    if (!texto.isEmpty()) {
                        texto.append('\n');
                    }
                    texto.append(conteudo.path("text").asString());
                }
            }
        }
        return texto.isEmpty() ? null : texto.toString();
    }

    private static String textoObrigatorio(JsonNode raiz, String campo) {
        var valor = raiz.path(campo);
        if (!valor.isString() || valor.asString().isBlank()) {
            throw new FalhaProvedorIaException(Tipo.RESPOSTA_INVALIDA, false, null);
        }
        return valor.asString();
    }

    private FalhaProvedorIaException mapearErroHttp(HttpResponse<String> resposta) {
        var status = resposta.statusCode();
        var codigo = extrairCodigoSeguro(resposta.body());
        var requisicaoExternaId = requisicaoId(resposta);
        var especifico = mapearStatusEspecifico(status, codigo, requisicaoExternaId);
        if (especifico != null) return especifico;
        if (status >= 400 && status < 500) {
            return new FalhaProvedorIaException(Tipo.REQUISICAO_INVALIDA, false, codigo, requisicaoExternaId, null);
        }
        return new FalhaProvedorIaException(Tipo.INDISPONIVEL, status >= 500, codigo, requisicaoExternaId, null);
    }

    private static FalhaProvedorIaException mapearStatusEspecifico(
            int status, String codigo, String requisicaoExternaId
    ) {
        return switch (status) {
            case 401 -> new FalhaProvedorIaException(
                    Tipo.AUTENTICACAO, false, codigo, requisicaoExternaId, null);
            case 403 -> new FalhaProvedorIaException(
                    Tipo.ACESSO_NEGADO, false, codigo, requisicaoExternaId, null);
            case 408 -> new FalhaProvedorIaException(
                    Tipo.TEMPO_ESGOTADO, true, codigo, requisicaoExternaId, null);
            case 409 -> new FalhaProvedorIaException(
                    Tipo.INDISPONIVEL, true, codigo, requisicaoExternaId, null);
            case 429 -> new FalhaProvedorIaException(
                    Tipo.LIMITE, limiteTemporario(codigo), codigo, requisicaoExternaId, null);
            default -> null;
        };
    }

    private static boolean limiteTemporario(String codigo) {
        return codigo == null || !LIMITES_NAO_TEMPORARIOS.contains(codigo);
    }

    private String extrairCodigoSeguro(String corpo) {
        try {
            return codigoSeguro(jsonMapper.readTree(corpo).path("error").path("code"));
        } catch (JacksonException ignored) {
            // O corpo externo não é propagado quando não segue o contrato esperado.
        }
        return null;
    }

    private static String requisicaoId(HttpResponse<?> resposta) {
        return resposta.headers().firstValue("x-request-id")
                .filter(valor -> valor.matches("[A-Za-z0-9._-]{1,100}"))
                .orElse(null);
    }

    private static String codigoSeguro(JsonNode codigo) {
        if (codigo.isString() && codigo.asString().matches("[A-Za-z0-9._-]{1,100}")) {
            return codigo.asString();
        }
        return null;
    }
}
