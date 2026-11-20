package espm.qsoftaigovernance.aprendizado.interfaces;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.AprendizadoUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.UUID;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/aprendizado/ofertas")
public class AprendizadoController {
    private final AprendizadoUseCase aprendizado;

    public AprendizadoController(AprendizadoUseCase aprendizado) {
        this.aprendizado = aprendizado;
    }

    @GetMapping
    ResponseEntity<AprendizadoUseCase.Painel> consultar(
            @PathVariable String empresaId, @RequestParam MultiValueMap<String, String> filtros
    ) {
        if (!filtros.isEmpty() && !(filtros.size() == 1 && List.of("PAINEL_COLABORADOR").equals(filtros.get("tela")))) {
            throw new AprendizadoException(INVALIDO);
        }
        return resposta(aprendizado.consultar(empresaId));
    }

    @PostMapping("/contextuais")
    ResponseEntity<AprendizadoUseCase.Painel> contexto(
            @PathVariable String empresaId, @AuthenticationPrincipal Jwt token, @RequestBody JsonNode corpo
    ) {
        return resposta(aprendizado.efetivarContexto(empresaId, token.getSubject(), texto(corpo, "tela")));
    }

    @PostMapping("/pedidos")
    ResponseEntity<AprendizadoUseCase.Resumo> pedir(@PathVariable String empresaId, @RequestBody JsonNode corpo) {
        return resposta(aprendizado.pedir(empresaId, texto(corpo, "codigoTecnica")));
    }

    @GetMapping("/{ofertaId}")
    ResponseEntity<AprendizadoUseCase.Detalhe> detalhar(@PathVariable String empresaId, @PathVariable UUID ofertaId) {
        return resposta(aprendizado.detalhar(empresaId, ofertaId));
    }

    @PostMapping("/{ofertaId}/passos/{passo}")
    ResponseEntity<Void> passo(@PathVariable String empresaId, @PathVariable UUID ofertaId, @PathVariable String passo) {
        aprendizado.registrarPasso(empresaId, ofertaId, passo);
        return semConteudo();
    }

    @PostMapping("/{ofertaId}/dispensa")
    ResponseEntity<Void> dispensar(@PathVariable String empresaId, @PathVariable UUID ofertaId) {
        aprendizado.dispensar(empresaId, ofertaId);
        return semConteudo();
    }

    @PostMapping("/{ofertaId}/desafio")
    ResponseEntity<AprendizadoUseCase.Avaliacao> avaliar(
            @PathVariable String empresaId, @PathVariable UUID ofertaId, @RequestBody JsonNode corpo,
            @RequestHeader(value = "Idempotency-Key", required = false) String chave
    ) {
        return resposta(aprendizado.avaliar(empresaId, ofertaId, chave, texto(corpo, "texto")));
    }

    @PostMapping("/{ofertaId}/utilidade")
    ResponseEntity<Void> utilidade(@PathVariable String empresaId, @PathVariable UUID ofertaId,
                                   @RequestBody JsonNode corpo) {
        var nota = campoUnico(corpo, "nota");
        if (!nota.isIntegralNumber() || !nota.canConvertToInt()) {
            throw new AprendizadoException(INVALIDO);
        }
        aprendizado.registrarUtilidade(empresaId, ofertaId, nota.asInt());
        return semConteudo();
    }

    private static String texto(JsonNode corpo, String nome) {
        var campo = campoUnico(corpo, nome);
        if (!campo.isString()) {
            throw new AprendizadoException(INVALIDO);
        }
        return campo.asString();
    }

    private static JsonNode campoUnico(JsonNode corpo, String nome) {
        if (!corpo.isObject() || corpo.size() != 1 || !corpo.hasNonNull(nome)) {
            throw new AprendizadoException(INVALIDO);
        }
        return corpo.get(nome);
    }

    private static <T> ResponseEntity<T> resposta(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }

    private static ResponseEntity<Void> semConteudo() {
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
