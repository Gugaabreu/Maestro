package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.RankingInvalidoException;
import espm.qsoftaigovernance.metricas.application.RankingMetricasUseCase;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/** Exposes only whether the authenticated collaborator is inside Top N. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/ranking/me/top-status")
public class StatusMeuRankingController {
    private final RankingMetricasUseCase ranking;
    private final EscopoEmpresaUseCase escopo;

    public StatusMeuRankingController(RankingMetricasUseCase ranking, EscopoEmpresaUseCase escopo) {
        this.ranking = ranking;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<StatusRanking> consultar(@PathVariable String empresaId,
            @RequestParam LocalDateTime inicio, @RequestParam LocalDateTime fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new RankingInvalidoException("Empresa ou período inválido.");
        }
        var identidade = escopo.exigirAvaliacaoUtilidade();
        if (!empresaId.equals(identidade.empresaId())) throw new RankingInvalidoException("Empresa inválida.");
        var dentroDoTop = ranking.colaboradorEstaNoTop(empresaId, identidade.colaboradorId(),
                new ConsultaRanking(inicio, fim, null));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new StatusRanking(dentroDoTop));
    }

    public record StatusRanking(boolean dentroDoTop) { }
}
