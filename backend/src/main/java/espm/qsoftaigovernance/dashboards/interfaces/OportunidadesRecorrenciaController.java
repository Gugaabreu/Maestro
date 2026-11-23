package espm.qsoftaigovernance.dashboards.interfaces;

import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia.Detalhe;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia.Lista;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.math.BigDecimal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/oportunidades-recorrencia")
public class OportunidadesRecorrenciaController {

    private final ConsultarOportunidadesRecorrencia consulta;

    public OportunidadesRecorrenciaController(ConsultarOportunidadesRecorrencia consulta) {
        this.consulta = consulta;
    }

    @GetMapping
    public ResponseEntity<Lista> listar(@PathVariable String empresaId,
                                        @RequestParam MultiValueMap<String, String> parametros) {
        var mes = validarConsulta(empresaId, parametros);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(consulta.listar(empresaId, mes));
    }

    @PostMapping("/simulacao")
    public ResponseEntity<ConsultarOportunidadesRecorrencia.Simulacao> simular(@PathVariable String empresaId,
            @RequestParam MultiValueMap<String, String> parametros, @Valid @RequestBody PedidoSimulacao pedido) {
        var mes = validarConsulta(empresaId, parametros);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(consulta.simular(empresaId, mes, pedido.minimoChamadas(),
                        pedido.custoCriacaoSolucaoUsd(), pedido.reducaoEsperadaPercentual()));
    }

    @GetMapping("/{contextoId}")
    public ResponseEntity<?> detalhar(@PathVariable String empresaId, @PathVariable String contextoId,
                                       @RequestParam MultiValueMap<String, String> parametros) {
        if (!contextoId.matches("[a-f0-9]{64}")) {
            throw consultaInvalida();
        }
        var mes = validarConsulta(empresaId, parametros);
        return consulta.detalhar(empresaId, mes, contextoId)
                .<ResponseEntity<?>>map(this::detalhe)
                .orElseGet(this::naoEncontrado);
    }

    private ResponseEntity<Detalhe> detalhe(Detalhe resultado) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resultado);
    }

    private ResponseEntity<ProblemDetail> naoEncontrado() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore())
                .body(PerfisIaController.problema(HttpStatus.NOT_FOUND, "RECURSO_NAO_ENCONTRADO",
                        "Recurso não encontrado."));
    }

    private static YearMonth validarConsulta(String empresaId, MultiValueMap<String, String> parametros) {
        if (!FormatoIdentificador.valido(empresaId, 64)) {
            throw consultaInvalida();
        }
        if (parametros.isEmpty()) {
            return null;
        }
        var valores = parametros.get("period");
        if (parametros.size() != 1 || valores == null || valores.size() != 1) {
            throw consultaInvalida();
        }
        var valor = valores.getFirst();
        if (!valor.matches("[0-9]{4}-(0[1-9]|1[0-2])-01") || valor.startsWith("0000")) {
            throw consultaInvalida();
        }
        return YearMonth.parse(valor.substring(0, 7));
    }

    private static ConsultaMetricasSegurancaInvalidaException consultaInvalida() {
        return new ConsultaMetricasSegurancaInvalidaException("Verifique período e filtros da consulta de métricas.");
    }

    @ExceptionHandler(ConsultaMetricasSegurancaInvalidaException.class)
    ProblemDetail consultaInvalida(ConsultaMetricasSegurancaInvalidaException exception) {
        return PerfisIaController.problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA", exception.getMessage());
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return PerfisIaController.problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A consulta não é permitida para a identidade autenticada.");
    }

    @ExceptionHandler(ConsultarOportunidadesRecorrencia.Indisponivel.class)
    ProblemDetail indisponivel() {
        return PerfisIaController.problema(HttpStatus.SERVICE_UNAVAILABLE, "ERRO_INTERNO",
                "Não foi possível concluir a operação.");
    }

    public record PedidoSimulacao(@NotNull @Min(1) @Max(100_000) Integer minimoChamadas,
                                  @jakarta.validation.constraints.DecimalMin("0.00") BigDecimal custoCriacaoSolucaoUsd,
                                  @jakarta.validation.constraints.DecimalMin("0.01")
                                  @jakarta.validation.constraints.DecimalMax("100.00") BigDecimal reducaoEsperadaPercentual) {}
}
