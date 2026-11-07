package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class AdocaoDepartamentosControllerTests {
    @Test
    void contaCadaColaboradorAtivoUmaVezMesmoComVariosRegistros() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:adoption_departments_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE departments (department_id VARCHAR(64), company_id VARCHAR(64), department_name VARCHAR(150), active BOOLEAN)");
        jdbc.execute("CREATE TABLE employees (employee_id VARCHAR(64), company_id VARCHAR(64), department_id VARCHAR(64), active BOOLEAN)");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), department_id VARCHAR(64), ai_tool_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT)");
        jdbc.update("INSERT INTO departments VALUES ('DEP', 'EMP', 'Dados', TRUE)");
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

        assertThat(result).hasSize(1);
        assertThat(result.get(0).colaboradoresAtivos()).isEqualTo(2);
        assertThat(result.get(0).colaboradoresComUso()).isEqualTo(1);
        assertThat(result.get(0).percentual()).isEqualByComparingTo("50");
    }
}
