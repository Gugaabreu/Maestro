package espm.qsoftaigovernance.aprendizado.interfaces;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.GerarLicoesUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;

@RestController
@RequestMapping("/api/v1/admin/aprendizado/geracao")
public class GeracaoLicoesController {
    private final GerarLicoesUseCase geracao;

    public GeracaoLicoesController(GerarLicoesUseCase geracao) {
        this.geracao = geracao;
    }

    @PostMapping
    ResponseEntity<GerarLicoesUseCase.Resultado> gerar(@RequestBody JsonNode corpo) {
        var pares = new ArrayList<GerarLicoesUseCase.Par>();
        for (var par : paresDoCorpo(corpo)) {
            pares.add(lerPar(par));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(geracao.gerar(pares));
    }

    private static JsonNode paresDoCorpo(JsonNode corpo) {
        if (!corpo.isObject() || corpo.size() != 1 || !corpo.path("pares").isArray()
                || corpo.path("pares").size() > 3) {
            throw new AprendizadoException(INVALIDO);
        }
        return corpo.get("pares");
    }

    private static GerarLicoesUseCase.Par lerPar(JsonNode par) {
        if (!par.isObject() || par.size() != 2 || !par.path("codigoTecnica").isString()
                || !par.path("perfil").isString()) {
            throw new AprendizadoException(INVALIDO);
        }
        return new GerarLicoesUseCase.Par(par.get("codigoTecnica").asString(), par.get("perfil").asString());
    }
}
