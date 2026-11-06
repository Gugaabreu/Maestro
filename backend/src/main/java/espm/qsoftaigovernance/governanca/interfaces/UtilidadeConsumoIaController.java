package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.RegistrarUtilidadeConsumoIaUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@Validated
@RestController
@RequestMapping("/api/v1/consumos-ia")
public class UtilidadeConsumoIaController {
    private final RegistrarUtilidadeConsumoIaUseCase registrar;

    public UtilidadeConsumoIaController(RegistrarUtilidadeConsumoIaUseCase registrar) {
        this.registrar = registrar;
    }

    @PostMapping(value = "/{usageId}/utilidade", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AvaliacaoUtilidadeResponse> registrar(
            @PathVariable String usageId, @Valid @RequestBody AvaliacaoUtilidadeRequest request
    ) {
        var avaliacao = registrar.registrar(usageId, request.nota());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new AvaliacaoUtilidadeResponse(
                        avaliacao.usageId(), avaliacao.nota(), avaliacao.avaliadoEm()
                ));
    }

    public record AvaliacaoUtilidadeRequest(@NotNull @Min(1) @Max(5) Integer nota) { }

    public record AvaliacaoUtilidadeResponse(String usageId, int nota, LocalDateTime avaliadoEm) { }
}
