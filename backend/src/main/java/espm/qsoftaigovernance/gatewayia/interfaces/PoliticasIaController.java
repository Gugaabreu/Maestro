package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.PoliticaNaoEncontradaException;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase.*;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/politicas-ia")
public class PoliticasIaController {

    private final PoliticasIaUseCase politicas;
    private final EscopoEmpresaUseCase escopo;

    public PoliticasIaController(PoliticasIaUseCase politicas, EscopoEmpresaUseCase escopo) {
        this.politicas = politicas;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<Politica>> listar(@PathVariable String empresaId) {
        escopo.exigirAdministracaoPoliticas(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(politicas.listar(empresaId));
    }

    @GetMapping(value = "/{politicaId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Politica> consultar(@PathVariable String empresaId, @PathVariable String politicaId) {
        escopo.exigirAdministracaoPoliticas(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(politicas.consultar(empresaId, politicaId).orElseThrow(PoliticaNaoEncontradaException::new));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Politica> criar(@PathVariable String empresaId, @Valid @RequestBody PoliticaRequest request) {
        escopo.exigirAdministracaoPoliticas(empresaId);
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(politicas.criar(empresaId, request.entrada()));
    }

    @PutMapping(value = "/{politicaId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Politica> atualizar(@PathVariable String empresaId, @PathVariable String politicaId,
                                               @Valid @RequestBody PoliticaRequest request) {
        escopo.exigirAdministracaoPoliticas(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(politicas.atualizar(empresaId, politicaId, request.entrada()));
    }

    public record PoliticaRequest(
            @NotBlank @Size(max = 150) String nome,
            @NotNull TipoRegra tipoRegra,
            @Size(max = 64) String ferramentaId,
            @Size(max = 64) String modeloId,
            Integer maximoTokensSaida,
            BigDecimal maximoCustoEstimadoUsd,
            CategoriaRiscoPolitica categoriaRiscoBloqueada,
            @NotNull Instant inicioVigencia,
            Instant fimVigencia,
            @NotNull Status status
    ) {
        Entrada entrada() {
            return new Entrada(nome, tipoRegra, ferramentaId, modeloId, maximoTokensSaida,
                    maximoCustoEstimadoUsd, categoriaRiscoBloqueada, inicioVigencia, fimVigencia, status);
        }
    }
}
