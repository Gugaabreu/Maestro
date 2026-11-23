package espm.qsoftaigovernance.aprendizado.interfaces;

import espm.qsoftaigovernance.aprendizado.application.AprendizadoException;
import espm.qsoftaigovernance.aprendizado.application.ConsultarCatalogoEficaciaUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import static espm.qsoftaigovernance.aprendizado.application.AprendizadoException.Tipo.INVALIDO;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/aprendizado/catalogo-eficacia")
public class CatalogoEficaciaController {
    private final ConsultarCatalogoEficaciaUseCase catalogo;

    public CatalogoEficaciaController(ConsultarCatalogoEficaciaUseCase catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    ResponseEntity<ConsultarCatalogoEficaciaUseCase.Catalogo> consultar(
            @PathVariable String empresaId, @RequestParam MultiValueMap<String, String> filtros
    ) {
        var inicios = filtros.get("inicio");
        var fins = filtros.get("fim");
        if (filtros.size() != 2 || inicios == null || fins == null || inicios.size() != 1 || fins.size() != 1) {
            throw new AprendizadoException(INVALIDO);
        }
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(catalogo.consultar(empresaId, LocalDate.parse(inicios.getFirst()), LocalDate.parse(fins.getFirst())));
        } catch (DateTimeParseException erro) {
            throw new AprendizadoException(INVALIDO);
        }
    }
}
