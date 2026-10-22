package espm.qsoftaigovernance.organizacao.interfaces;

import espm.qsoftaigovernance.organizacao.application.AdministrarDepartamentosUseCase;
import espm.qsoftaigovernance.identidade.infrastructure.security.EscopoAdministracaoOrganizacionalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Validated
@RequestMapping("/api/v1/admin/departamentos")
public class DepartamentosAdminController {

    private final AdministrarDepartamentosUseCase departamentos;
    private final EscopoAdministracaoOrganizacionalService escopo;

    public DepartamentosAdminController(AdministrarDepartamentosUseCase departamentos,
                                        EscopoAdministracaoOrganizacionalService escopo) {
        this.departamentos = departamentos;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarDepartamentosUseCase.Pagina> listar(
            @RequestParam(required = false) @Size(max = 150) String nome,
            @RequestParam(required = false) List<@Size(max = 64) String> empresa,
            @RequestParam(required = false) List<@Size(max = 64) String> gerente,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho,
            @RequestParam(defaultValue = "nome") String ordenarPor,
            @RequestParam(defaultValue = "true") boolean crescente
    ) {
        var empresas = escopo.empresaRestrita().map(List::of).orElseGet(() -> lista(empresa));
        var filtro = new AdministrarDepartamentosUseCase.Filtro(
                nome, empresas, lista(gerente), ativo, pagina, tamanho, ordenarPor, crescente
        );
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(departamentos.listar(filtro));
    }

    @GetMapping(value = "/catalogos", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarDepartamentosUseCase.Catalogos> catalogos(
            @RequestParam(required = false) List<@Size(max = 64) String> empresa
    ) {
        var catalogos = departamentos.catalogos();
        var empresas = escopo.empresaRestrita().map(List::of).orElseGet(() -> lista(empresa));
        if (!empresas.isEmpty()) {
            catalogos = new AdministrarDepartamentosUseCase.Catalogos(
                    catalogos.empresas().stream().filter(item -> empresas.contains(item.empresaId())).toList(),
                    catalogos.gerentes().stream().filter(item -> empresas.contains(item.empresaId())).toList()
            );
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalogos);
    }

    @GetMapping(value = "/{empresaId}/{departamentoId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarDepartamentosUseCase.Detalhe> consultar(
            @PathVariable String empresaId, @PathVariable String departamentoId
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(departamentos.consultar(empresaId, departamentoId));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarDepartamentosUseCase.DepartamentoResumo> cadastrar(
            @Valid @RequestBody SalvarDepartamentoRequest request
    ) {
        escopo.exigirEmpresa(request.empresaId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(departamentos.cadastrar(request.comando()));
    }

    @PutMapping(value = "/{empresaId}/{departamentoId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarDepartamentosUseCase.DepartamentoResumo> atualizar(
            @PathVariable String empresaId,
            @PathVariable String departamentoId,
            @Valid @RequestBody SalvarDepartamentoRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(departamentos.atualizar(empresaId, departamentoId, request.comando()));
    }

    @PatchMapping(value = "/{empresaId}/{departamentoId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> alterarStatus(
            @PathVariable String empresaId,
            @PathVariable String departamentoId,
            @RequestBody AlterarStatusRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        departamentos.alterarStatus(empresaId, departamentoId, request.ativo());
        return ResponseEntity.noContent().build();
    }

    private static <T> List<T> lista(List<T> valores) {
        return valores == null ? List.of() : List.copyOf(valores);
    }

    public record SalvarDepartamentoRequest(
            @NotBlank @Size(max = 64) String id,
            @NotBlank @Size(max = 64) String empresaId,
            @NotBlank @Size(max = 150) String nome,
            @Size(max = 64) String gerenteId,
            boolean ativo
    ) {
        AdministrarDepartamentosUseCase.SalvarDepartamento comando() {
            return new AdministrarDepartamentosUseCase.SalvarDepartamento(id, empresaId, nome, gerenteId, ativo);
        }
    }

    public record AlterarStatusRequest(boolean ativo) {
    }
}
