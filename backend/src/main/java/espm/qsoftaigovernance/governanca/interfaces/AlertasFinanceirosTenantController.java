package espm.qsoftaigovernance.governanca.interfaces;

import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOpsInvalidaException;
import espm.qsoftaigovernance.governanca.application.ConsultarAlertasFinOpsUseCase;
import espm.qsoftaigovernance.governanca.application.CorpoResolucaoAlertaInvalidoException;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.StatusAlertaFinOps;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashSet;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/finops/alertas")
public class AlertasFinanceirosTenantController {
    private final ConsultarAlertasFinOpsUseCase alertas;
    private final EscopoEmpresaUseCase escopo;

    public AlertasFinanceirosTenantController(ConsultarAlertasFinOpsUseCase alertas, EscopoEmpresaUseCase escopo) {
        this.alertas = alertas;
        this.escopo = escopo;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PaginaAlertasFinOps> listar(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String categorias,
            @RequestParam(required = false) String severidades,
            @RequestParam(required = false) String periodoInicio,
            @RequestParam(required = false) String periodoFim,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho
    ) {
        var consulta = new ConsultaAlertasFinOps(
                enumOpcional(status, StatusAlertaFinOps.class),
                lista(categorias, CategoriaAlertaFinOps.class, 3),
                lista(severidades, SeveridadeAlertaFinOps.class, 2),
                periodo(periodoInicio), periodo(periodoFim), pagina, tamanho
        );
        return semCache(alertas.listar(escopo.empresaAdministrada(), consulta));
    }

    @GetMapping(value = "/{alertaId}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AlertaFinOps> detalhar(@PathVariable String alertaId) {
        return semCache(alertas.detalhar(escopo.empresaAdministrada(), alertaId));
    }

    @PatchMapping(value = "/{alertaId}/resolucao", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<AlertaFinOps> resolver(
            @PathVariable String alertaId, HttpServletRequest request
    ) throws IOException {
        if (request.getInputStream().read() != -1) throw new CorpoResolucaoAlertaInvalidoException();
        return semCache(alertas.resolver(escopo.empresaAdministrada(), alertaId));
    }

    private static <T> ResponseEntity<T> semCache(T corpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(corpo);
    }

    private static YearMonth periodo(String valor) {
        if (valor == null) return null;
        try { return YearMonth.parse(valor); }
        catch (DateTimeParseException exception) { throw new ConsultaAlertasFinOpsInvalidaException(); }
    }

    private static <E extends Enum<E>> E enumOpcional(String valor, Class<E> tipo) {
        if (valor == null) return null;
        try { return Enum.valueOf(tipo, valor); }
        catch (IllegalArgumentException exception) { throw new ConsultaAlertasFinOpsInvalidaException(); }
    }

    private static <E extends Enum<E>> Set<E> lista(String valor, Class<E> tipo, int maximo) {
        if (valor == null) return Set.of();
        if (valor.isBlank()) throw new ConsultaAlertasFinOpsInvalidaException();
        var resultado = new LinkedHashSet<E>();
        for (var item : valor.split(",", -1)) {
            if (item.isBlank() || !resultado.add(enumOpcional(item, tipo))) {
                throw new ConsultaAlertasFinOpsInvalidaException();
            }
        }
        if (resultado.size() > maximo) throw new ConsultaAlertasFinOpsInvalidaException();
        return Set.copyOf(resultado);
    }
}
