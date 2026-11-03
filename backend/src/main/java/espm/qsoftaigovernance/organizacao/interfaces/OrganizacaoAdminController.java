package espm.qsoftaigovernance.organizacao.interfaces;

import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.EscopoAdministracaoOrganizacionalUseCase;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Cargo;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Departamento;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase.Empresa;
import espm.qsoftaigovernance.organizacao.application.RecursoOrganizacionalNaoEncontradoException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.DeleteMapping;

import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas")
public class OrganizacaoAdminController {

    private final EstruturaOrganizacionalUseCase estrutura;
    private final EscopoAdministracaoOrganizacionalUseCase escopo;

    public OrganizacaoAdminController(EstruturaOrganizacionalUseCase estrutura, EscopoAdministracaoOrganizacionalUseCase escopo) {
        this.estrutura = estrutura;
        this.escopo = escopo;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Empresa> cadastrarEmpresa(@Valid @RequestBody EmpresaRequest request) {
        var empresa = estrutura.cadastrarEmpresa(request.paraEntrada());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(empresa);
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<Empresa>> listarEmpresas() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(estrutura.listarEmpresas());
    }

    @GetMapping(value = "/{empresaId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Empresa> consultarEmpresa(@PathVariable String empresaId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.consultarEmpresa(empresaId)
                        .orElseThrow(() -> new RecursoOrganizacionalNaoEncontradoException("Empresa")));
    }

    @PutMapping(value = "/{empresaId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Empresa> atualizarEmpresa(
            @PathVariable String empresaId, @Valid @RequestBody EmpresaUpdateRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.atualizarEmpresa(empresaId, request.paraAlteracao()));
    }

    @DeleteMapping(value = "/{empresaId}")
    public ResponseEntity<Void> excluirEmpresa(@PathVariable String empresaId) {
        estrutura.excluirEmpresa(empresaId);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @PostMapping(value = "/{empresaId}/departamentos", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Departamento> cadastrarDepartamento(
            @PathVariable String empresaId, @Valid @RequestBody RecursoNomeRequest request
    ) {
        var departamento = estrutura.cadastrarDepartamento(
                empresaId, new EstruturaOrganizacionalUseCase.DepartamentoEntrada(request.id(), request.nome())
        );
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(departamento);
    }

    @GetMapping(value = "/{empresaId}/departamentos/{departamentoId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Departamento> consultarDepartamento(
            @PathVariable String empresaId, @PathVariable String departamentoId
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.consultarDepartamento(empresaId, departamentoId)
                        .orElseThrow(() -> new RecursoOrganizacionalNaoEncontradoException("Departamento")));
    }

    @PutMapping(value = "/{empresaId}/departamentos/{departamentoId}",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Departamento> atualizarDepartamento(
            @PathVariable String empresaId,
            @PathVariable String departamentoId,
            @Valid @RequestBody NomeRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.atualizarDepartamento(
                        empresaId, departamentoId, new EstruturaOrganizacionalUseCase.NomeAlteracao(request.nome())
                ));
    }

    @PostMapping(value = "/{empresaId}/cargos", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Cargo> cadastrarCargo(
            @PathVariable String empresaId, @Valid @RequestBody RecursoNomeRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        var cargo = estrutura.cadastrarCargo(
                empresaId, new EstruturaOrganizacionalUseCase.CargoEntrada(request.id(), request.nome())
        );
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(cargo);
    }

    @GetMapping(value = "/{empresaId}/cargos/{cargoId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Cargo> consultarCargo(@PathVariable String empresaId, @PathVariable String cargoId) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.consultarCargo(empresaId, cargoId)
                        .orElseThrow(() -> new RecursoOrganizacionalNaoEncontradoException("Cargo")));
    }

    @PutMapping(value = "/{empresaId}/cargos/{cargoId}", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Cargo> atualizarCargo(
            @PathVariable String empresaId, @PathVariable String cargoId, @Valid @RequestBody NomeRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(estrutura.atualizarCargo(
                        empresaId, cargoId, new EstruturaOrganizacionalUseCase.NomeAlteracao(request.nome())
                ));
    }

    public record EmpresaRequest(
            @NotBlank @Size(max = 64) String id,
            @NotBlank @Size(max = 200) String nome,
            @NotBlank @Size(max = 150) String setor,
            @NotBlank @Size(max = 50) String porte,
            @NotNull @PositiveOrZero Integer quantidadeColaboradores
    ) {
        EstruturaOrganizacionalUseCase.EmpresaEntrada paraEntrada() {
            return new EstruturaOrganizacionalUseCase.EmpresaEntrada(
                    id, nome, setor, porte, quantidadeColaboradores
            );
        }
    }

    public record EmpresaUpdateRequest(
            @NotBlank @Size(max = 200) String nome,
            @NotBlank @Size(max = 150) String setor,
            @NotBlank @Size(max = 50) String porte,
            @NotNull @PositiveOrZero Integer quantidadeColaboradores
    ) {
        EstruturaOrganizacionalUseCase.EmpresaAlteracao paraAlteracao() {
            return new EstruturaOrganizacionalUseCase.EmpresaAlteracao(
                    nome, setor, porte, quantidadeColaboradores
            );
        }
    }

    public record RecursoNomeRequest(
            @NotBlank @Size(max = 64) String id,
            @NotBlank @Size(max = 150) String nome
    ) {
    }

    public record NomeRequest(@NotBlank @Size(max = 150) String nome) {
    }
}
