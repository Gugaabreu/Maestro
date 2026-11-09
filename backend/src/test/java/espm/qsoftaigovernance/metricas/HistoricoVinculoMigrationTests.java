package espm.qsoftaigovernance.metricas;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class HistoricoVinculoMigrationTests {
    @Test
    void iniciaHistoricoComEstadoAtualSemInventarDatasAnteriores() {
        var url = "jdbc:h2:mem:history_" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
        var configuracao = Flyway.configure().dataSource(url, "sa", "")
                .locations("classpath:db/migration")
                .placeholders(Map.of("name_casefold_collation", ""));
        configuracao.target(MigrationVersion.fromVersion("32")).load().migrate();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
        jdbc.update("INSERT INTO companies VALUES ('HIST-C', 'Histórico', 'TI', 'Pequena', 1)");
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES ('HIST-D', 'HIST-C', 'Dados', 'dados')");
        jdbc.update("INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES ('HIST-R', 'HIST-C', 'Analista', 'analista')");
        jdbc.update("INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active) VALUES ('HIST-E', 'HIST-C', 'HIST-D', 'HIST-R', 'Pleno', DATE '2025-01-01', 'CC', TRUE)");
        configuracao.target(MigrationVersion.LATEST).load().migrate();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employee_membership_history", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT active FROM employee_membership_history WHERE employee_id = 'HIST-E'", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("SELECT h.valid_from > e.hire_date FROM employee_membership_history h JOIN employees e ON e.employee_id = h.employee_id WHERE h.employee_id = 'HIST-E'", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '33' AND success = TRUE", Integer.class)).isOne();
    }
}
