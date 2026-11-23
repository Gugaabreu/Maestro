package espm.qsoftaigovernance.dashboards.interfaces;

import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia.Detalhe;
import espm.qsoftaigovernance.dashboards.application.internal.ConsultarOportunidadesRecorrencia.Lista;
import espm.qsoftaigovernance.dashboards.application.ConfiguracaoLimiarRecorrencia;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.YearMonth;

@RestController
@Validated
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

    @GetMapping("/configuracao")
    public ResponseEntity<ConfiguracaoResposta> configuracao(@PathVariable String empresaId) {
        validarEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ConfiguracaoResposta.de(consulta.configuracao(empresaId)));
    }

    @PutMapping("/configuracao")
    public ResponseEntity<ConfiguracaoResposta> configurar(@PathVariable String empresaId,
                                                            @Valid @RequestBody ConfiguracaoRequest request) {
        validarEmpresa(empresaId);
        var salva = consulta.configurar(empresaId, new ConfiguracaoLimiarRecorrencia(request.minimoChamadas(),
                request.custoCriacaoUsd(), request.reducaoEsperadaPercentual(), true));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ConfiguracaoResposta.de(salva));
    }

    @GetMapping("/simulacao")
    public ResponseEntity<?> simular(@PathVariable String empresaId, @RequestParam MultiValueMap<String, String> parametros) {
        validarEmpresa(empresaId);
        if (parametros.size() != 2 || parametros.get("period") == null || parametros.get("minimoChamadas") == null
                || parametros.get("period").size() != 1 || parametros.get("minimoChamadas").size() != 1) {
            throw consultaInvalida();
        }
        var periodo = parametros.getFirst("period");
        if (!periodo.matches("[0-9]{4}-(0[1-9]|1[0-2])-01") || periodo.startsWith("0000")) throw consultaInvalida();
        var mes = YearMonth.parse(periodo.substring(0, 7));
        try {
            var minimo = Integer.parseInt(parametros.getFirst("minimoChamadas"));
            if (minimo < 1 || minimo > 100000) throw consultaInvalida();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(consulta.simular(empresaId, mes, minimo));
        } catch (NumberFormatException exception) {
            throw consultaInvalida();
        }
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

    private static void validarEmpresa(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) throw consultaInvalida();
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

    public record ConfiguracaoRequest(@NotNull @Min(1) @Max(100000) Integer minimoChamadas,
                                      @NotNull @DecimalMin(value = "0.01") @DecimalMax(value = "1000000.00") BigDecimal custoCriacaoUsd,
                                      @NotNull @Min(1) @Max(99) Integer reducaoEsperadaPercentual) { }

    public record ConfiguracaoResposta(int minimoChamadas, BigDecimal custoCriacaoUsd,
                                       int reducaoEsperadaPercentual, String origem) {
        static ConfiguracaoResposta de(ConfiguracaoLimiarRecorrencia item) {
            return new ConfiguracaoResposta(item.minimoChamadas(), item.custoCriacaoUsd(),
                    item.reducaoEsperadaPercentual(), item.origem());
        }
    }
}
