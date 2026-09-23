package espm.qsoftaigovernance.gatewayia.interfaces;

import espm.qsoftaigovernance.gatewayia.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase.*;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/alertas-finops")
public class AlertasFinOpsController {
    private final AlertasFinOpsUseCase alertas;
    private final EscopoEmpresaUseCase escopo;

    public AlertasFinOpsController(AlertasFinOpsUseCase alertas, EscopoEmpresaUseCase escopo) {
        this.alertas = alertas;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Pagina> listar(
            @PathVariable String empresaId,
            @RequestParam(required = false) Instant inicio,
            @RequestParam(required = false) Instant fim,
            @RequestParam(required = false) Categoria categoria,
            @RequestParam(required = false) Severidade severidade,
            @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var acesso = escopo.exigirAcessoAlertas(empresaId);
        return semCache(alertas.listar(empresaId, acesso.departamentoId(),
                new Filtro(inicio, fim, categoria, severidade, status, page, size)));
    }

    @GetMapping(value = "/{alertaId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Alerta> consultar(@PathVariable String empresaId, @PathVariable UUID alertaId) {
        var acesso = escopo.exigirAcessoAlertas(empresaId);
        return semCache(alertas.consultar(empresaId, acesso.departamentoId(), alertaId)
                .orElseThrow(AlertaFinOpsNaoEncontradoException::new));
    }

    @PutMapping(value = "/{alertaId}/resolucao", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Alerta> alterarEstado(@PathVariable String empresaId, @PathVariable UUID alertaId,
                                                 @Valid @RequestBody ResolucaoRequest request) {
        var acesso = escopo.exigirAcessoAlertas(empresaId);
        return semCache(alertas.alterarEstado(empresaId, acesso.departamentoId(), alertaId,
                acesso.usuarioId(), new AlteracaoEstado(request.status(), request.observacao())));
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }

    public record ResolucaoRequest(@NotNull Status status, @Size(max = 500) String observacao) { }
}
