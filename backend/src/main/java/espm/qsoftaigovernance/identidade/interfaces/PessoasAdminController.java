package espm.qsoftaigovernance.identidade.interfaces;

import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase;
import espm.qsoftaigovernance.identidade.application.ConsultarPessoasAdminUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.infrastructure.security.EscopoAdministracaoOrganizacionalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@Validated
@RequestMapping("/api/v1/admin/pessoas")
public class PessoasAdminController {

    private final ConsultarPessoasAdminUseCase consultas;
    private final AdministrarUsuarioUseCase usuarios;
    private final EscopoAdministracaoOrganizacionalService escopo;

    public PessoasAdminController(
            ConsultarPessoasAdminUseCase consultas,
            AdministrarUsuarioUseCase usuarios,
            EscopoAdministracaoOrganizacionalService escopo
    ) {
        this.consultas = consultas;
        this.usuarios = usuarios;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ConsultarPessoasAdminUseCase.Pagina> listar(
            @RequestParam(required = false) @Size(max = 200) String nome,
            @RequestParam(required = false) List<@Size(max = 64) String> empresa,
            @RequestParam(required = false) List<PapelAcesso> perfil,
            @RequestParam(required = false) List<@Size(max = 64) String> departamento,
            @RequestParam(required = false) List<@Size(max = 64) String> cargo,
            @RequestParam(required = false) Boolean ativo,
            @RequestParam(defaultValue = "0") @Min(0) int pagina,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int tamanho,
            @RequestParam(defaultValue = "nome") String ordenarPor,
            @RequestParam(defaultValue = "true") boolean crescente
    ) {
        var empresas = escopo.empresaRestrita().map(List::of).orElseGet(() -> lista(empresa));
        var filtro = new ConsultarPessoasAdminUseCase.Filtro(
                nome, empresas, lista(perfil), lista(departamento), lista(cargo), ativo,
                pagina, tamanho, ordenarPor, crescente
        );
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(consultas.listar(filtro));
    }

    @GetMapping(value = "/catalogos", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ConsultarPessoasAdminUseCase.Catalogos> catalogos(
            @RequestParam(required = false) List<@Size(max = 64) String> empresa
    ) {
        var catalogos = consultas.catalogos();
        var empresas = escopo.empresaRestrita().map(List::of).orElseGet(() -> lista(empresa));
        if (!empresas.isEmpty()) {
            catalogos = new ConsultarPessoasAdminUseCase.Catalogos(
                    catalogos.empresas().stream().filter(item -> empresas.contains(item.empresaId())).toList(),
                    catalogos.departamentos().stream().filter(item -> empresas.contains(item.empresaId())).toList(),
                    catalogos.cargos().stream().filter(item -> empresas.contains(item.empresaId())).toList()
            );
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalogos);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AdministrarUsuarioUseCase.UsuarioDetalhe> cadastrar(
            @Valid @RequestBody SalvarPessoaRequest request
    ) {
        escopo.exigirEmpresa(request.empresaId());
        var comando = new AdministrarUsuarioUseCase.CadastrarUsuario(
                request.id(), request.empresaId(), request.departamentoId(), request.cargoId(),
                request.senioridade(), request.dataContratacao(), request.centroCusto(),
                request.nomeCompleto(), request.email(), request.senha(), request.perfil(), request.ativo()
        );
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(usuarios.cadastrar(comando));
    }

    @PutMapping(
            value = "/{empresaId}/{usuarioId}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<AdministrarUsuarioUseCase.UsuarioDetalhe> atualizar(
            @PathVariable String empresaId,
            @PathVariable String usuarioId,
            @Valid @RequestBody SalvarPessoaRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        var comando = new AdministrarUsuarioUseCase.AtualizarUsuario(
                request.departamentoId(), request.cargoId(), request.senioridade(),
                request.dataContratacao(), request.centroCusto(), request.nomeCompleto(),
                request.email(), request.senha(), request.perfil(), request.ativo()
        );
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(usuarios.atualizar(empresaId, usuarioId, comando));
    }

    @PatchMapping(value = "/{empresaId}/{usuarioId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> alterarStatus(
            @PathVariable String empresaId,
            @PathVariable String usuarioId,
            @Valid @RequestBody AlterarStatusRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        usuarios.alterarStatus(empresaId, usuarioId, request.ativo());
        return ResponseEntity.noContent().build();
    }

    @PatchMapping(value = "/{empresaId}/{usuarioId}/senha", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> redefinirSenha(
            @PathVariable String empresaId,
            @PathVariable String usuarioId,
            @Valid @RequestBody RedefinirSenhaRequest request
    ) {
        escopo.exigirEmpresa(empresaId);
        usuarios.redefinirSenha(empresaId, usuarioId, request.senha());
        return ResponseEntity.noContent().build();
    }

    private static <T> List<T> lista(List<T> valores) {
        return valores == null ? List.of() : List.copyOf(valores);
    }

    public record SalvarPessoaRequest(
            @NotBlank @Size(max = 64) String id,
            @NotBlank @Size(max = 64) String empresaId,
            @NotBlank @Size(max = 64) String departamentoId,
            @NotBlank @Size(max = 64) String cargoId,
            @NotBlank @Size(max = 50) String senioridade,
            @NotNull LocalDate dataContratacao,
            @Size(max = 100) String centroCusto,
            @NotBlank @Size(max = 200) String nomeCompleto,
            @NotBlank @Email @Size(max = 320) String email,
            @Size(min = 12, max = 72) String senha,
            @NotNull PapelAcesso perfil,
            boolean ativo
    ) {
    }

    public record AlterarStatusRequest(boolean ativo) {
    }

    public record RedefinirSenhaRequest(@NotBlank @Size(min = 12, max = 72) String senha) {
    }
}
