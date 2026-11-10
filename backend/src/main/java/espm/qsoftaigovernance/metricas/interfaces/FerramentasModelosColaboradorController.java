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
                       SUM(u.request_count) AS chamadas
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
                .query((rs, row) -> new UsoFerramentaModelo(rs.getString("ai_tool_id"),
                        rs.getString("tool_name"), rs.getString("model_id"), rs.getString("model_name"),
                        rs.getLong("chamadas")))
                .list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    public record UsoFerramentaModelo(String ferramentaId, String ferramentaNome, String modeloId,
                                       String modeloNome, long chamadas) { }
}
