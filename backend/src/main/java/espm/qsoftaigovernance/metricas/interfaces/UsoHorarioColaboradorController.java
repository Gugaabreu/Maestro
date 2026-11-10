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

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/meu-uso/tokens-por-hora")
public class UsoHorarioColaboradorController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public UsoHorarioColaboradorController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<HoraUso>> consultar(@PathVariable String empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim) || inicio.plusMonths(5).isBefore(fim)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        }
        var contexto = escopo.exigirConsultaUsoPessoal(empresaId);
        if (contexto.funcionarioId() == null) throw new AcessoEmpresaNegadoException();
        var resultado = jdbc.sql("""
                WITH usos AS (
                    SELECT CAST(occurred_at AS DATE) AS dia,
                           CAST(EXTRACT(HOUR FROM occurred_at) AS INTEGER) AS hora,
                           input_tokens, output_tokens
                    FROM ai_usage_logs
                    WHERE company_id = :empresa AND employee_id = :colaborador
                      AND occurred_at >= :inicio AND occurred_at < :fim
                )
                SELECT dia, hora,
                       COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL) AS registros_sem_tokens,
                       CASE WHEN COUNT(*) FILTER (WHERE input_tokens IS NULL OR output_tokens IS NULL) = 0
                            THEN SUM(input_tokens + output_tokens) ELSE NULL END AS tokens
                FROM usos
                GROUP BY dia, hora
                ORDER BY dia, hora
                """)
                .param("empresa", empresaId)
                .param("colaborador", contexto.funcionarioId())
                .param("inicio", inicio.atDay(1).atStartOfDay())
                .param("fim", fim.plusMonths(1).atDay(1).atStartOfDay())
                .query((rs, row) -> {
                    var valor = rs.getBigDecimal("tokens");
                    return new HoraUso(rs.getObject("dia", LocalDate.class), rs.getInt("hora"),
                            valor == null ? null : valor.longValueExact(), rs.getLong("registros_sem_tokens"));
                }).list();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    public record HoraUso(LocalDate dia, int hora, Long tokens, long registrosSemTokens) { }
}
