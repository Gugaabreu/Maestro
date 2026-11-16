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
import java.math.BigDecimal;
import java.util.List;

/** Tool and model call totals for the authenticated employee's own usage. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/meu-uso/ferramentas-modelos")
public class FerramentasModelosColaboradorController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public FerramentasModelosColaboradorController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<UsoFerramentaModelo>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(5).isBefore(fim)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        }
        var contexto = escopo.exigirConsultaUsoPessoal(empresaId);
        if (contexto.funcionarioId() == null) throw new AcessoEmpresaNegadoException();
        var resultado = jdbc.sql("""
                SELECT t.ai_tool_id, t.tool_name, m.model_id, m.model_name,
                       SUM(u.request_count) AS chamadas,
                       SUM(CASE WHEN u.input_tokens IS NOT NULL AND u.output_tokens IS NOT NULL
                                THEN u.request_count ELSE 0 END) AS chamadas_com_tokens,
                       CASE WHEN COUNT(*) FILTER (WHERE u.input_tokens IS NULL OR u.output_tokens IS NULL) > 0
                            THEN NULL ELSE SUM(u.input_tokens + u.output_tokens) END AS tokens
                FROM ai_usage_logs u
                JOIN ai_tools t ON t.ai_tool_id = u.ai_tool_id
                JOIN ai_models m ON m.ai_tool_id = u.ai_tool_id AND m.model_id = u.model_id
                WHERE u.company_id = :empresa AND u.employee_id = :colaborador
                  AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                GROUP BY t.ai_tool_id, t.tool_name, m.model_id, m.model_name
                ORDER BY chamadas DESC, t.tool_name, m.model_name
                """)
                .param("empresa", empresaId)
                .param("colaborador", contexto.funcionarioId())
                .param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay())
                .query((rs, row) -> {
                    BigDecimal tokens = rs.getBigDecimal("tokens");
                    return new UsoFerramentaModelo(rs.getString("ai_tool_id"),
                            rs.getString("tool_name"), rs.getString("model_id"), rs.getString("model_name"),
                            rs.getLong("chamadas"), tokens == null ? null : tokens.longValueExact(),
                            rs.getLong("chamadas_com_tokens"));
                })
                .list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    public record UsoFerramentaModelo(String ferramentaId, String ferramentaNome, String modeloId,
                                       String modeloNome, long chamadas, Long tokens,
                                       long chamadasComTokens) { }
}
