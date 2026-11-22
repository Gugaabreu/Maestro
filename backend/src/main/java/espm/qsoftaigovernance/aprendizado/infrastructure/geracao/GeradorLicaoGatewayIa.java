package espm.qsoftaigovernance.aprendizado.infrastructure.geracao;

import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase.GeracaoJson;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase.ResultadoTexto;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.gatewayia.application.PoliticaVioladaException;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;
import java.util.regex.Pattern;

@Component
public class GeradorLicaoGatewayIa implements GeradorLicao {

    private static final String TENANT_PLATAFORMA = "MAESTRO";
    private static final String FERRAMENTA_ID = "T13";
    private static final String MODELO_ID = "M20";
    private static final String MODELO = "gpt-4o-mini";
    private static final Pattern TECNICA = Pattern.compile("ML-[PIG][0-9]{2}");
    private static final Set<String> PERFIS = Set.of("COLLABORATOR", "MANAGER", "TENANT_ADMIN");
    private static final String INSTRUCOES = """
            Adapte a lição do Maestro para o perfil profissional informado. Use o material curado como fonte.
            Copie literalmente teoria e conceito, inclusive pontuação, e adapte a linguagem e o exemplo apenas
            na prática e no desafio. Preserve todos os marcadores obrigatórios no enunciado do desafio e
            todos os termos-chave no material apresentado. Use exemplos fictícios. Preserve as limitações do
            material. Mantenha números, percentuais e marcadores no mesmo bloco. Não acrescente números,
            percentuais, links, políticas, orientações ou dados de pessoas ou empresas.
            Responda somente com um objeto JSON com quatro campos de texto: teoria, conceito, pratica e desafio.
            Material curado (JSON):
            """;

    private final GerarRespostaIaUseCase gateway;
    private final JsonMapper json;
    private final ObjectReader leitorResposta;
    private final String tenantId;
    private final String usuarioId;
    private final int maximoTokensSaida;

    public GeradorLicaoGatewayIa(
            GerarRespostaIaUseCase gateway,
            JsonMapper json,
            @Value("${aprendizado.geracao.tenant-id:MAESTRO}") String tenantId,
            @Value("${aprendizado.geracao.usuario-id:MAESTRO-APRENDIZADO}") String usuarioId,
            @Value("${gateway.ia.openai.maximo-tokens-saida:4096}") int maximoTokensSaida
    ) {
        if (!TENANT_PLATAFORMA.equals(tenantId)) {
            throw new IllegalArgumentException("A geração de lições usa o tenant de plataforma MAESTRO");
        }
        this.gateway = gateway;
        this.json = json;
        this.leitorResposta = json.reader().with(
                DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
        this.tenantId = tenantId;
        this.usuarioId = usuarioId;
        this.maximoTokensSaida = maximoTokensSaida;
    }

    @Override
    public Resultado gerar(String codigoTecnica, String perfil, LicaoMestra mestra) {
        validarContextoPedagogico(codigoTecnica, perfil);
        var traceId = TraceContext.atual()
                .filter(valor -> !valor.isBlank() && valor.length() <= 128)
                .orElseThrow(() -> new Falha(Motivo.INDISPONIVEL));
        var entrada = INSTRUCOES + json.writeValueAsString(new EntradaPedagogica(codigoTecnica, perfil, mestra));
        var resposta = chamarGateway(entrada);
        var blocos = lerBlocos(resposta);
        return new Resultado(
                texto(blocos, "teoria"), texto(blocos, "conceito"),
                texto(blocos, "pratica"), texto(blocos, "desafio"), resposta.modelo(), traceId);
    }

    private static void validarContextoPedagogico(String codigoTecnica, String perfil) {
        if (codigoTecnica == null || !TECNICA.matcher(codigoTecnica).matches()
                || perfil == null || !PERFIS.contains(perfil)) {
            throw new IllegalArgumentException("Técnica ou perfil de geração inválido");
        }
    }

    private ResultadoTexto chamarGateway(String entrada) {
        try {
            return gateway.gerarJson(new GeracaoJson(
                    tenantId, usuarioId, FERRAMENTA_ID, MODELO_ID, MODELO, entrada, maximoTokensSaida));
        } catch (FalhaProvedorIaException | ModeloCatalogoNaoEncontradoException | ModeloNaoAutorizadoException
                 | PoliticaVioladaException | DataAccessException exception) {
            throw new Falha(Motivo.INDISPONIVEL);
        }
    }

    private JsonNode lerBlocos(ResultadoTexto resposta) {
        if (!resposta.concluida()) {
            throw new Falha(Motivo.INDISPONIVEL);
        }
        if (resposta.modelo().length() > 200) {
            throw new Falha(Motivo.RESPOSTA_INVALIDA);
        }
        try {
            var blocos = leitorResposta.readTree(resposta.texto());
            if (!blocos.isObject() || blocos.size() != 4) {
                throw new Falha(Motivo.RESPOSTA_INVALIDA);
            }
            return blocos;
        } catch (JacksonException exception) {
            throw new Falha(Motivo.RESPOSTA_INVALIDA);
        }
    }

    private static String texto(JsonNode blocos, String campo) {
        var valor = blocos.path(campo);
        if (!valor.isString()) {
            throw new Falha(Motivo.RESPOSTA_INVALIDA);
        }
        return valor.stringValue();
    }

    private record EntradaPedagogica(String codigoTecnica, String perfil, LicaoMestra conteudoCurado) {}
}
