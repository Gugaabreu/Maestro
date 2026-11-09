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
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Adoção por departamento com o denominador atual da MET-02. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/adocao-departamentos")
public class AdocaoDepartamentosController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public AdocaoDepartamentosController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<DepartamentoAdocao>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim,
            @RequestParam(required = false) String departamentoId,
            @RequestParam(required = false) String ferramentaId) {
        validarConsulta(empresaId, inicio, fim, departamentoId, ferramentaId);
        escopo.exigirConsultaMetricas(empresaId, departamentoId);
        var sql = """
                SELECT d.department_id, d.department_name,
                       COUNT(e.employee_id) AS ativos,
                       COALESCE(SUM(CASE WHEN EXISTS (
                           SELECT 1 FROM ai_usage_logs u
                           WHERE u.company_id = e.company_id AND u.employee_id = e.employee_id
                             AND u.department_id = d.department_id AND u.request_count > 0
                             AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                             %s
                       ) THEN 1 ELSE 0 END), 0) AS com_uso
                FROM departments d
                LEFT JOIN employees e ON e.company_id = d.company_id
                    AND e.department_id = d.department_id AND e.active = TRUE
                WHERE d.company_id = :empresa AND d.active = TRUE
                  %s
                GROUP BY d.department_id, d.department_name
                ORDER BY d.department_name
                """.formatted(ferramentaId == null ? "" : "AND u.ai_tool_id = :ferramenta",
                departamentoId == null ? "" : "AND d.department_id = :departamento");
        var query = jdbc.sql(sql).param("empresa", empresaId)
                .param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay());
        if (ferramentaId != null) query = query.param("ferramenta", ferramentaId);
        if (departamentoId != null) query = query.param("departamento", departamentoId);
        var items = query.query((rs, row) -> {
            var ativos = rs.getLong("ativos");
            var comUso = rs.getLong("com_uso");
            var percentual = ativos == 0 ? null : BigDecimal.valueOf(comUso * 100)
                    .divide(BigDecimal.valueOf(ativos), 2, RoundingMode.HALF_UP);
            return new DepartamentoAdocao(rs.getString("department_id"), rs.getString("department_name"),
                    ativos, comUso, percentual);
        }).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(items);
    }

    private static void validarConsulta(String empresaId, YearMonth inicio, YearMonth fim,
                                        String departamentoId, String ferramentaId) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim)
                || inicio.plusMonths(11).isBefore(fim)
                || departamentoId != null && !FormatoIdentificador.valido(departamentoId, 64)
                || ferramentaId != null && !FormatoIdentificador.valido(ferramentaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa, período ou filtro inválido.");
        }
    }

    public record DepartamentoAdocao(String departamentoId, String departamentoNome,
                                    long colaboradoresAtivos, long colaboradoresComUso,
                                    BigDecimal percentual) { }

    @GetMapping("/historico")
    public ResponseEntity<HistoricoAdocao> historico(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim,
            @RequestParam int meses,
            @RequestParam(required = false) String departamentoId,
            @RequestParam(required = false) String ferramentaId) {
        if (!FormatoIdentificador.valido(empresaId, 64) || meses != 3 && meses != 6
                || departamentoId != null && !FormatoIdentificador.valido(departamentoId, 64)
                || ferramentaId != null && !FormatoIdentificador.valido(ferramentaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa, período ou filtro inválido.");
        }
        escopo.exigirConsultaMetricas(empresaId, departamentoId);
        var inicioAtual = fim.minusMonths(meses - 1).atDay(1).atStartOfDay();
        var fimAtual = fim.plusMonths(1).atDay(1).atStartOfDay();
        var inicioAnterior = inicioAtual.minusMonths(meses);
        var inicioRastreamento = jdbc.sql("SELECT started_at FROM employee_membership_tracking WHERE tracking_id = 1")
                .query(LocalDateTime.class).single();
        if (inicioRastreamento.isAfter(inicioAnterior)) {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                    new HistoricoAdocao(false, inicioRastreamento, inicioAnterior, inicioAtual, fimAtual, List.of()));
        }
        var anteriores = consultarHistoricoPeriodo(empresaId, inicioAnterior, inicioAtual,
                departamentoId, ferramentaId).stream()
                .collect(Collectors.toMap(DepartamentoAdocao::departamentoId, Function.identity()));
        var atuais = consultarHistoricoPeriodo(empresaId, inicioAtual, fimAtual,
                departamentoId, ferramentaId);
        var comparacao = atuais.stream().map(atual -> new ComparacaoDepartamento(atual.departamentoId(),
                atual.departamentoNome(), anteriores.get(atual.departamentoId()) == null ? null
                : anteriores.get(atual.departamentoId()).percentual(), atual.percentual(),
                anteriores.get(atual.departamentoId()) == null ? 0
                : anteriores.get(atual.departamentoId()).colaboradoresAtivos(), atual.colaboradoresAtivos())).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                new HistoricoAdocao(true, inicioRastreamento, inicioAnterior, inicioAtual, fimAtual, comparacao));
    }

    private List<DepartamentoAdocao> consultarHistoricoPeriodo(String empresaId, LocalDateTime inicio,
            LocalDateTime fim, String departamentoId, String ferramentaId) {
        var sql = """
                SELECT d.department_id, d.department_name, COUNT(h.employee_id) AS ativos,
                       COALESCE(SUM(CASE WHEN EXISTS (
                           SELECT 1 FROM ai_usage_logs u
                           WHERE u.company_id = h.company_id AND u.employee_id = h.employee_id
                             AND u.department_id = d.department_id AND u.request_count > 0
                             AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                             %s
                       ) THEN 1 ELSE 0 END), 0) AS com_uso
                FROM departments d
                LEFT JOIN employee_membership_history h ON h.company_id = d.company_id
                  AND h.department_id = d.department_id AND h.active = TRUE
                  AND h.valid_from < :fim AND (h.valid_to IS NULL OR h.valid_to >= :fim)
                WHERE d.company_id = :empresa %s
                GROUP BY d.department_id, d.department_name ORDER BY d.department_name
                """.formatted(ferramentaId == null ? "" : "AND u.ai_tool_id = :ferramenta",
                departamentoId == null ? "" : "AND d.department_id = :departamento");
        var query = jdbc.sql(sql).param("empresa", empresaId).param("inicio", inicio).param("fim", fim);
        if (ferramentaId != null) query = query.param("ferramenta", ferramentaId);
        if (departamentoId != null) query = query.param("departamento", departamentoId);
        return query.query((rs, row) -> {
            var ativos = rs.getLong("ativos");
            var comUso = rs.getLong("com_uso");
            return new DepartamentoAdocao(rs.getString("department_id"), rs.getString("department_name"),
                    ativos, comUso, ativos == 0 ? null : BigDecimal.valueOf(comUso * 100)
                    .divide(BigDecimal.valueOf(ativos), 2, RoundingMode.HALF_UP));
        }).list();
    }

    public record ComparacaoDepartamento(String departamentoId, String departamentoNome,
                                        BigDecimal percentualAnterior, BigDecimal percentualAtual,
                                        long ativosAnterior, long ativosAtual) { }
    public record HistoricoAdocao(boolean historicoDisponivel, LocalDateTime inicioHistoricoConfiavel,
                                 LocalDateTime inicioAnterior, LocalDateTime inicioAtual,
                                 LocalDateTime fimAtual, List<ComparacaoDepartamento> departamentos) { }
}
