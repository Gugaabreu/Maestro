package espm.qsoftaigovernance.dashboards.interfaces;

import espm.qsoftaigovernance.dashboards.application.internal.ConfiguracaoRecorrencia;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/ranking/recurrence-settings")
public class ConfiguracaoRecorrenciaController {
    private final ConfiguracaoRecorrencia configuracao;

    public ConfiguracaoRecorrenciaController(ConfiguracaoRecorrencia configuracao) {
        this.configuracao = configuracao;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ConfiguracaoRecorrencia.Configuracao> consultar(@PathVariable String empresaId) {
        validarEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(configuracao.consultar(empresaId));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ConfiguracaoRecorrencia.Configuracao> salvar(@PathVariable String empresaId,
                                                                        @Valid @RequestBody Pedido pedido) {
        validarEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(configuracao.salvar(empresaId,
                pedido.minimoChamadas(), pedido.custoCriacaoSolucaoUsd(), pedido.reducaoEsperadaPercentual()));
    }

    private static void validarEmpresa(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) throw new IllegalArgumentException("Empresa inválida.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail configuracaoInvalida(IllegalArgumentException exception) {
        return PerfisIaController.problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA",
                "Verifique o limite e as premissas da configuração.");
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return PerfisIaController.problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A configuração não é permitida para a identidade autenticada.");
    }

    public record Pedido(@NotNull @Min(1) @Max(100_000) Integer minimoChamadas,
                         @DecimalMin("0.00") @DecimalMax("1000000.00") BigDecimal custoCriacaoSolucaoUsd,
                         @DecimalMin("0.01") @DecimalMax("100.00") BigDecimal reducaoEsperadaPercentual) {}
}
