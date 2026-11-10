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

/** Estimates collaborator-level token spend from model catalog prices, not provider invoices. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/gastos-estimados-colaboradores")
public class GastoEstimadoColaboradoresController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public GastoEstimadoColaboradoresController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<GastoEstimadoColaborador>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim,
            @RequestParam(required = false) String departamentoId,
            @RequestParam(required = false) String ferramentaId) {
        validarConsulta(empresaId, inicio, fim, departamentoId, ferramentaId);
        escopo.exigirConsultaMetricas(empresaId);
        var sql = """
                WITH gastos AS (
                    SELECT u.employee_id,
                           SUM(u.request_count) AS chamadas,
                           SUM(u.input_tokens + u.output_tokens) AS tokens,
                           COUNT(*) FILTER (WHERE (u.input_tokens > 0 AND m.input_price_usd_per_1k_tokens IS NULL)
                                                OR (u.output_tokens > 0 AND m.output_price_usd_per_1k_tokens IS NULL)) AS registros_sem_preco,
                           SUM(CASE
                                 WHEN (u.input_tokens > 0 AND m.input_price_usd_per_1k_tokens IS NULL)
                                   OR (u.output_tokens > 0 AND m.output_price_usd_per_1k_tokens IS NULL) THEN 0
                                 ELSE (u.input_tokens * COALESCE(m.input_price_usd_per_1k_tokens, 0)
                                     + u.output_tokens * COALESCE(m.output_price_usd_per_1k_tokens, 0)) / 1000.0
                               END) AS custo_estimado_usd
                    FROM ai_usage_logs u
                    JOIN ai_models m ON m.ai_tool_id = u.ai_tool_id AND m.model_id = u.model_id
                    WHERE u.company_id = :empresa AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                      %s %s
                    GROUP BY u.employee_id
                )
                SELECT e.employee_id,
                       COALESCE(NULLIF(au.full_name, ''), e.employee_id) AS colaborador_nome,
                       g.chamadas, g.tokens,
                       CASE WHEN g.registros_sem_preco = 0 THEN g.custo_estimado_usd ELSE NULL END AS custo_estimado_usd,
                       g.registros_sem_preco
                FROM gastos g
                JOIN employees e ON e.company_id = :empresa AND e.employee_id = g.employee_id
                LEFT JOIN auth_users au ON au.company_id = e.company_id AND au.user_id = e.employee_id
                WHERE au.access_role IS NULL OR au.access_role IN ('COLLABORATOR', 'TENANT_USER')
                ORDER BY custo_estimado_usd DESC NULLS LAST, g.chamadas DESC, colaborador_nome
                LIMIT 500
                """.formatted(departamentoId == null ? "" : "AND u.department_id = :departamento",
                        ferramentaId == null ? "" : "AND u.ai_tool_id = :ferramenta");
        var query = jdbc.sql(sql).param("empresa", empresaId)
                .param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay());
        if (departamentoId != null) query = query.param("departamento", departamentoId);
        if (ferramentaId != null) query = query.param("ferramenta", ferramentaId);
        var result = query.query((rs, row) -> new GastoEstimadoColaborador(
                rs.getString("employee_id"), rs.getString("colaborador_nome"), rs.getLong("chamadas"),
                rs.getLong("tokens"), rs.getBigDecimal("custo_estimado_usd"), rs.getLong("registros_sem_preco"))).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    private static void validarConsulta(String empresaId, YearMonth inicio, YearMonth fim,
                                        String departamentoId, String ferramentaId) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(11).isBefore(fim)
                || departamentoId != null && !FormatoIdentificador.valido(departamentoId, 64)
                || ferramentaId != null && !FormatoIdentificador.valido(ferramentaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa, período ou filtro inválido.");
        }
    }

    public record GastoEstimadoColaborador(String colaboradorId, String colaboradorNome, long chamadas,
                                            long tokens, BigDecimal custoEstimadoUsd, long registrosSemPreco) { }
}
