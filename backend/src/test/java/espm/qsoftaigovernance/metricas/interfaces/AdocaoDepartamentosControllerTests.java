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

class AdocaoDepartamentosControllerTests {
    @Test
    void contaCadaColaboradorAtivoUmaVezMesmoComVariosRegistros() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:adoption_departments_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE departments (department_id VARCHAR(64), company_id VARCHAR(64), department_name VARCHAR(150), active BOOLEAN)");
        jdbc.execute("CREATE TABLE employees (employee_id VARCHAR(64), company_id VARCHAR(64), department_id VARCHAR(64), active BOOLEAN)");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), department_id VARCHAR(64), ai_tool_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT)");
        jdbc.update("INSERT INTO departments VALUES ('DEP', 'EMP', 'Dados', TRUE), ('VAZIO', 'EMP', 'Sem pessoas', TRUE)");
        jdbc.update("INSERT INTO employees VALUES ('E1', 'EMP', 'DEP', TRUE), ('E2', 'EMP', 'DEP', TRUE), ('E3', 'EMP', 'DEP', FALSE)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'E1', 'DEP', 'TOOL', TIMESTAMP '2026-06-10 10:00:00', 1), ('EMP', 'E1', 'DEP', 'TOOL', TIMESTAMP '2026-06-11 10:00:00', 3), ('EMP', 'E2', 'DEP', 'TOOL', TIMESTAMP '2026-06-12 10:00:00', 0), ('EMP', 'E3', 'DEP', 'TOOL', TIMESTAMP '2026-06-13 10:00:00', 1)");
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }
            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoId) {
                assertThat(empresaId).isEqualTo("EMP");
                return new ContextoMetricas(null, departamentoId);
            }
        };
        var result = new AdocaoDepartamentosController(JdbcClient.create(dataSource), escopo)
                .consultar("EMP", YearMonth.of(2026, 6), YearMonth.of(2026, 6), null, "TOOL").getBody();

        assertThat(result).hasSize(2);
        var dados = result.stream().filter(item -> item.departamentoId().equals("DEP")).findFirst().orElseThrow();
        var vazio = result.stream().filter(item -> item.departamentoId().equals("VAZIO")).findFirst().orElseThrow();
        assertThat(dados.colaboradoresAtivos()).isEqualTo(2);
        assertThat(dados.colaboradoresComUso()).isEqualTo(1);
        assertThat(dados.percentual()).isEqualByComparingTo("50");
        assertThat(vazio.colaboradoresAtivos()).isZero();
        assertThat(vazio.percentual()).isNull();

        var filtrado = new AdocaoDepartamentosController(JdbcClient.create(dataSource), escopo)
                .consultar("EMP", YearMonth.of(2026, 6), YearMonth.of(2026, 6), "DEP", null).getBody();
        assertThat(filtrado).extracting(AdocaoDepartamentosController.DepartamentoAdocao::departamentoId)
                .containsExactly("DEP");
    }

    @Test
    void historicoUsaVinculoDeCadaPeriodoERecusaComparacaoAnteriorAoRastreamento() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:adoption_history_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE departments (department_id VARCHAR(64), company_id VARCHAR(64), department_name VARCHAR(150), active BOOLEAN)");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), department_id VARCHAR(64), ai_tool_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT)");
        jdbc.execute("CREATE TABLE employee_membership_tracking (tracking_id INT, started_at TIMESTAMP)");
        jdbc.execute("CREATE TABLE employee_membership_history (company_id VARCHAR(64), employee_id VARCHAR(64), department_id VARCHAR(64), active BOOLEAN, valid_from TIMESTAMP, valid_to TIMESTAMP)");
        jdbc.update("INSERT INTO employee_membership_tracking VALUES (1, TIMESTAMP '2026-03-01 00:00:00')");
        jdbc.update("INSERT INTO departments VALUES ('D1', 'EMP', 'Dados', TRUE), ('D2', 'EMP', 'Financeiro', TRUE)");
        jdbc.update("INSERT INTO employee_membership_history VALUES ('EMP', 'E1', 'D1', TRUE, TIMESTAMP '2026-05-01 00:00:00', TIMESTAMP '2026-07-15 00:00:00'), ('EMP', 'E1', 'D2', TRUE, TIMESTAMP '2026-07-15 00:00:00', NULL)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'E1', 'D1', 'TOOL', TIMESTAMP '2026-05-10 10:00:00', 1), ('EMP', 'E1', 'D2', 'TOOL', TIMESTAMP '2026-08-10 10:00:00', 1)");
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }
            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId, String departamentoId) {
                return new ContextoMetricas(null, departamentoId);
            }
        };
        var controller = new AdocaoDepartamentosController(JdbcClient.create(dataSource), escopo);
        var resultado = controller.historico("EMP", YearMonth.of(2026, 8), 3, null, "TOOL").getBody();
        assertThat(resultado.historicoDisponivel()).isTrue();
        assertThat(resultado.departamentos()).extracting("percentualAnterior").containsExactlyInAnyOrder(null, new java.math.BigDecimal("100.00"));
        assertThat(resultado.departamentos()).extracting("percentualAtual").containsExactlyInAnyOrder(null, new java.math.BigDecimal("100.00"));
        var departamento = controller.historico("EMP", YearMonth.of(2026, 8), 3, "D2", "TOOL").getBody();
        assertThat(departamento.departamentos()).extracting("departamentoId").containsExactly("D2");
        assertThat(controller.historico("EMP", YearMonth.of(2026, 8), 6, null, null).getBody()
                .historicoDisponivel()).isFalse();
        jdbc.update("UPDATE employee_membership_tracking SET started_at = TIMESTAMP '2026-05-01 00:00:00'");
        var parcial = controller.historico("EMP", YearMonth.of(2026, 8), 3, null, "TOOL").getBody();
        assertThat(parcial.historicoDisponivel()).isFalse();
        var indisponivel = controller.historico("EMP", YearMonth.of(2026, 5), 3, null, null).getBody();
        assertThat(indisponivel.historicoDisponivel()).isFalse();
        assertThat(indisponivel.departamentos()).isEmpty();
    }

    @Test
    void rejeitaParametrosInvalidosNasConsultasAtualEHistorica() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:adoption_validation_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var controller = new AdocaoDepartamentosController(JdbcClient.create(dataSource), new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }
        });
        var janeiro = YearMonth.of(2026, 1);

        assertThatThrownBy(() -> controller.consultar(" ", janeiro, janeiro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro.plusMonths(1), janeiro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro.plusMonths(12), null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro, " ", null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", janeiro, janeiro, "DEP", " "))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);

        assertThatThrownBy(() -> controller.historico(" ", janeiro, 3, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.historico("EMP", janeiro, 4, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.historico("EMP", janeiro, 3, " ", null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.historico("EMP", janeiro, 3, "DEP", " "))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }
}
