package espm.qsoftaigovernance.identidade.interfaces;

import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase;
import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase.GerenteDetalhe;
import espm.qsoftaigovernance.identidade.application.GerenciarGerenteUseCase.PaginaGerentes;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.organizacao.application.EscopoAdministracaoOrganizacionalUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/empresas/{empresaId}/gerentes")
public class GerenteAdminController {

    private final GerenciarGerenteUseCase gerentes;
    private final EscopoAdministracaoOrganizacionalUseCase escopo;

    public GerenteAdminController(
            GerenciarGerenteUseCase gerentes,
            EscopoAdministracaoOrganizacionalUseCase escopo
    ) {
        this.gerentes = gerentes;
        this.escopo = escopo;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GerenteDetalhe> promover(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @Valid @RequestBody PromoverGerenteRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        var gerente = gerentes.promover(
                empresaId, new GerenciarGerenteUseCase.PromoverGerente(request.funcionarioId(), request.principal())
        );
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(gerente);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PaginaGerentes> listar(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @RequestParam(required = false) @Size(min = 1, max = 64) String departamentoId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(gerentes.listar(empresaId, departamentoId, pagina, tamanho));
    }

    @GetMapping(value = "/{gerenteId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GerenteDetalhe> consultar(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @PathVariable @NotBlank @Size(max = 64) String gerenteId
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(gerentes.consultar(empresaId, gerenteId).orElseThrow(UsuarioNaoEncontradoException::new));
    }

    @PutMapping(value = "/{gerenteId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<GerenteDetalhe> atualizar(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @PathVariable @NotBlank @Size(max = 64) String gerenteId,
            @Valid @RequestBody AtualizarGerenteRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(gerentes.atualizar(
                empresaId, gerenteId,
                new GerenciarGerenteUseCase.AtualizarGerente(request.departamentoId(), request.principal())
        ));
    }

    @DeleteMapping("/{gerenteId}")
    public ResponseEntity<Void> despromover(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @PathVariable @NotBlank @Size(max = 64) String gerenteId
    ) {
        escopo.exigirEmpresa(empresaId);
        gerentes.despromover(empresaId, gerenteId);
        return ResponseEntity.noContent().build();
    }

    public record PromoverGerenteRequest(
            @NotBlank @Size(max = 64) String funcionarioId,
            @NotNull Boolean principal
    ) {
    }

    public record AtualizarGerenteRequest(
            @NotBlank @Size(max = 64) String departamentoId,
            @NotNull Boolean principal
    ) {
    }
}
