package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class OrcamentoExecutadoControllerTests {
    @Test
    void distingueZeroDeAusenciaESomaSomenteFaturamentoUsdCompleto() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:budget_chart_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        var client = JdbcClient.create(dataSource);
        jdbc.execute("CREATE TABLE ai_budgets (company_id VARCHAR(64), cost_center VARCHAR(100), budget_year INT, budget_month INT, budget_amount DECIMAL(19,4))");
        jdbc.execute("CREATE TABLE ai_billing (billing_id VARCHAR(64), company_id VARCHAR(64), billing_month DATE, provider VARCHAR(100), ai_tool_id VARCHAR(64), usage_quantity DECIMAL(19,4), total_cost DECIMAL(19,4), currency VARCHAR(3))");
        jdbc.update("INSERT INTO ai_budgets (company_id, cost_center, budget_year, budget_month, budget_amount) VALUES ('BUD-C', 'CC', 2026, 5, 100)");
        jdbc.update("INSERT INTO ai_budgets (company_id, cost_center, budget_year, budget_month, budget_amount) VALUES ('BUD-C', 'CC', 2026, 6, 0)");
        jdbc.update("INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id, usage_quantity, total_cost, currency) VALUES ('BUD-B1', 'BUD-C', DATE '2026-05-01', 'Fornecedor', 'BUD-T', 1, 40, 'USD')");
        jdbc.update("INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id, usage_quantity, total_cost, currency) VALUES ('BUD-B2', 'BUD-C', DATE '2026-06-01', 'Fornecedor', 'BUD-T', 1, 0, 'USD')");
        jdbc.update("INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id, usage_quantity, total_cost, currency) VALUES ('BUD-B3', 'BUD-C', DATE '2026-06-01', 'Fornecedor', 'BUD-T', 1, 5, 'EUR')");
        var acessoVerificado = new boolean[1];
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }
            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId) {
                acessoVerificado[0] = "BUD-C".equals(empresaId);
                return new ContextoMetricas(null, null);
            }
        };
        var resultado = new OrcamentoExecutadoController(client, escopo)
                .consultar("BUD-C", YearMonth.of(2026, 5), YearMonth.of(2026, 7)).getBody();

        assertThat(acessoVerificado[0]).isTrue();
        assertThat(resultado).hasSize(3);
        assertThat(resultado.get(0).orcadoUsd()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(resultado.get(0).executadoUsd()).isEqualByComparingTo(new BigDecimal("40"));
        assertThat(resultado.get(0).diferencaUsd()).isEqualByComparingTo(new BigDecimal("60"));
        assertThat(resultado.get(1).orcadoUsd()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(resultado.get(1).executadoUsd()).isNull();
        assertThat(resultado.get(2).orcadoUsd()).isNull();
        assertThat(resultado.get(2).executadoUsd()).isNull();
    }
}
