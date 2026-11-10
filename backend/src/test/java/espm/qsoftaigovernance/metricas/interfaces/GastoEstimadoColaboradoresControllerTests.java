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

class GastoEstimadoColaboradoresControllerTests {

    @Test
    void calculaGastoSomenteComPrecosCompletosEAplicaFiltrosOpcionais() {
        var dataSource = dataSource("estimated_employee_spend_data");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ai_models (ai_tool_id VARCHAR(64), model_id VARCHAR(64), input_price_usd_per_1k_tokens DECIMAL(19,8), output_price_usd_per_1k_tokens DECIMAL(19,8))");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), department_id VARCHAR(64), ai_tool_id VARCHAR(64), model_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT, input_tokens BIGINT, output_tokens BIGINT)");
        jdbc.execute("CREATE TABLE employees (company_id VARCHAR(64), employee_id VARCHAR(64))");
        jdbc.execute("CREATE TABLE auth_users (company_id VARCHAR(64), user_id VARCHAR(64), full_name VARCHAR(150), access_role VARCHAR(50))");
        jdbc.update("INSERT INTO ai_models VALUES ('TOOL', 'COMPLETO', 0.002, 0.004), ('TOOL', 'SEM-PRECO', 0.002, NULL)");
        jdbc.update("INSERT INTO employees VALUES ('EMP', 'E1'), ('EMP', 'E2')");
        jdbc.update("INSERT INTO auth_users VALUES ('EMP', 'E1', 'Ana', 'COLLABORATOR')");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'E1', 'DEP', 'TOOL', 'COMPLETO', TIMESTAMP '2026-09-10 10:00:00', 2, 1000, 500)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'E2', 'DEP', 'TOOL', 'SEM-PRECO', TIMESTAMP '2026-09-11 10:00:00', 1, 100, 50)");
        var controller = new GastoEstimadoColaboradoresController(JdbcClient.create(dataSource), escopoPermitido());
        var setembro = YearMonth.of(2026, 9);

        var semFiltros = controller.consultar("EMP", setembro, setembro, null, null).getBody();
        var comFiltros = controller.consultar("EMP", setembro, setembro, "DEP", "TOOL").getBody();

        assertThat(semFiltros).hasSize(2);
        assertThat(semFiltros).filteredOn(item -> item.colaboradorId().equals("E1")).singleElement()
                .satisfies(item -> {
                    assertThat(item.colaboradorNome()).isEqualTo("Ana");
                    assertThat(item.custoEstimadoUsd()).isEqualByComparingTo("0.004");
                    assertThat(item.registrosSemPreco()).isZero();
                });
        assertThat(semFiltros).filteredOn(item -> item.colaboradorId().equals("E2")).singleElement()
                .satisfies(item -> {
                    assertThat(item.custoEstimadoUsd()).isNull();
                    assertThat(item.registrosSemPreco()).isOne();
                });
        assertThat(comFiltros).isEqualTo(semFiltros);
    }

    @Test
    void rejeitaEmpresaPeriodoOuFiltrosInvalidos() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new GastoEstimadoColaboradoresController(
                JdbcClient.create(dataSource("estimated_employee_spend_validation")), empresaId -> {
                    throw new AssertionError("Escopo não deve ser consultado.");
                });

        assertThatThrownBy(() -> controller.consultar(" ", setembro, setembro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro.plusMonths(1), setembro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro.plusMonths(12), null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro, " ", null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro, "DEP", " "))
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
