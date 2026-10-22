package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoRanking;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

@Validated
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/ranking")
public class RankingMetricasController {
    private final RankingMetricasUseCase ranking;
    private final Clock clock;

    public RankingMetricasController(RankingMetricasUseCase ranking, Clock clock) {
        this.ranking = ranking;
        this.clock = clock;
    }

    @GetMapping(value = "/pesos", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PesosResposta> consultarPesos(@PathVariable @Size(max = 64) String empresaId) {
        validarEmpresa(empresaId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(PesosResposta.de(ranking.consultarPesos(empresaId)));
    }

    @PutMapping(value = "/pesos", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<PesosResposta> salvarPesos(
            @PathVariable @Size(max = 64) String empresaId, @Valid @RequestBody PesosRequest request
    ) {
        validarEmpresa(empresaId);
        var pesos = ranking.salvarPesos(empresaId, new PesosRanking(request.met03(), request.met04(), request.met09(), true));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(PesosResposta.de(pesos));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<RankingResposta> consultarRanking(
            @PathVariable @Size(max = 64) String empresaId,
            @RequestParam(required = false) LocalDateTime inicio,
            @RequestParam(required = false) LocalDateTime fim,
            @RequestParam(required = false) @Size(max = 64) String departamentoId
    ) {
        validarEmpresa(empresaId);
        validarDepartamento(departamentoId);
        var periodo = resolverPeriodo(inicio, fim);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RankingResposta.de(
                ranking.consultarRanking(empresaId, new ConsultaRanking(periodo.inicio(), periodo.fim(), departamentoId))
        ));
    }

    private static void validarEmpresa(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) throw new RankingInvalidoException("Identificador de empresa inválido.");
    }

    private static void validarDepartamento(String departamentoId) {
        if (departamentoId != null && !FormatoIdentificador.valido(departamentoId, 64)) {
            throw new RankingInvalidoException("Identificador de departamento inválido.");
        }
    }

    private Periodo resolverPeriodo(LocalDateTime inicio, LocalDateTime fim) {
        if (inicio == null && fim == null) {
            var ultimoMes = YearMonth.from(LocalDate.now(clock)).minusMonths(1);
            return new Periodo(ultimoMes.atDay(1).atStartOfDay(), ultimoMes.plusMonths(1).atDay(1).atStartOfDay());
        }
        if (inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new RankingInvalidoException("Informe início e fim juntos, com início anterior ao fim.");
        }
        return new Periodo(inicio, fim);
    }

    public record PesosRequest(@NotNull @Min(1) @Max(5) Integer met03,
                               @NotNull @Min(1) @Max(5) Integer met04,
                               @NotNull @Min(1) @Max(5) Integer met09) { }

    public record PesosResposta(int met03, int met04, int met09, boolean configurado) {
        static PesosResposta de(PesosRanking pesos) { return new PesosResposta(pesos.met03(), pesos.met04(), pesos.met09(), pesos.configurado()); }
    }

    public record RankingResposta(String formulaVersion, PeriodoResposta periodo, PesosResposta pesos,
                                  List<MetricaUsadaResposta> metricas, int quantidadePosicoes,
                                  List<ColaboradorResposta> colaboradores) {
        static RankingResposta de(ResultadoRanking resultado) {
            return new RankingResposta(resultado.formulaVersion(), new PeriodoResposta(resultado.inicioInclusivo(), resultado.fimExclusivo()),
                    PesosResposta.de(resultado.pesos()), List.of(
                    new MetricaUsadaResposta("MET-03", "TOKENS_POR_CHAMADA", "MENOR_MELHOR"),
                    new MetricaUsadaResposta("MET-04", "PERCENTUAL", "MAIOR_MELHOR"),
                    new MetricaUsadaResposta("MET-09", "PERCENTUAL", "MENOR_MELHOR")
            ), resultado.quantidadePosicoes(), resultado.colaboradores().stream().map(ColaboradorResposta::de).toList());
        }
    }

    public record PeriodoResposta(LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) { }
    public record MetricaUsadaResposta(String metricId, String unidade, String direcao) { }
    public record ColaboradorResposta(String funcionarioId, String nome, Integer posicao, boolean dentroDoTop,
                                      BigDecimal pontuacaoFinal, String estadoDados, List<String> metricasInconclusivas) {
        static ColaboradorResposta de(ResultadoRanking.Colaborador item) {
            return new ColaboradorResposta(item.funcionarioId(), item.nome(), item.posicao(), item.dentroDoTop(),
                    item.pontuacaoFinal(), item.estadoDados().name(), item.metricasInconclusivas());
        }
    }

    private record Periodo(LocalDateTime inicio, LocalDateTime fim) { }
}
