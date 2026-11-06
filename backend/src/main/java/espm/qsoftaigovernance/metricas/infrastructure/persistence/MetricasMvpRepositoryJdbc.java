package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
public class MetricasMvpRepositoryJdbc implements MetricasMvpRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public MetricasMvpRepositoryJdbc(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public Resumo resumir(String empresaId, ConsultaMetricasSeguranca consulta) {
        var parametros = new MapSqlParameterSource().addValue("empresaId", empresaId)
                .addValue("inicio", consulta.inicioInclusivo()).addValue("fim", consulta.fimExclusivo())
                .addValue("mesInicio", consulta.inicioInclusivo().toLocalDate().withDayOfMonth(1))
                .addValue("mesFim", consulta.fimExclusivo().toLocalDate().withDayOfMonth(1));
        var filtroUso = filtroUso(consulta, parametros);
        var usoSql = """
                SELECT COALESCE(SUM(u.request_count), 0) chamadas,
                       COALESCE(SUM(CASE WHEN %s THEN u.request_count ELSE 0 END), 0) sucesso,
                       COALESCE(SUM(CASE WHEN %s THEN u.request_count ELSE 0 END), 0) com_status,
                       COALESCE(SUM(u.input_tokens), 0) entrada, COALESCE(SUM(u.output_tokens), 0) saida,
                       COALESCE(SUM(CASE WHEN %s THEN u.request_count ELSE 0 END), 0) com_tokens,
                       COUNT(DISTINCT CASE WHEN e.active AND u.request_count > 0 THEN u.employee_id END) ativos_com_uso
                FROM ai_usage_logs u JOIN employees e ON e.company_id = u.company_id AND e.employee_id = u.employee_id
                WHERE u.company_id = :empresaId AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.STATUS_PRESENTE,
                RegrasMetricasUsoSql.TOKENS_PRESENTES) + filtroUso;
        var uso = jdbc.queryForMap(usoSql, parametros);
        var ativos = jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE company_id = :empresaId AND active = TRUE"
                + filtroColaborador(consulta, parametros) + filtroDepartamento(consulta, parametros), parametros, Long.class);
        if (consulta.departamentoId() != null || consulta.funcionarioId() != null) return resumoSemCustos(uso, ativos);
        var filtroFerramenta = filtroFerramenta(consulta, parametros, "b");
        var billing = jdbc.queryForMap("""
                SELECT COUNT(*) total, COALESCE(SUM(CASE WHEN currency = 'USD' THEN total_cost ELSE 0 END), 0) custo_usd,
                       COALESCE(SUM(CASE WHEN currency = 'USD' AND model_id IS NULL THEN total_cost ELSE 0 END), 0) sem_modelo,
                       COALESCE(SUM(CASE WHEN currency = 'USD' THEN 1 ELSE 0 END), 0) validos
                FROM ai_billing b WHERE b.company_id = :empresaId AND b.billing_month >= :mesInicio
                AND b.billing_month < :mesFim
                """ + filtroFerramenta, parametros);
        var orcamento = jdbc.queryForMap("""
                SELECT COUNT(*) total, COALESCE(SUM(budget_amount), 0) valor FROM ai_budgets
                WHERE company_id = :empresaId AND (budget_year * 100 + budget_month) >= :anoMesInicio
                AND (budget_year * 100 + budget_month) < :anoMesFim
                """, parametros.addValue("anoMesInicio", anoMes(consulta.inicioInclusivo()))
                .addValue("anoMesFim", anoMes(consulta.fimExclusivo())));
        return new Resumo(numeroLongo(uso, "chamadas"), numeroLongo(uso, "sucesso"), numeroLongo(uso, "com_status"),
                decimal(uso, "entrada"), decimal(uso, "saida"), numeroLongo(uso, "com_tokens"),
                numeroLongo(uso, "ativos_com_uso"), ativos, numeroLongo(billing, "total"), numeroLongo(billing, "validos"),
                decimal(billing, "custo_usd"), decimal(billing, "sem_modelo"), numeroLongo(orcamento, "total"), decimal(orcamento, "valor"));
    }

    @Override
    public ResumoUtilidade resumirUtilidade(String empresaId, ConsultaMetricasSeguranca consulta) {
        var parametros = new MapSqlParameterSource().addValue("empresaId", empresaId)
                .addValue("inicio", consulta.inicioInclusivo()).addValue("fim", consulta.fimExclusivo());
        var resultado = jdbc.queryForMap("""
                SELECT COUNT(*) elegiveis,
                       COUNT(f.usage_id) avaliados,
                       COALESCE(SUM(f.usefulness_score), 0) soma_notas
                FROM ai_usage_logs u
                LEFT JOIN ai_usage_feedback f ON f.usage_id = u.usage_id
                WHERE u.company_id = :empresaId
                  AND u.occurred_at >= :inicio AND u.occurred_at < :fim
                  AND u.request_count > 0 AND %s
                """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO) + filtroUso(consulta, parametros), parametros);
        return new ResumoUtilidade(numeroLongo(resultado, "elegiveis"), numeroLongo(resultado, "avaliados"),
                decimal(resultado, "soma_notas"));
    }

    private static Resumo resumoSemCustos(java.util.Map<String, Object> uso, long ativos) {
        return new Resumo(numeroLongo(uso, "chamadas"), numeroLongo(uso, "sucesso"), numeroLongo(uso, "com_status"),
                decimal(uso, "entrada"), decimal(uso, "saida"), numeroLongo(uso, "com_tokens"),
                numeroLongo(uso, "ativos_com_uso"), ativos, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO);
    }
    private static String filtroUso(ConsultaMetricasSeguranca c, MapSqlParameterSource p) {
        var s = new StringBuilder();
        if (c.ferramentaId() != null) { s.append(" AND u.ai_tool_id = :ferramentaId"); p.addValue("ferramentaId", c.ferramentaId()); }
        if (c.departamentoId() != null) { s.append(" AND u.department_id = :departamentoId"); p.addValue("departamentoId", c.departamentoId()); }
        if (c.funcionarioId() != null) { s.append(" AND u.employee_id = :funcionarioId"); p.addValue("funcionarioId", c.funcionarioId()); }
        return s.toString();
    }
    private static String filtroColaborador(ConsultaMetricasSeguranca c, MapSqlParameterSource p) {
        if (c.funcionarioId() == null) return "";
        if (!p.hasValue("funcionarioId")) p.addValue("funcionarioId", c.funcionarioId());
        return " AND employee_id = :funcionarioId";
    }
    private static String filtroDepartamento(ConsultaMetricasSeguranca c, MapSqlParameterSource p) {
        if (c.departamentoId() == null) return "";
        if (!p.hasValue("departamentoId")) p.addValue("departamentoId", c.departamentoId());
        return " AND department_id = :departamentoId";
    }
    private static String filtroFerramenta(ConsultaMetricasSeguranca c, MapSqlParameterSource p, String alias) {
        if (c.ferramentaId() == null) return "";
        if (!p.hasValue("ferramentaId")) p.addValue("ferramentaId", c.ferramentaId());
        return " AND " + alias + ".ai_tool_id = :ferramentaId";
    }
    private static int anoMes(java.time.LocalDateTime data) { return data.getYear() * 100 + data.getMonthValue(); }
    private static long numeroLongo(java.util.Map<String, Object> map, String chave) { return ((Number) map.get(chave.toUpperCase())).longValue(); }
    private static BigDecimal decimal(java.util.Map<String, Object> map, String chave) { return new BigDecimal(map.get(chave.toUpperCase()).toString()); }
}
