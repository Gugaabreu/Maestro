package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AuditarConsultaPrivilegiadaUseCase;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasMvpUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasMvp;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/** Adaptador HTTP dos indicadores já calculados pelo módulo de métricas. */
@Validated
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/metricas")
public class MetricasController {

    private final ConsultarMetricasMvpUseCase metricas;
    private final EscopoEmpresaUseCase escopo;
    private final AuditarConsultaPrivilegiadaUseCase auditoria;
    private final Clock clock;

    public MetricasController(
            ConsultarMetricasMvpUseCase metricas,
            EscopoEmpresaUseCase escopo,
            AuditarConsultaPrivilegiadaUseCase auditoria,
            Clock clock
    ) {
        this.metricas = metricas;
        this.escopo = escopo;
        this.auditoria = auditoria;
        this.clock = clock;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RespostaMetricas> consultar(
            @PathVariable @NotBlank @Size(max = 64) String empresaId,
            @RequestParam(required = false) LocalDateTime inicio,
            @RequestParam(required = false) LocalDateTime fim,
            @RequestParam(required = false) @Size(max = 64) String ferramentaId,
            @RequestParam(required = false) @Size(max = 64) String departamentoId
    ) {
        validarEmpresaId(empresaId);
        validarFiltroOpcional(ferramentaId, "ferramenta");
        validarFiltroOpcional(departamentoId, "departamento");
        var periodo = Periodo.resolver(inicio, fim, clock);
        var contexto = escopo.exigirConsultaMetricas(empresaId, departamentoId);
        var resultado = metricas.consultar(empresaId,
                new ConsultaMetricasSeguranca(
                        periodo.inicio(), periodo.fim(), ferramentaId,
                        contexto.departamentoId(), contexto.funcionarioId()
                ));
        auditarConsultaPrivilegiada(contexto, empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RespostaMetricas.de(resultado));
    }

    private static void validarEmpresaId(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Identificador de empresa invalido.");
        }
    }

    private static void validarFiltroOpcional(String valor, String nome) {
        if (valor != null && !FormatoIdentificador.valido(valor, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException(
                    "Identificador de " + nome + " invalido."
            );
        }
    }

    private void auditarConsultaPrivilegiada(EscopoEmpresaUseCase.ContextoMetricas contexto, String empresaId) {
        if (contexto.usuarioIdAuditoria() != null) {
            auditoria.registrarPermitido(
                    contexto.usuarioIdAuditoria(), null, empresaId, "metrics-platform-admin-scope"
            );
        }
    }

    private record Periodo(LocalDateTime inicio, LocalDateTime fim) {
        static Periodo resolver(LocalDateTime inicio, LocalDateTime fim, Clock clock) {
            if (inicio == null && fim == null) {
                var ultimoMesCompleto = YearMonth.from(LocalDate.now(clock)).minusMonths(1);
                return new Periodo(ultimoMesCompleto.atDay(1).atStartOfDay(),
                        ultimoMesCompleto.plusMonths(1).atDay(1).atStartOfDay());
            }
            if (inicio == null || fim == null || !inicio.isBefore(fim)) {
                throw new ConsultaMetricasSegurancaInvalidaException(
                        "Informe início e fim juntos, com início anterior ao fim."
                );
            }
            return new Periodo(inicio, fim);
        }
    }

    public record RespostaMetricas(
            String formulaVersion, PeriodoResposta periodo, List<MetricaResposta> metricas
    ) {
        static RespostaMetricas de(ResultadoMetricasMvp resultado) {
            return new RespostaMetricas(resultado.formulaVersion(),
                    new PeriodoResposta(resultado.inicioInclusivo(), resultado.fimExclusivo()),
                    resultado.metricas().stream().map(MetricaResposta::de).toList());
        }
    }

    public record PeriodoResposta(LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) { }

    public record MetricaResposta(
            String metricId, BigDecimal valor, String unidade, String status,
            CoberturaResposta cobertura
    ) {
        static MetricaResposta de(ResultadoMetricasMvp.Metrica metrica) {
            return new MetricaResposta(metrica.metricId(), metrica.valor(), metrica.unidade(),
                    metrica.estado().name(), CoberturaResposta.de(metrica.cobertura()));
        }
    }

    public record CoberturaResposta(
            long total, long comDadosObrigatorios, BigDecimal percentual, boolean completa, String observacao
    ) {
        static CoberturaResposta de(ResultadoMetricasMvp.Cobertura cobertura) {
            return new CoberturaResposta(cobertura.total(), cobertura.comDadosObrigatorios(), cobertura.percentual(),
                    cobertura.completa(), cobertura.observacao());
        }
    }
}
