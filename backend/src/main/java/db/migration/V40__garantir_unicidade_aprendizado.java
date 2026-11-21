package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.SQLException;
import java.sql.Statement;

public class V40__garantir_unicidade_aprendizado extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws SQLException {
        var connection = context.getConnection();
        try (var ddl = connection.createStatement()) {
            switch (connection.getMetaData().getDatabaseProductName()) {
                case "PostgreSQL" -> adicionarIndicesParciais(ddl);
                case "H2" -> adicionarUnicidadeCondicionalH2(ddl);
                default -> throw new SQLException("Banco sem migração de unicidade do aprendizado.");
            }
            ddl.execute("ALTER TABLE learning_trigger_rules DROP CONSTRAINT ck_learning_trigger_type");
            ddl.execute("""
                    ALTER TABLE learning_trigger_rules ADD CONSTRAINT ck_learning_trigger_type
                    CHECK (trigger_type IN ('OCORRENCIA', 'INDICADOR', 'TELA'))
                    """);
        }
    }

    private static void adicionarIndicesParciais(Statement ddl) throws SQLException {
        ddl.execute("""
                CREATE UNIQUE INDEX uk_learning_techniques_active ON learning_techniques (code) WHERE active
                """);
        ddl.execute("""
                CREATE UNIQUE INDEX uk_learning_offers_open_period
                ON learning_offers (company_id, employee_id, lesson_id, period)
                WHERE state IN ('OFERECIDA', 'INICIADA')
                """);
    }

    private static void adicionarUnicidadeCondicionalH2(Statement ddl) throws SQLException {
        // No H2, linhas fora do predicado usam NULL e ficam fora da restrição efetiva.
        ddl.execute("""
                ALTER TABLE learning_techniques ADD COLUMN active_code VARCHAR(6)
                GENERATED ALWAYS AS (CASE WHEN active THEN code ELSE NULL END)
                """);
        ddl.execute("""
                ALTER TABLE learning_techniques ADD CONSTRAINT uk_learning_techniques_active
                UNIQUE NULLS DISTINCT (active_code)
                """);
        ddl.execute("""
                ALTER TABLE learning_offers ADD COLUMN open_period VARCHAR(7)
                GENERATED ALWAYS AS (CASE WHEN state IN ('OFERECIDA', 'INICIADA') THEN period ELSE NULL END)
                """);
        ddl.execute("""
                ALTER TABLE learning_offers ADD CONSTRAINT uk_learning_offers_open_period
                UNIQUE NULLS DISTINCT (company_id, employee_id, lesson_id, open_period)
                """);
    }
}
