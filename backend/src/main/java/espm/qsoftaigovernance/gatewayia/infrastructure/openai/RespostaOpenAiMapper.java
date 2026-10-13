package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.UsoTokens;
import java.time.Duration;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Traduz exclusivamente o protocolo Responses da OpenAI para o contrato do domínio. */
final class RespostaOpenAiMapper {

    private static final String PROVEDOR = "openai";
    private final JsonMapper jsonMapper;

    RespostaOpenAiMapper(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    RespostaIa mapearResposta(String corpo, Duration latencia, String requisicaoExternaId) {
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
                    exception.tipo(), exception.temporaria(), exception.codigoExterno(), requisicaoExternaId, exception);
        } catch (JacksonException | IllegalArgumentException exception) {
            throw new FalhaProvedorIaException(
                    Tipo.RESPOSTA_INVALIDA, false, null, requisicaoExternaId, exception);
        }
    }

    private static RespostaIa mapearRespostaConcluida(JsonNode raiz, Duration latencia) {
        if (possuiRecusa(raiz)) {
            return novaResposta(
                    raiz, Resultado.RECUSADA, null, MotivoTermino.RECUSA_DO_PROVEDOR, extrairUso(raiz), latencia);
        }
        var texto = extrairTexto(raiz);
        if (texto == null) {
            throw new FalhaProvedorIaException(Tipo.RESPOSTA_INVALIDA, false, null);
        }
        return novaResposta(raiz, Resultado.CONCLUIDA, texto, MotivoTermino.NAO_APLICAVEL, extrairUso(raiz), latencia);
    }

    private static RespostaIa mapearRespostaIncompleta(JsonNode raiz, Duration latencia) {
        return novaResposta(raiz, Resultado.INCOMPLETA, extrairTexto(raiz),
                mapearMotivoIncompleto(raiz.path("incomplete_details").path("reason").asString()), extrairUso(raiz), latencia);
    }

    private static RespostaIa novaResposta(JsonNode raiz, Resultado resultado, String texto, MotivoTermino motivo,
                                            UsoTokens usoTokens, Duration latencia) {
        return new RespostaIa(PROVEDOR, textoObrigatorio(raiz, "id"), textoObrigatorio(raiz, "model"),
                resultado, texto, motivo, usoTokens, null, latencia);
    }

    private static UsoTokens extrairUso(JsonNode raiz) {
        var uso = raiz.path("usage");
        if (uso.isMissingNode() || uso.isNull()) {
            return null;
        }
        var entrada = tokenOpcional(uso, "input_tokens");
        var saida = tokenOpcional(uso, "output_tokens");
        var total = tokenOpcional(uso, "total_tokens");
        return entrada == null && saida == null && total == null ? null : new UsoTokens(entrada, saida, total);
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

    private static FalhaProvedorIaException mapearFalhaDeProcessamento(JsonNode raiz, String requisicaoExternaId) {
        var codigo = codigoSeguro(raiz.path("error").path("code"));
        var indisponivel = "server_error".equals(codigo) || "server_is_overloaded".equals(codigo);
        return new FalhaProvedorIaException(indisponivel ? Tipo.INDISPONIVEL : Tipo.PROCESSAMENTO_FALHOU,
                indisponivel, codigo, requisicaoExternaId, null);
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

    private static String codigoSeguro(JsonNode codigo) {
        return codigo.isString() && codigo.asString().matches("[A-Za-z0-9._-]{1,100}")
                ? codigo.asString() : null;
    }
}
