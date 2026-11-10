package espm.qsoftaigovernance.dashboards.interfaces;

import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarDiagnosticoProcessoUseCase.Resultado;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("homologacao")
public class DiagnosticoProcessoController {
    private final ConsultarDiagnosticoProcessoUseCase diagnostico;

    public DiagnosticoProcessoController(ConsultarDiagnosticoProcessoUseCase diagnostico) {
        this.diagnostico = diagnostico;
    }

    @GetMapping("/api/v1/empresas/{empresaId}/processos/{processoId}/diagnostico")
    public ResponseEntity<Resultado> consultar(@PathVariable String empresaId, @PathVariable String processoId,
                                               @RequestParam MultiValueMap<String, String> parametros) {
        if (!FormatoIdentificador.valido(empresaId, 64) || !FormatoIdentificador.valido(processoId, 64)
                || !parametros.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(diagnostico.consultar(empresaId, processoId));
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return PerfisIaController.problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A consulta não é permitida para a identidade autenticada.");
    }
}
