package espm.qsoftaigovernance.ingestao;

import com.zaxxer.hikari.HikariDataSource;
import espm.qsoftaigovernance.ingestao.infrastructure.HistoricoImportacaoJdbcService;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HistoricoImportacaoMigrationTests {

    @Test
    void v19PreservaLoteExistenteEReconciliaOsContadores() throws Exception {
        var url = "jdbc:h2:mem:historico_" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
        try (var fonte = new HikariDataSource()) {
            fonte.setJdbcUrl(url);
            fonte.setUsername("sa");
            fonte.setPassword("");
            var ateV17 = Flyway.configure().dataSource(fonte)
                    .locations("classpath:db/migration")
                    .placeholders(Map.of("name_casefold_collation", ""))
                    .target(MigrationVersion.fromVersion("17")).load();
            ateV17.migrate();

            try (var conexao = fonte.getConnection(); var statement = conexao.createStatement()) {
                statement.execute("INSERT INTO companies VALUES ('EMP-HIST', 'Empresa histórico', 'Tecnologia', 'Pequena', 1)");
                statement.execute("""
                        INSERT INTO departments (department_id, company_id, department_name,
                                                 department_name_normalized)
                        VALUES ('DEP-HIST', 'EMP-HIST', 'Engenharia', 'engenharia')
                        """);
                statement.execute("""
                        INSERT INTO employees (employee_id, company_id, department_id, job_role, seniority,
                                               hire_date, cost_center, active)
                        VALUES ('USR-HIST', 'EMP-HIST', 'DEP-HIST', 'Analista', 'Pleno',
                                DATE '2026-01-01', 'CC-1', TRUE)
                        """);
                statement.execute("""
                        INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash,
                                                access_role, active)
                        VALUES ('USR-HIST', 'EMP-HIST', 'historico@example.com', 'hash-teste',
                                'TENANT_USER', TRUE)
                        """);
                statement.execute("""
                        INSERT INTO import_batches (
                            batch_id, company_id, created_by_user_id, source_file_name, source_sha256,
                            file_type, schema_version, processing_version, status,
                            total_rows, valid_rows, invalid_rows, created_at
                        ) VALUES (
                            'LOTE-HIST', 'EMP-HIST', 'USR-HIST', 'ai_usage_logs.csv',
                            'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                            'AI_USAGE_LOGS', 'v1', 1, 'COM_ERROS', 2, 1, 1, CURRENT_TIMESTAMP
                        )
                        """);
                statement.execute("""
                        INSERT INTO import_batch_rows (batch_id, row_number, valid, error_message, usage_id)
                        VALUES ('LOTE-HIST', 2, TRUE, NULL, 'USO-VALIDO'),
                               ('LOTE-HIST', 3, FALSE, 'Erro estrutural', NULL)
                        """);
                statement.execute("""
                        INSERT INTO import_batches (
                            batch_id, company_id, created_by_user_id, source_file_name, source_sha256,
                            file_type, schema_version, processing_version, previous_batch_id, status,
                            total_rows, valid_rows, invalid_rows, created_at, confirmed_at
                        ) VALUES (
                            'LOTE-CORRIGIDO', 'EMP-HIST', 'USR-HIST', 'ai_usage_logs.csv',
                            'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
                            'AI_USAGE_LOGS', 'v1', 2, 'LOTE-HIST', 'CONFIRMADO',
                            1, 1, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                        )
                        """);
                statement.execute("""
                        INSERT INTO import_batch_rows (batch_id, row_number, valid, error_message, usage_id)
                        VALUES ('LOTE-CORRIGIDO', 2, TRUE, NULL, 'USO-CORRIGIDO')
                        """);
            }

            assertThat(new JdbcTemplate(fonte).queryForList(consultaPreflight())).isEmpty();

            Flyway.configure().dataSource(fonte)
                    .locations("classpath:db/migration")
                    .placeholders(Map.of("name_casefold_collation", ""))
                    .target(MigrationVersion.fromVersion("29")).load().migrate();

            var cargoMigrado = new JdbcTemplate(fonte).queryForMap("""
                    SELECT e.job_role AS cargo_original, e.job_role_id, j.job_role_name AS cargo_cadastrado
                    FROM employees e
                    JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id
                    WHERE e.employee_id = 'USR-HIST' AND e.company_id = 'EMP-HIST'
                    """);
            assertThat(cargoMigrado.get("cargo_original")).isEqualTo("Analista");
            assertThat(cargoMigrado.get("job_role_id")).isNotNull();
            assertThat(cargoMigrado.get("cargo_cadastrado")).isEqualTo("Analista");

            Flyway.configure().dataSource(fonte)
                    .locations("classpath:db/migration")
                    .placeholders(Map.of("name_casefold_collation", "")).load().migrate();

            try (var conexao = fonte.getConnection(); var consulta = conexao.prepareStatement("""
                     SELECT * FROM import_attempt_history WHERE attempt_id = 'LOTE-HIST'
                     """);
                 var resultado = consulta.executeQuery()) {
                assertThat(resultado.next()).isTrue();
                assertThat(resultado.getString("company_id")).isEqualTo("EMP-HIST");
                assertThat(resultado.getString("user_id")).isEqualTo("USR-HIST");
                assertThat(resultado.getString("status")).isEqualTo("COM_ERROS");
                assertThat(resultado.getInt("total_rows")).isEqualTo(2);
                assertThat(resultado.getInt("accepted_rows")).isZero();
                assertThat(resultado.getInt("rejected_rows")).isOne();
                assertThat(resultado.getInt("pending_rows")).isOne();
                assertThat(resultado.getBoolean("correction_count_complete")).isTrue();
                assertThat(resultado.getBoolean("file_name_verified")).isTrue();
                assertThat(resultado.getTimestamp("finished_at")).isNotNull();
                assertThat(resultado.next()).isFalse();
            }
            try (var conexao = fonte.getConnection(); var consulta = conexao.prepareStatement("""
                     SELECT * FROM import_attempt_history WHERE attempt_id = 'LOTE-CORRIGIDO'
                     """);
                 var resultado = consulta.executeQuery()) {
                assertThat(resultado.next()).isTrue();
                assertThat(resultado.getInt("corrected_rows")).isZero();
                assertThat(resultado.getInt("accepted_rows")).isOne();
                assertThat(resultado.getBoolean("correction_count_complete")).isFalse();
            }
            var agora = Instant.now();
            var relatorio = new HistoricoImportacaoJdbcService(new JdbcTemplate(fonte), Clock.systemUTC())
                    .relatorio("EMP-HIST", agora.minus(Duration.ofDays(1)), agora.plus(Duration.ofDays(1)));
            assertThat(relatorio.tentativas()).isEqualTo(2);
            assertThat(relatorio.tentativasContagemCorrigidosIncompleta()).isOne();
        }
    }

    @Test
    void preflightApontaUsuarioLegadoForaDoTenantEImpedeBackfill() throws Exception {
        var url = "jdbc:h2:mem:preflight_" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE";
        try (var fonte = new HikariDataSource()) {
            fonte.setJdbcUrl(url);
            fonte.setUsername("sa");
            fonte.setPassword("");
            Flyway.configure().dataSource(fonte)
                    .locations("classpath:db/migration")
                    .placeholders(Map.of("name_casefold_collation", ""))
                    .target(MigrationVersion.fromVersion("17")).load().migrate();
            var jdbc = new JdbcTemplate(fonte);
            jdbc.update("""
                    INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                    VALUES ('EMP-PREFLIGHT', 'Empresa preflight', 'Tecnologia', 'Pequena', 1)
                    """);
            jdbc.update("""
                    INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash,
                                            access_role, active)
                    VALUES ('USR-GLOBAL', NULL, 'preflight@example.com', 'hash-teste',
                            'PLATFORM_ADMIN', TRUE)
                    """);
            jdbc.update("""
                    INSERT INTO import_batches (batch_id, company_id, created_by_user_id,
                        source_file_name, source_sha256, file_type, schema_version, processing_version,
                        status, total_rows, valid_rows, invalid_rows, created_at)
                    VALUES ('LOTE-INVALIDO', 'EMP-PREFLIGHT', 'USR-GLOBAL', 'ai_usage_logs.csv',
                        ?, 'AI_USAGE_LOGS', 'v1', 1, 'PRONTO', 0, 0, 0, CURRENT_TIMESTAMP)
                    """, "c".repeat(64));

            var avisos = jdbc.queryForList(consultaPreflight());
            assertThat(avisos).hasSize(1);
            assertThat(avisos.getFirst().get("problema")).isEqualTo("USUARIO_FORA_DO_TENANT");
            assertThatThrownBy(() -> Flyway.configure().dataSource(fonte)
                    .locations("classpath:db/migration")
                    .placeholders(Map.of("name_casefold_collation", "")).load().migrate())
                    .isInstanceOf(FlywayException.class);
        }
    }

    private static String consultaPreflight() throws Exception {
        try (var arquivo = Objects.requireNonNull(HistoricoImportacaoMigrationTests.class
                .getResourceAsStream("/db/preflight/V18__check_import_history.sql"))) {
            return new String(arquivo.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
