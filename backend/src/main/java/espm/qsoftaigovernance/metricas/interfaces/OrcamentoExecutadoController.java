package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.identidade.application.FormatoIdentificador;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/** Série mensal financeira da empresa, sem atribuição por departamento ou ferramenta. */
@RestController
@RequestMapping("/api/v1/empresas/{empresaId}/orcamento-executado")
public class OrcamentoExecutadoController {
    private final JdbcClient jdbc;
    private final EscopoEmpresaUseCase escopo;

    public OrcamentoExecutadoController(JdbcClient jdbc, EscopoEmpresaUseCase escopo) {
        this.jdbc = jdbc;
        this.escopo = escopo;
    }

    @GetMapping
    public ResponseEntity<List<MesFinanceiro>> consultar(@PathVariable String empresaId,
                                                           @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth inicio,
                                                           @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth fim) {
        if (!FormatoIdentificador.valido(empresaId, 64) || inicio.isAfter(fim)
                || inicio.plusMonths(11).isBefore(fim)) {
            throw new ConsultaMetricasSegurancaInvalidaException("Empresa ou período inválido.");
        }
        escopo.exigirConsultaMetricas(empresaId);
        var resultado = new ArrayList<MesFinanceiro>();
        for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
            var orcamento = jdbc.sql("""
                    SELECT COUNT(*) AS registros, COALESCE(SUM(budget_amount), 0) AS valor
                    FROM ai_budgets WHERE company_id = :empresa AND budget_year = :ano AND budget_month = :mes
                    """).param("empresa", empresaId).param("ano", mes.getYear()).param("mes", mes.getMonthValue())
                    .query((rs, row) -> new ValorMensal(rs.getLong("registros"), rs.getBigDecimal("valor"))).single();
            var faturamento = jdbc.sql("""
                    SELECT COUNT(*) AS registros,
                           COUNT(*) FILTER (WHERE currency = 'USD') AS registros_usd,
                           COALESCE(SUM(total_cost) FILTER (WHERE currency = 'USD'), 0) AS valor
                    FROM ai_billing WHERE company_id = :empresa AND billing_month >= :inicio AND billing_month < :fim
                    """).param("empresa", empresaId).param("inicio", mes.atDay(1))
                    .param("fim", mes.plusMonths(1).atDay(1))
                    .query((rs, row) -> new FaturamentoMensal(rs.getLong("registros"),
                            rs.getLong("registros_usd"), rs.getBigDecimal("valor"))).single();
            var orcado = orcamento.registros() > 0 ? orcamento.valor() : null;
            var executado = faturamento.registros() > 0 && faturamento.registros() == faturamento.registrosUsd()
                    ? faturamento.valor() : null;
            resultado.add(new MesFinanceiro(mes.toString(), orcado, executado,
                    orcado != null && executado != null ? orcado.subtract(executado) : null));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(List.copyOf(resultado));
    }

    private record ValorMensal(long registros, BigDecimal valor) { }
    private record FaturamentoMensal(long registros, long registrosUsd, BigDecimal valor) { }
    public record MesFinanceiro(String mes, BigDecimal orcadoUsd, BigDecimal executadoUsd,
                               BigDecimal diferencaUsd) { }
}
