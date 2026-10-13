package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import java.net.http.HttpResponse;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Classifica respostas HTTP de erro da OpenAI sem expor detalhes inseguros do fornecedor. */
final class ErroOpenAiMapper {

    private static final Set<String> LIMITES_NAO_TEMPORARIOS = Set.of(
            "credit_balance_exhausted",
            "organization_spend_limit_exceeded",
            "project_spend_limit_exceeded",
            "organization_usage_limit_exceeded",
            "insufficient_quota"
    );

    private final JsonMapper jsonMapper;

    ErroOpenAiMapper(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    FalhaProvedorIaException mapear(HttpResponse<String> resposta) {
        var status = resposta.statusCode();
        var codigo = extrairCodigoSeguro(resposta.body());
        var requisicaoExternaId = requisicaoId(resposta);
        var especifico = mapearStatusEspecifico(status, codigo, requisicaoExternaId);
        if (especifico != null) {
            return especifico;
        }
        if (status >= 400 && status < 500) {
            return new FalhaProvedorIaException(Tipo.REQUISICAO_INVALIDA, false, codigo, requisicaoExternaId, null);
        }
        return new FalhaProvedorIaException(Tipo.INDISPONIVEL, status >= 500, codigo, requisicaoExternaId, null);
    }

    String requisicaoId(HttpResponse<?> resposta) {
        return resposta.headers().firstValue("x-request-id")
                .filter(valor -> valor.matches("[A-Za-z0-9._-]{1,100}"))
                .orElse(null);
    }

    private static FalhaProvedorIaException mapearStatusEspecifico(
            int status, String codigo, String requisicaoExternaId
    ) {
        return switch (status) {
            case 401 -> new FalhaProvedorIaException(Tipo.AUTENTICACAO, false, codigo, requisicaoExternaId, null);
            case 403 -> new FalhaProvedorIaException(Tipo.ACESSO_NEGADO, false, codigo, requisicaoExternaId, null);
            case 408 -> new FalhaProvedorIaException(Tipo.TEMPO_ESGOTADO, true, codigo, requisicaoExternaId, null);
            case 409 -> new FalhaProvedorIaException(Tipo.INDISPONIVEL, true, codigo, requisicaoExternaId, null);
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
            return null;
        }
    }

    private static String codigoSeguro(JsonNode codigo) {
        return codigo.isString() && codigo.asString().matches("[A-Za-z0-9._-]{1,100}")
                ? codigo.asString()
                : null;
    }
}
