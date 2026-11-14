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

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/resultados-tarefas")
public class ResultadosTarefasController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public ResultadosTarefasController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<Resumo> consultar(@PathVariable String empresaId,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth mes,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        validarEmpresa(empresaId);
        validarContexto(escopo.exigirConsultaMetricas(empresaId));
        validarPeriodo(inicio, fim);
        var mesResolvido = resolverMes(empresaId, mes, fim);
        if (mesResolvido == null) return respostaSemDados(null);
        var inicioConsulta = (inicio != null ? inicio : mesResolvido).atDay(1).atStartOfDay();
        var fimConsulta = mesResolvido.plusMonths(1).atDay(1).atStartOfDay();
        var linhas = consultarLinhas(empresaId, inicioConsulta, fimConsulta);
        return resposta(mesResolvido, linhas);
    }

    @GetMapping("/me")
    public ResponseEntity<ResumoPessoal> consultarMeuResultado(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        validarEmpresa(empresaId);
        validarPeriodo(inicio, fim);
        var funcionario = escopo.exigirConsultaUsoPessoal(empresaId).funcionarioId();
        var tarefas = jdbc.sql("""
                SELECT t.task_type, t.complexity, t.data_origin, t.work_minutes, t.approved,
                       EXISTS (SELECT 1 FROM work_task_ai_usage l WHERE l.task_id = t.task_id) AS com_ia
                FROM work_task_outcomes t
                WHERE t.company_id = :empresa AND t.employee_id = :funcionario
                  AND t.completed_at >= :inicio AND t.completed_at < :fim
                ORDER BY t.completed_at, t.task_id
                """).param("empresa", empresaId).param("funcionario", funcionario)
                .param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay())
                .query((rs, row) -> new TarefaPessoal(rs.getString("task_type"), rs.getString("complexity"),
                        rs.getString("data_origin"), rs.getInt("work_minutes"), rs.getBoolean("approved"),
                        rs.getBoolean("com_ia"))).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new ResumoPessoal(tarefas.isEmpty() ? "SEM_DADOS" : "DISPONIVEL", tarefas));
    }

    private static void validarEmpresa(String empresaId) {
        if (!FormatoIdentificador.valido(empresaId, 64)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa inválida.");
        }
    }

    private static void validarContexto(EscopoEmpresaUseCase.ContextoMetricas contexto) {
        if (contexto.funcionarioId() != null || contexto.departamentoPermitidoId() != null
                || contexto.usuarioIdAuditoria() != null) {
            throw new AcessoEmpresaNegadoException();
        }
    }

    private static void validarPeriodo(YearMonth inicio, YearMonth fim) {
        if ((inicio == null) != (fim == null)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Período inválido.");
        }
        if (inicio != null && (inicio.isAfter(fim) || inicio.isBefore(fim.minusMonths(11)))) {
            throw new ConsultaMetricasSegurancaInvalidaException("Período inválido.");
        }
    }

    private YearMonth resolverMes(String empresaId, YearMonth mes, YearMonth fim) {
        if (fim != null) return fim;
        if (mes != null) return mes;
        Timestamp recente = jdbc.sql("""
                SELECT MAX(date_trunc('month', completed_at)) AS mes
                FROM work_task_outcomes WHERE company_id = :empresa
                """).param("empresa", empresaId).query((rs, row) -> rs.getTimestamp("mes"))
                .optional().orElse(null);
        return recente == null ? null : YearMonth.from(recente.toLocalDateTime());
    }

    private List<Linha> consultarLinhas(String empresaId, java.time.LocalDateTime inicioConsulta,
            java.time.LocalDateTime fimConsulta) {
        var linhas = jdbc.sql("""
                WITH tokens_por_tarefa AS (
                  SELECT t.task_id, t.employee_id, t.department_id, t.task_type, t.complexity,
                         t.work_minutes, t.approved, t.data_origin,
                         COUNT(l.usage_id) > 0 AS com_ia,
                         COALESCE(SUM(u.input_tokens + u.output_tokens), 0) AS tokens
                  FROM work_task_outcomes t
                  LEFT JOIN work_task_ai_usage l ON l.task_id = t.task_id
                  LEFT JOIN ai_usage_logs u ON u.usage_id = l.usage_id AND u.company_id = t.company_id
                  WHERE t.company_id = :empresa AND t.completed_at >= :inicio AND t.completed_at < :fim
                  GROUP BY t.task_id
                )
                SELECT k.employee_id, COALESCE(NULLIF(a.full_name, ''), k.employee_id) AS nome,
                       k.department_id, k.task_type, k.complexity, k.com_ia, k.data_origin,
                       COUNT(*) AS tarefas, COUNT(*) FILTER (WHERE k.approved) AS aprovadas,
                       SUM(k.work_minutes) AS minutos_totais,
                       ROUND(AVG(k.work_minutes) FILTER (WHERE k.approved), 1) AS minutos_por_aprovada,
                       CASE WHEN k.com_ia THEN ROUND(AVG(k.tokens) FILTER (WHERE k.approved), 1)
                            ELSE NULL END AS tokens_por_aprovada
                FROM tokens_por_tarefa k
                LEFT JOIN auth_users a ON a.company_id = :empresa AND a.user_id = k.employee_id
                GROUP BY k.employee_id, a.full_name, k.department_id, k.task_type, k.complexity,
                         k.com_ia, k.data_origin
                ORDER BY k.task_type, k.complexity, k.employee_id, k.com_ia
                """).param("empresa", empresaId).param("inicio", inicioConsulta).param("fim", fimConsulta)
                .query((rs, row) -> new Linha(rs.getString("employee_id"), rs.getString("nome"),
                        rs.getString("department_id"), rs.getString("task_type"), rs.getString("complexity"),
                        rs.getBoolean("com_ia"), rs.getString("data_origin"), rs.getLong("tarefas"),
                        rs.getLong("aprovadas"), rs.getLong("minutos_totais"),
                        rs.getBigDecimal("minutos_por_aprovada"),
                        rs.getBigDecimal("tokens_por_aprovada"))).list();
        return linhas;
    }

    private static ResponseEntity<Resumo> resposta(YearMonth mes, List<Linha> linhas) {
        if (linhas.isEmpty()) return respostaSemDados(mes.toString());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Resumo(mes.toString(), "DISPONIVEL", linhas));
    }

    private static ResponseEntity<Resumo> respostaSemDados(String mes) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Resumo(mes, "SEM_DADOS", List.of()));
    }

    public record Resumo(String mes, String estado, List<Linha> linhas) { }
    public record ResumoPessoal(String estado, List<TarefaPessoal> tarefas) { }
    public record TarefaPessoal(String tipoTarefa, String complexidade, String origem,
                               int minutos, boolean aprovada, boolean comIa) { }
    public record Linha(String colaboradorId, String colaboradorNome, String departamentoId,
                        String tipoTarefa, String complexidade, boolean comIa, String origem,
                        long tarefas, long aprovadas, long minutosTotais, BigDecimal minutosPorAprovada,
                        BigDecimal tokensPorAprovada) { }
}
