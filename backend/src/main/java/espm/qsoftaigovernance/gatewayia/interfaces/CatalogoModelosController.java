package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase;
import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase.ModeloAutorizado;
import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase.Status;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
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

import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/catalogo-modelos")
public class CatalogoModelosController {

    private final CatalogoModelosUseCase catalogo;
    private final EscopoEmpresaUseCase escopo;

    public CatalogoModelosController(CatalogoModelosUseCase catalogo, EscopoEmpresaUseCase escopo) {
        this.catalogo = catalogo;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<ModeloAutorizado>> listar(@PathVariable String empresaId) {
        escopo.exigirConsultaCatalogo(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalogo.listar(empresaId));
    }

    @GetMapping(value = "/{ferramentaId}/{modeloId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ModeloAutorizado> consultar(
            @PathVariable String empresaId, @PathVariable String ferramentaId, @PathVariable String modeloId) {
        escopo.exigirConsultaCatalogo(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(catalogo.consultar(empresaId, ferramentaId, modeloId)
                        .orElseThrow(ModeloCatalogoNaoEncontradoException::new));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ModeloAutorizado> cadastrar(
            @PathVariable String empresaId, @Valid @RequestBody CadastroRequest request) {
        escopo.exigirAdministracaoCatalogo(empresaId);
        var criado = catalogo.cadastrar(empresaId, request.ferramentaId(), request.modeloId(), request.status());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(criado);
    }

    @PutMapping(value = "/{ferramentaId}/{modeloId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ModeloAutorizado> atualizar(
            @PathVariable String empresaId, @PathVariable String ferramentaId, @PathVariable String modeloId,
            @Valid @RequestBody StatusRequest request) {
        escopo.exigirAdministracaoCatalogo(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(catalogo.atualizar(empresaId, ferramentaId, modeloId, request.status()));
    }

    public record CadastroRequest(
            @NotBlank @Size(max = 64) String ferramentaId,
            @NotBlank @Size(max = 64) String modeloId,
            @NotNull Status status) { }

    public record StatusRequest(@NotNull Status status) { }
}
