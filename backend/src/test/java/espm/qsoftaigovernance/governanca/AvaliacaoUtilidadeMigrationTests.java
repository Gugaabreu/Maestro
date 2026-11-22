package espm.qsoftaigovernance.governanca;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AvaliacaoUtilidadeMigrationTests {
    @Test
    void migraBancoExistenteDaV31SemCriarAvaliacoesArtificiais(@TempDir Path diretorio) {
        // Reabrir a base entre etapas também reconstrói as constraints na sessão da nova migração.
        var url = "jdbc:h2:file:" + diretorio.resolve("met11").toAbsolutePath()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";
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
