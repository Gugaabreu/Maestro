package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsoCustoModelosControllerTests {

    @Test
    void combinaChamadasECustoSemAtribuirFaturaSemModelo() {
        var dataSource = dataSource("model_usage_cost_data");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ai_tools (ai_tool_id VARCHAR(64), tool_name VARCHAR(100))");
        jdbc.execute("CREATE TABLE ai_models (ai_tool_id VARCHAR(64), model_id VARCHAR(64), model_name VARCHAR(100))");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), ai_tool_id VARCHAR(64), model_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT)");
        jdbc.execute("CREATE TABLE ai_billing (company_id VARCHAR(64), billing_month DATE, ai_tool_id VARCHAR(64), model_id VARCHAR(64), total_cost DECIMAL(19,4), currency VARCHAR(3))");
        jdbc.update("INSERT INTO ai_tools VALUES ('T1', 'Ferramenta 1'), ('T2', 'Ferramenta 2')");
        jdbc.update("INSERT INTO ai_models VALUES ('T1', 'M1', 'Modelo 1'), ('T2', 'M2', 'Modelo 2')");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'T1', 'M1', TIMESTAMP '2026-09-10 10:00:00', 2)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'T2', 'M2', TIMESTAMP '2026-09-10 10:00:00', 3)");
        jdbc.update("INSERT INTO ai_billing VALUES ('EMP', DATE '2026-09-01', 'T1', 'M1', 5, 'USD')");
        jdbc.update("INSERT INTO ai_billing VALUES ('EMP', DATE '2026-09-01', 'T1', NULL, 1, 'USD')");
        jdbc.update("INSERT INTO ai_billing VALUES ('EMP', DATE '2026-09-01', 'T2', 'M2', 7, 'USD')");
        var controller = new UsoCustoModelosController(JdbcClient.create(dataSource), escopoPermitido());
        var setembro = YearMonth.of(2026, 9);

        var todos = controller.consultar("EMP", setembro, setembro, null).getBody();
        var filtrado = controller.consultar("EMP", setembro, setembro, "T1").getBody();

        assertThat(todos).extracting(UsoCustoModelosController.ModeloUsoCusto::modeloId)
                .containsExactly("M2", "M1");
        assertThat(todos.getFirst().custoFaturadoUsd()).isEqualByComparingTo("7");
        assertThat(todos.get(1).custoFaturadoUsd()).isNull();
        assertThat(todos.get(1).registrosFaturamentoSemModelo()).isOne();
        assertThat(filtrado).singleElement().satisfies(item -> assertThat(item.ferramentaId()).isEqualTo("T1"));
    }

    @Test
    void rejeitaEmpresaPeriodoOuFiltroInvalidos() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new UsoCustoModelosController(
                JdbcClient.create(dataSource("model_usage_cost_validation")), empresaId -> {
                    throw new AssertionError("Escopo não deve ser consultado.");
                });

        assertThatThrownBy(() -> controller.consultar(" ", setembro, setembro, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro.plusMonths(1), setembro, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro.plusMonths(12), null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro, " "))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    private static JdbcDataSource dataSource(String nome) {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + nome + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        return dataSource;
    }

    private static EscopoEmpresaUseCase escopoPermitido() {
        return new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId) {
                assertThat(empresaId).isEqualTo("EMP");
                return new ContextoMetricas(null, null);
            }
        };
    }
}
