package db.migration;

import org.flywaydb.core.api.migration.Context;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class V51UnifyRecurrenceSettingsTests {

    @Test
    void copiaConfiguracoesLegadasSemSobrescreverUmaConfiguracaoCanonica() throws Exception {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:v50_legacy;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");

        try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE companies (company_id VARCHAR(64) PRIMARY KEY)");
            sql.execute("""
                    CREATE TABLE auth_users (
                        company_id VARCHAR(64) NOT NULL,
                        user_id VARCHAR(64) NOT NULL,
                        PRIMARY KEY (company_id, user_id),
                        FOREIGN KEY (company_id) REFERENCES companies (company_id)
                    )
                    """);
            sql.execute("INSERT INTO companies VALUES ('C01'), ('C02')");
            sql.execute("""
                    CREATE TABLE recurrence_threshold_settings (
                        company_id VARCHAR(64) PRIMARY KEY REFERENCES companies (company_id),
                        minimum_calls INTEGER NOT NULL,
                        solution_creation_cost_usd NUMERIC(19, 4) NOT NULL,
                        expected_reduction_percent SMALLINT NOT NULL,
                        updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
                        updated_by VARCHAR(64) NOT NULL,
                        FOREIGN KEY (company_id, updated_by) REFERENCES auth_users (company_id, user_id)
                    )
                    """);
            sql.execute("""
                    CREATE TABLE recurrence_agent_settings (
                        company_id VARCHAR(64) PRIMARY KEY REFERENCES companies (company_id),
                        minimum_calls INTEGER NOT NULL,
                        solution_creation_cost_usd NUMERIC(14, 4),
                        expected_reduction_percent NUMERIC(5, 2),
                        updated_at TIMESTAMP WITH TIME ZONE NOT NULL
                    )
                    """);
            sql.execute("INSERT INTO auth_users VALUES ('C01', 'admin-01')");
            sql.execute("""
                    INSERT INTO recurrence_threshold_settings VALUES
                    ('C01', 99, 9.5000, 20, TIMESTAMP WITH TIME ZONE '2026-01-02 00:00:00+00', 'admin-01')
                    """);
            sql.execute("""
                    INSERT INTO recurrence_agent_settings VALUES
                    ('C01', 7, 2.5000, 30, TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+00'),
                    ('C02', 8, 3.5000, 40, TIMESTAMP WITH TIME ZONE '2026-01-01 00:00:00+00')
                    """);

            var context = mock(Context.class);
            when(context.getConnection()).thenReturn(connection);
            new V51__unify_recurrence_settings().migrate(context);

            try (ResultSet canonical = sql.executeQuery("""
                    SELECT company_id, minimum_calls, solution_creation_cost_usd, expected_reduction_percent
                    FROM recurrence_threshold_settings ORDER BY company_id
                    """)) {
                assertThat(canonical.next()).isTrue();
                assertThat(canonical.getString("company_id")).isEqualTo("C01");
                assertThat(canonical.getInt("minimum_calls")).isEqualTo(99);
                assertThat(canonical.getBigDecimal("solution_creation_cost_usd")).isEqualByComparingTo("9.5000");
                assertThat(canonical.getBigDecimal("expected_reduction_percent")).isEqualByComparingTo("20.00");

                assertThat(canonical.next()).isTrue();
                assertThat(canonical.getString("company_id")).isEqualTo("C02");
                assertThat(canonical.getInt("minimum_calls")).isEqualTo(8);
                assertThat(canonical.getBigDecimal("solution_creation_cost_usd")).isEqualByComparingTo("3.5000");
                assertThat(canonical.getBigDecimal("expected_reduction_percent")).isEqualByComparingTo("40.00");
                assertThat(canonical.next()).isFalse();
            }

            try (ResultSet table = connection.getMetaData().getTables(null, null,
                    "recurrence_agent_settings", new String[]{"TABLE"})) {
                assertThat(table.next()).isFalse();
            }
        }
    }
}

