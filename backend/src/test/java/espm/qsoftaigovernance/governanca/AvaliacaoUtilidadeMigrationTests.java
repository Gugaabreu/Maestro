package espm.qsoftaigovernance.governanca;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AvaliacaoUtilidadeMigrationTests {
    @Test
    void migraBancoExistenteDaV31SemCriarAvaliacoesArtificiais() {
        var url = "jdbc:h2:mem:met11_" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
        var configuracao = Flyway.configure().dataSource(url, "sa", "")
                .locations("classpath:db/migration")
                .placeholders(Map.of("name_casefold_collation", ""));
        configuracao.target(MigrationVersion.fromVersion("31")).load().migrate();
        configuracao.target(MigrationVersion.LATEST).load().migrate();

        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_usage_feedback", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '32' AND success = TRUE
                """, Integer.class)).isOne();
    }
}
