package espm.qsoftaigovernance.dashboards.interfaces;

import com.fasterxml.jackson.annotation.JsonInclude;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Acao;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.EstadoMl;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Evidencia;
import espm.qsoftaigovernance.dashboards.application.ConsultarRecomendacoesIaUseCase.Origem;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp.Estado;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/recomendacoes-ia")
public class RecomendacoesIaController {
    private final ConsultarRecomendacoesIaUseCase recomendacoes;
    private final Clock clock;

    public RecomendacoesIaController(ConsultarRecomendacoesIaUseCase recomendacoes, Clock clock) {
        this.recomendacoes = recomendacoes;
        this.clock = clock;
    }

    @GetMapping("/me")
    public ResponseEntity<Resposta> meu(@PathVariable String empresaId,
                                       @RequestParam MultiValueMap<String, String> parametros) {
        return responder(empresaId, parametros, true);
    }

    @GetMapping("/agregadas")
    public ResponseEntity<Resposta> agregadas(@PathVariable String empresaId,
                                              @RequestParam MultiValueMap<String, String> parametros) {
        return responder(empresaId, parametros, false);
    }

    private ResponseEntity<Resposta> responder(String empresa, MultiValueMap<String, String> parametros, boolean pessoal) {
        var periodo = PerfisIaController.periodo(empresa, parametros, clock);
        var resultado = recomendacoes.consultar(empresa, periodo, pessoal);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Resposta(empresa, periodo,
                resultado.empregado(), resultado.departamento(), resultado.estadoMl(), resultado.estadoFinOps(),
                resultado.acoes().stream().map(AcaoResposta::de).toList()));
    }

    @ExceptionHandler(ConsultaMetricasSegurancaInvalidaException.class)
    ProblemDetail parametrosInvalidos(ConsultaMetricasSegurancaInvalidaException exception) {
        return PerfisIaController.problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA", exception.getMessage());
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return PerfisIaController.problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A consulta de métricas não é permitida para a identidade autenticada.");
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Resposta(String companyId, LocalDate period,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String employeeId,
                           @JsonInclude(JsonInclude.Include.NON_NULL) String departmentId,
                           EstadoMl estadoMl, @JsonInclude(JsonInclude.Include.NON_NULL) Estado estadoFinops,
                           List<AcaoResposta> acoes) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AcaoResposta(Origem origem, String regraId, String regraVersao, int prioridade,
                               String profileId, String modelVersion, String acao, String justificativa,
                               List<Evidencia> evidencias, String limitacao) {
        static AcaoResposta de(Acao item) {
            return new AcaoResposta(item.origem(), item.regraId(), item.regraVersao(), item.prioridade(), item.profileId(),
                    item.modelVersion(), item.acao(), item.justificativa(), item.evidencias(), item.limitacao());
        }
    }
}
