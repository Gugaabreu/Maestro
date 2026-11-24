package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;

/**
 * Converge the two SUI-397 V49 layouts without changing the already-published V49.
 * Uses JDBC metadata and statements so the same migration runs on PostgreSQL and H2. V51 follows the existing V50 company profile learning migration.
 */
public class V51__unify_recurrence_settings extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        execute(connection, """
            CREATE TABLE IF NOT EXISTS recurrence_threshold_settings (
                company_id VARCHAR(64) PRIMARY KEY,
                minimum_calls INTEGER NOT NULL,
                solution_creation_cost_usd NUMERIC(19, 4),
                expected_reduction_percent NUMERIC(5, 2),
                updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
                updated_by VARCHAR(64),
                CONSTRAINT fk_recurrence_threshold_company FOREIGN KEY (company_id)
                    REFERENCES companies (company_id),
                CONSTRAINT fk_recurrence_threshold_actor FOREIGN KEY (company_id, updated_by)
                    REFERENCES auth_users (company_id, user_id),
                CONSTRAINT ck_recurrence_threshold_minimum CHECK (minimum_calls BETWEEN 1 AND 100000),
                CONSTRAINT ck_recurrence_threshold_cost CHECK (
                    solution_creation_cost_usd IS NULL OR solution_creation_cost_usd >= 0
                ),
                CONSTRAINT ck_recurrence_threshold_reduction CHECK (
                    expected_reduction_percent IS NULL OR
                    expected_reduction_percent BETWEEN 0.01 AND 100
                )
            )
            """);

        execute(connection, "ALTER TABLE recurrence_threshold_settings ALTER COLUMN updated_by DROP NOT NULL");
        execute(connection, "ALTER TABLE recurrence_threshold_settings ALTER COLUMN solution_creation_cost_usd DROP NOT NULL");
        execute(connection, "ALTER TABLE recurrence_threshold_settings ALTER COLUMN expected_reduction_percent DROP NOT NULL");
        execute(connection, "ALTER TABLE recurrence_threshold_settings ALTER COLUMN expected_reduction_percent TYPE NUMERIC(5, 2)");
        execute(connection, "ALTER TABLE recurrence_threshold_settings DROP CONSTRAINT IF EXISTS ck_recurrence_threshold_cost");
        execute(connection, "ALTER TABLE recurrence_threshold_settings DROP CONSTRAINT IF EXISTS ck_recurrence_threshold_reduction");
        execute(connection, """
            ALTER TABLE recurrence_threshold_settings ADD CONSTRAINT ck_recurrence_threshold_cost
            CHECK (solution_creation_cost_usd IS NULL OR solution_creation_cost_usd >= 0)
            """);
        execute(connection, """
            ALTER TABLE recurrence_threshold_settings ADD CONSTRAINT ck_recurrence_threshold_reduction
            CHECK (expected_reduction_percent IS NULL OR expected_reduction_percent BETWEEN 0.01 AND 100)
            """);

        if (tableExists(connection.getMetaData(), "recurrence_agent_settings")) {
            copyLegacySettings(connection);
            execute(connection, "DROP TABLE recurrence_agent_settings");
        }
    }

    private static boolean tableExists(DatabaseMetaData metadata, String expectedName) throws Exception {
        try (ResultSet tables = metadata.getTables(null, null, null, new String[]{"TABLE"})) {
            while (tables.next()) {
                if (expectedName.equals(tables.getString("TABLE_NAME").toLowerCase(Locale.ROOT))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void copyLegacySettings(Connection connection) throws Exception {
        try (Statement read = connection.createStatement();
             ResultSet rows = read.executeQuery("""
                 SELECT company_id, minimum_calls, solution_creation_cost_usd,
                        expected_reduction_percent, updated_at
                 FROM recurrence_agent_settings
                 """);
             PreparedStatement exists = connection.prepareStatement(
                 "SELECT 1 FROM recurrence_threshold_settings WHERE company_id = ?");
             PreparedStatement insert = connection.prepareStatement("""
                 INSERT INTO recurrence_threshold_settings (
                     company_id, minimum_calls, solution_creation_cost_usd,
                     expected_reduction_percent, updated_at, updated_by
                 ) VALUES (?, ?, ?, ?, ?, NULL)
                 """)) {
            while (rows.next()) {
                String companyId = rows.getString("company_id");
                exists.setString(1, companyId);
                try (ResultSet existing = exists.executeQuery()) {
                    if (existing.next()) continue;
                }

                insert.setString(1, companyId);
                insert.setInt(2, rows.getInt("minimum_calls"));
                insert.setBigDecimal(3, rows.getBigDecimal("solution_creation_cost_usd"));
                insert.setBigDecimal(4, rows.getBigDecimal("expected_reduction_percent"));
                insert.setObject(5, rows.getObject("updated_at"));
                insert.executeUpdate();
            }
        }
    }

    private static void execute(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
