package espm.qsoftaigovernance.dashboards.interfaces;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Grupo;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Inferencia;
import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.Maioria;
import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import java.math.BigDecimal;
import java.net.URI;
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

import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.MODEL_VERSION;
import static espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase.RELEASE_SCOPE;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/perfis-ia")
public class PerfisIaController {
    private final ConsultarPerfisIaUseCase perfis;
    private final Clock clock;

    public PerfisIaController(ConsultarPerfisIaUseCase perfis, Clock clock) {
        this.perfis = perfis;
        this.clock = clock;
    }

    @GetMapping("/me")
    public ResponseEntity<PessoalResposta> meuPerfil(@PathVariable String empresaId,
                                                      @RequestParam MultiValueMap<String, String> parametros) {
        var periodo = periodo(empresaId, parametros, clock);
        var consulta = perfis.consultarProprio(empresaId, periodo);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new PessoalResposta(
                empresaId, consulta.colaboradorId(), periodo, InferenciaResposta.de(consulta.resultado())));
    }

    @GetMapping("/distribuicao")
    public ResponseEntity<AgregadoResposta> distribuicao(@PathVariable String empresaId,
                                                         @RequestParam MultiValueMap<String, String> parametros) {
        var periodo = periodo(empresaId, parametros, clock);
        var consulta = perfis.consultarDistribuicao(empresaId, periodo);
        var grupos = consulta.distribuicao() == null ? null
                : consulta.distribuicao().stream().map(GrupoResposta::de).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new AgregadoResposta(
                empresaId, consulta.departamentoId(), periodo, grupos == null ? null : MODEL_VERSION,
                RELEASE_SCOPE, grupos, MaioriaResposta.de(consulta.maioria())));
    }

    static LocalDate periodo(String empresaId, MultiValueMap<String, String> parametros, Clock clock) {
        var limite = LocalDate.now(clock).withDayOfMonth(1);
        if (!FormatoIdentificador.valido(empresaId, 64)) throw consultaInvalida();
        if (parametros.isEmpty()) return limite.minusMonths(1);
        var valores = parametros.get("period");
        if (parametros.size() != 1 || valores == null || valores.size() != 1) throw consultaInvalida();
        return mesCompleto(valores.getFirst(), limite);
    }

    private static LocalDate mesCompleto(String valor, LocalDate limite) {
        if (!valor.matches("[0-9]{4}-(0[1-9]|1[0-2])-01")) throw consultaInvalida();
        var data = LocalDate.parse(valor);
        if (data.getYear() == 0 || !data.isBefore(limite)) throw consultaInvalida();
        return data;
    }

    private static ConsultaMetricasSegurancaInvalidaException consultaInvalida() {
        return new ConsultaMetricasSegurancaInvalidaException("Verifique período e filtros da consulta de métricas.");
    }

    @ExceptionHandler(ConsultaMetricasSegurancaInvalidaException.class)
    ProblemDetail parametrosInvalidos(ConsultaMetricasSegurancaInvalidaException exception) {
        return problema(HttpStatus.BAD_REQUEST, "CONSULTA_METRICAS_INVALIDA", exception.getMessage());
    }

    @ExceptionHandler(AcessoEmpresaNegadoException.class)
    ProblemDetail acessoNegado() {
        return problema(HttpStatus.FORBIDDEN, "ACESSO_NEGADO",
                "A consulta de métricas não é permitida para a identidade autenticada.");
    }

    static ProblemDetail problema(HttpStatus status, String codigo, String detalhe) {
        var resposta = ProblemDetail.forStatusAndDetail(status, detalhe);
        resposta.setType(URI.create("about:blank"));
        resposta.setProperty("codigo", codigo);
        return resposta;
    }

    private static String nome(String perfil) {
        return ConsultarPerfisIaUseCase.nomeDoPerfil(perfil);
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record PessoalResposta(String companyId, String employeeId, LocalDate period, InferenciaResposta resultado) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record InferenciaResposta(String modelVersion, String releaseScope, String profileStatus,
                                     String usageEvidenceBand, String profileId, String profileName,
                                     String profileInstrument,
                                     @JsonProperty("tokens_per_request_3m") BigDecimal tokensPerRequest3m,
                                     @JsonProperty("distinct_tools_3m") Integer distinctTools3m,
                                     @JsonProperty("success_rate_3m") BigDecimal successRate3m,
                                     @JsonProperty("active_days_3m") BigDecimal activeDays3m,
                                     // Cortes da empresa no período: a fronteira entre os dois lados de cada eixo.
                                     @JsonProperty("tokens_per_request_3m_boundary") BigDecimal tokensPerRequest3mBoundary,
                                     @JsonProperty("active_days_3m_boundary") BigDecimal activeDays3mBoundary) {
        static InferenciaResposta de(Inferencia resultado) {
            if (resultado == null) return null;
            var fronteiras = resultado.fronteiras();
            return new InferenciaResposta(MODEL_VERSION, RELEASE_SCOPE, resultado.profileStatus(),
                    resultado.usageEvidenceBand(), resultado.profileId(), nome(resultado.profileId()),
                    ConsultarPerfisIaUseCase.instrumentoDoPerfil(resultado.profileId()),
                    resultado.tokensPerRequest(), resultado.distinctTools(), resultado.successRate(),
                    resultado.activeDays(),
                    fronteiras == null ? null : fronteiras.tokensPerRequest(),
                    fronteiras == null ? null : fronteiras.activeDays());
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record AgregadoResposta(String companyId,
                                    @JsonInclude(JsonInclude.Include.NON_NULL) String departmentId,
                                    LocalDate period, String modelVersion, String releaseScope,
                                    List<GrupoResposta> distribution,
                                    @JsonInclude(JsonInclude.Include.NON_NULL) MaioriaResposta majority) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record MaioriaResposta(String status, String profileId, String profileName,
                                  BigDecimal profileShare, Long profileCount, Long eligibleCount,
                                  String ruleId, String action, String rationale) {
        static MaioriaResposta de(Maioria maioria) {
            if (maioria == null) return null;
            return new MaioriaResposta(maioria.estado(), maioria.profileId(), nome(maioria.profileId()),
                    maioria.profileShare(), maioria.profileCount(), maioria.eligibleCount(),
                    maioria.regraId(), maioria.acao(), maioria.justificativa());
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record GrupoResposta(String sampleDecision, String profileId, String profileName,
                                Long eligibleCount, Long profileCount, BigDecimal profileShare) {
        static GrupoResposta de(Grupo grupo) {
            return new GrupoResposta(grupo.sampleDecision(), grupo.profileId(), nome(grupo.profileId()),
                    grupo.eligibleCount(), grupo.profileCount(), grupo.profileShare());
        }
    }
}
