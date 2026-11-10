package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Monthly call counts for the authenticated employee's own usage. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/meu-uso/chamadas-mensais")
public class ChamadasMensaisColaboradorController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public ChamadasMensaisColaboradorController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<MesChamadas>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(5).isBefore(fim)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        }
        var contexto = escopo.exigirConsultaUsoPessoal(empresaId);
        if (contexto.funcionarioId() == null) throw new AcessoEmpresaNegadoException();

        var inicioPeriodo = inicio.atDay(1).atStartOfDay();
        var fimPeriodo = fim.plusMonths(1).atDay(1).atStartOfDay();
        var porMes = jdbc.sql("""
                WITH usos AS (
                    SELECT CAST(EXTRACT(YEAR FROM occurred_at) AS INTEGER) AS ano,
                           CAST(EXTRACT(MONTH FROM occurred_at) AS INTEGER) AS mes,
                           request_count
                    FROM ai_usage_logs
                    WHERE company_id = :empresa AND employee_id = :colaborador
                      AND occurred_at >= :inicio AND occurred_at < :fim
                )
                SELECT ano, mes,
                       COALESCE(SUM(request_count), 0) AS chamadas
                FROM usos
                GROUP BY ano, mes
                ORDER BY ano, mes
                """)
                .param("empresa", empresaId)
                .param("colaborador", contexto.funcionarioId())
                .param("inicio", inicioPeriodo)
                .param("fim", fimPeriodo)
                .query((rs, row) -> Map.entry(YearMonth.of(rs.getInt("ano"), rs.getInt("mes")),
                        rs.getLong("chamadas")))
                .list();
        Map<YearMonth, Long> chamadasPorMes = new HashMap<>();
        porMes.forEach(entry -> chamadasPorMes.put(entry.getKey(), entry.getValue()));
        List<MesChamadas> resultado = new ArrayList<>();
        for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            resultado.add(new MesChamadas(mes.toString(), chamadasPorMes.getOrDefault(mes, 0L)));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    public record MesChamadas(String mes, long chamadas) { }
}
