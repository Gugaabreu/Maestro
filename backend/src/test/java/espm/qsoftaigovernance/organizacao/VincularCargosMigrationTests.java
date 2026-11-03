package espm.qsoftaigovernance.organizacao;

import db.migration.V29__vincular_cargos_existentes;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VincularCargosMigrationTests {
    @Test
    void vinculaCargosPorEmpresaSemDuplicarEConservaTextoOriginal() throws Exception {
        try (var db = DriverManager.getConnection("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL")) {
            try (var sql = db.createStatement()) {
                sql.execute("CREATE TABLE job_roles (job_role_id VARCHAR(64) PRIMARY KEY, company_id VARCHAR(64), job_role_name VARCHAR(150), job_role_name_normalized VARCHAR(600), UNIQUE(company_id, job_role_name_normalized))");
                sql.execute("CREATE TABLE employees (employee_id VARCHAR(64), company_id VARCHAR(64), job_role VARCHAR(150), job_role_id VARCHAR(64))");
                sql.execute("INSERT INTO job_roles VALUES ('existente', 'A', 'Analista', 'analista')");
                sql.execute("INSERT INTO employees VALUES ('1', 'A', 'Analista', NULL), ('2', 'A', ' analista ', NULL), ('3', 'B', 'Analista', NULL), ('4', 'A', 'Gestor', NULL)");
            }
            var context = (Context) Proxy.newProxyInstance(Context.class.getClassLoader(), new Class<?>[]{Context.class},
                    (proxy, method, args) -> method.getName().equals("getConnection") ? db : null);
            new V29__vincular_cargos_existentes().migrate(context);
            try (var sql = db.createStatement()) {
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM job_roles")) { rows.next(); assertEquals(3, rows.getInt(1)); }
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM employees WHERE job_role_id IS NULL")) { rows.next(); assertEquals(0, rows.getInt(1)); }
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM employees WHERE company_id = 'A' AND job_role_id = 'existente'")) { rows.next(); assertEquals(2, rows.getInt(1)); }
                try (var rows = sql.executeQuery("SELECT job_role FROM employees WHERE employee_id = '2'")) { rows.next(); assertEquals(" analista ", rows.getString(1)); }
            }
        }
    }
}
