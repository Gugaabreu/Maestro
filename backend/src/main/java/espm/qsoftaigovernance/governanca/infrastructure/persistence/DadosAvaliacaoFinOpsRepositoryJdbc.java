package espm.qsoftaigovernance.governanca.infrastructure.persistence;

import espm.qsoftaigovernance.governanca.application.spi.DadosAvaliacaoFinOpsRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Repository
public class DadosAvaliacaoFinOpsRepositoryJdbc implements DadosAvaliacaoFinOpsRepository {
    private final JdbcTemplate jdbc;

    public DadosAvaliacaoFinOpsRepositoryJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<String> listarEmpresas() {
        return jdbc.query("SELECT company_id FROM companies ORDER BY company_id", (rs, row) -> rs.getString(1));
    }

    @Override
    public List<Orcamento> listarOrcamentos(String empresaId, YearMonth periodo) {
        return jdbc.query("""
                SELECT o.ai_budget_id, o.cost_center, o.budget_amount,
                       COALESCE((SELECT SUM(f.total_cost) FROM ai_billing f
                                 WHERE f.company_id = o.company_id
                                   AND f.cost_center = o.cost_center
                                   AND f.billing_month >= ? AND f.billing_month < ?), 0) AS consumed
                FROM ai_budgets o
                WHERE o.company_id = ? AND o.budget_year = ? AND o.budget_month = ?
                ORDER BY o.ai_budget_id
                """, (rs, row) -> new Orcamento(
                        rs.getLong("ai_budget_id"), rs.getString("cost_center"),
                        rs.getBigDecimal("budget_amount"), rs.getBigDecimal("consumed")
                ), periodo.atDay(1), periodo.plusMonths(1).atDay(1), empresaId,
                periodo.getYear(), periodo.getMonthValue());
    }

    @Override
    public List<Licenca> listarLicencasComVencimentoAte(String empresaId, LocalDate limite) {
        return jdbc.query("""
                SELECT l.ai_license_id, l.ai_tool_id, t.tool_name, l.expiration_date
                FROM ai_licenses l
                JOIN ai_tools t ON t.ai_tool_id = l.ai_tool_id
                WHERE l.company_id = ? AND l.expiration_date IS NOT NULL
                  AND l.expiration_date <= ?
                  AND LOWER(l.license_status) NOT IN
                      ('inactive', 'cancelled', 'canceled', 'expired', 'inativo', 'cancelado', 'expirado')
                ORDER BY l.ai_license_id
                """, (rs, row) -> new Licenca(
                        rs.getLong("ai_license_id"), rs.getString("ai_tool_id"),
                        rs.getString("tool_name"), rs.getObject("expiration_date", LocalDate.class)
                ), empresaId, limite);
    }

    @Override
    public List<String> listarProvedoresEsperados(String empresaId, YearMonth periodoAnterior) {
        return jdbc.query("""
                SELECT MIN(provider) AS provider FROM (
                    SELECT DISTINCT provider
                    FROM ai_billing
                    WHERE company_id = ? AND billing_month >= ? AND billing_month < ?
                    UNION
                    SELECT DISTINCT t.provider
                    FROM ai_licenses l
                    JOIN ai_tools t ON t.ai_tool_id = l.ai_tool_id
                    WHERE l.company_id = ?
                      AND LOWER(l.license_status) NOT IN
                          ('inactive', 'cancelled', 'canceled', 'expired', 'inativo', 'cancelado', 'expirado')
                ) expected_providers
                WHERE provider IS NOT NULL AND TRIM(provider) <> ''
                GROUP BY LOWER(provider)
                ORDER BY MIN(provider)
                """, (rs, row) -> rs.getString(1), empresaId, periodoAnterior.atDay(1),
                periodoAnterior.plusMonths(1).atDay(1), empresaId);
    }

    @Override
    public boolean possuiFatura(String empresaId, String provedor, YearMonth periodo) {
        var quantidade = jdbc.queryForObject("""
                SELECT COUNT(*) FROM ai_billing
                WHERE company_id = ? AND LOWER(provider) = LOWER(?) AND billing_month >= ? AND billing_month < ?
                """, Long.class, empresaId, provedor, periodo.atDay(1), periodo.plusMonths(1).atDay(1));
        return quantidade != null && quantidade > 0;
    }
}
