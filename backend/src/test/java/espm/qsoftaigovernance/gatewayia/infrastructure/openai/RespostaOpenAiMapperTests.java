package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RespostaOpenAiMapperTests {

    private final RespostaOpenAiMapper mapper = new RespostaOpenAiMapper(JsonMapper.builder().build());
    private final ErroOpenAiMapper erros = new ErroOpenAiMapper(JsonMapper.builder().build());

    @Test
    void traduzRespostaConcluidaComTextoEUsoDeTokens() {
        var resposta = mapper.mapearResposta("""
                {"id":"resp-1","model":"gpt-test","status":"completed",
                 "output":[{"type":"message","content":[{"type":"output_text","text":"Olá"}]}],
                 "usage":{"input_tokens":3,"output_tokens":5,"total_tokens":8}}
                """, Duration.ofMillis(12), "request-1");

        assertThat(resposta.provedor()).isEqualTo("openai");
        assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
        assertThat(resposta.texto()).isEqualTo("Olá");
        assertThat(resposta.usoTokens().total()).isEqualTo(8L);
    }

    @Test
    void preservaMotivoDeRespostaIncompleta() {
        var resposta = mapper.mapearResposta("""
                {"id":"resp-2","model":"gpt-test","status":"incomplete",
                 "incomplete_details":{"reason":"content_filter"},"output":[]}
                """, Duration.ZERO, null);

        assertThat(resposta.resultado()).isEqualTo(Resultado.INCOMPLETA);
        assertThat(resposta.motivoTermino()).isEqualTo(MotivoTermino.FILTRO_DE_CONTEUDO);
    }

    @Test
    void traduzQuotaDefinitivaSemExporCorpoExterno() {
        HttpResponse<String> resposta = respostaHttp(429,
                "{\"error\":{\"code\":\"insufficient_quota\"}}", "req_123");

        var falha = erros.mapear(resposta);

        assertThat(falha.tipo()).isEqualTo(Tipo.LIMITE);
        assertThat(falha.temporaria()).isFalse();
        assertThat(falha.codigoExterno()).isEqualTo("insufficient_quota");
        assertThat(falha.requisicaoExternaId()).isEqualTo("req_123");
    }

    @Test
    void rejeitaRespostaSemCamposObrigatorios() {
        assertThatThrownBy(() -> mapper.mapearResposta("{\"status\":\"completed\"}", Duration.ZERO, null))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class,
                        erro -> assertThat(erro.tipo()).isEqualTo(Tipo.RESPOSTA_INVALIDA));
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> respostaHttp(int status, String corpo, String requisicaoId) {
        HttpResponse<String> resposta = mock(HttpResponse.class);
        when(resposta.statusCode()).thenReturn(status);
        when(resposta.body()).thenReturn(corpo);
        when(resposta.headers()).thenReturn(HttpHeaders.of(
                Map.of("x-request-id", List.of(requisicaoId)), (nome, valor) -> true
        ));
        return resposta;
    }
}
