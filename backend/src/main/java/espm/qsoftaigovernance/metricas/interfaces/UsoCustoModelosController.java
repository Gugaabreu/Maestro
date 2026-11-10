package espm.qsoftaigovernance.metricas.interfaces;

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

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

/** Company level model call volume and invoice cost; invoices have no employee or department link. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/uso-custo-modelos")
public class UsoCustoModelosController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public UsoCustoModelosController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<ModeloUsoCusto>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim,
            @RequestParam(required = false) String ferramentaId) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(11).isBefore(fim)
                || ferramentaId != null && !FormatoIdentificador.valido(ferramentaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa, período ou filtro inválido.");
        }
        escopo.exigirConsultaMetricas(empresaId);
        var sql = """
                WITH chamadas AS (
                    SELECT ai_tool_id, model_id, SUM(request_count) AS total_chamadas
                    FROM ai_usage_logs
                    WHERE company_id = :empresa AND occurred_at >= :inicio AND occurred_at < :fim
                      %s
                    GROUP BY ai_tool_id, model_id
                ), faturas AS (
                    SELECT ai_tool_id, model_id, COUNT(*) AS registros,
                           COUNT(*) FILTER (WHERE currency = 'USD') AS registros_usd,
                           SUM(total_cost) FILTER (WHERE currency = 'USD') AS custo_usd
                    FROM ai_billing
                    WHERE company_id = :empresa AND billing_month >= :inicioMes AND billing_month < :fimMes
                      AND model_id IS NOT NULL
                      %s
                    GROUP BY ai_tool_id, model_id
                ), faturas_sem_modelo AS (
                    SELECT ai_tool_id, COUNT(*) AS registros_sem_modelo
                    FROM ai_billing
                    WHERE company_id = :empresa AND billing_month >= :inicioMes AND billing_month < :fimMes
                      AND model_id IS NULL
                      %s
                    GROUP BY ai_tool_id
                ), modelos AS (
                    SELECT ai_tool_id, model_id FROM chamadas
                    UNION
                    SELECT ai_tool_id, model_id FROM faturas
                )
                SELECT t.ai_tool_id, t.tool_name, m.model_id, m.model_name, COALESCE(c.total_chamadas, 0) AS total_chamadas,
                       CASE WHEN f.registros > 0 AND f.registros = f.registros_usd
                                  AND COALESCE(sm.registros_sem_modelo, 0) = 0
                            THEN f.custo_usd ELSE NULL END AS custo_usd,
                       COALESCE(f.registros, 0) AS registros_fatura,
                       COALESCE(sm.registros_sem_modelo, 0) AS registros_sem_modelo
                FROM modelos k
                JOIN ai_models m ON m.ai_tool_id = k.ai_tool_id AND m.model_id = k.model_id
                JOIN ai_tools t ON t.ai_tool_id = k.ai_tool_id
                LEFT JOIN chamadas c ON c.ai_tool_id = k.ai_tool_id AND c.model_id = k.model_id
                LEFT JOIN faturas f ON f.ai_tool_id = k.ai_tool_id AND f.model_id = k.model_id
                LEFT JOIN faturas_sem_modelo sm ON sm.ai_tool_id = k.ai_tool_id
                ORDER BY COALESCE(c.total_chamadas, 0) DESC, t.tool_name, m.model_name
                """.formatted(ferramentaId == null ? "" : "AND ai_tool_id = :ferramenta",
                        ferramentaId == null ? "" : "AND ai_tool_id = :ferramenta",
                        ferramentaId == null ? "" : "AND ai_tool_id = :ferramenta");
        var query = jdbc.sql(sql).param("empresa", empresaId).param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay())
                .param("inicioMes", inicio.atDay(1)).param("fimMes", fim.plusMonths(1).atDay(1));
        if (ferramentaId != null) query = query.param("ferramenta", ferramentaId);
        var result = query.query((rs, row) -> new ModeloUsoCusto(rs.getString("ai_tool_id"),
                rs.getString("tool_name"), rs.getString("model_id"), rs.getString("model_name"),
                rs.getLong("total_chamadas"), rs.getBigDecimal("custo_usd"),
                rs.getLong("registros_fatura"), rs.getLong("registros_sem_modelo"))).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    public record ModeloUsoCusto(String ferramentaId, String ferramentaNome, String modeloId, String modeloNome, long chamadas,
                                 BigDecimal custoFaturadoUsd, long registrosFaturamento, long registrosFaturamentoSemModelo) { }
}
