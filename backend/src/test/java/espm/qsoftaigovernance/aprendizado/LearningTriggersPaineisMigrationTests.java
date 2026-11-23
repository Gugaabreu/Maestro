package espm.qsoftaigovernance.aprendizado;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LearningTriggersPaineisMigrationTests {

    @Test
    void ativaGatilhosDosPaineisDeGestorEAdminSemDuplicarNaReexecucao(@TempDir Path diretorio) throws Exception {
        var url = "jdbc:h2:file:" + diretorio.resolve("sui403").toAbsolutePath()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE";
        Flyway.configure().dataSource(url, "sa", "")
                .locations("classpath:db/migration")
                .placeholders(Map.of("name_casefold_collation", ""))
                .load().migrate();

        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, "sa", ""));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '48' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(jdbc.queryForList("""
                SELECT t.code || ':' || r.trigger_type
                FROM learning_trigger_rules r JOIN learning_techniques t ON t.technique_id = r.technique_id
                WHERE r.active AND r.company_id IS NULL AND t.active
                """, String.class)).containsExactlyInAnyOrder(
                "ML-P01:OCORRENCIA", "ML-G01:TELA", "ML-I01:TELA", "ML-I02:OCORRENCIA");

        var roteiro = new ClassPathResource("db/migration/V48__learning_insight_ranking_gestor.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (var comando : roteiro.replaceAll("(?m)^--.*$", "").split(";")) {
            if (!comando.isBlank()) {
                jdbc.execute(comando);
            }
        }

        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM learning_trigger_rules WHERE company_id IS NULL
                """, Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(DISTINCT rule_id) FROM learning_trigger_rules
                """, Integer.class)).isEqualTo(4);
    }
}
