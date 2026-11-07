package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class TokensForaPoliticaRepositoryJdbcTests {
    @Test
    void somaTokensDaMesmaClassificacaoDaMet09EExpõeCobertura() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:policy_tokens_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), department_id VARCHAR(64), ai_tool_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT, input_tokens BIGINT, output_tokens BIGINT)");
        jdbc.execute("CREATE TABLE approved_ai_tools (approved_ai_tool_id BIGINT, company_id VARCHAR(64), ai_tool_id VARCHAR(64), approval_status VARCHAR(50), approval_date DATE)");
        jdbc.execute("CREATE TABLE approved_ai_tool_departments (approved_ai_tool_id BIGINT, company_id VARCHAR(64), department_id VARCHAR(64))");
        jdbc.update("INSERT INTO approved_ai_tools VALUES (1, 'EMP', 'PERMITIDA', 'aprovado', DATE '2026-05-01')");
        jdbc.update("INSERT INTO approved_ai_tool_departments VALUES (1, 'EMP', 'DEP')");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'DEP', 'PERMITIDA', TIMESTAMP '2026-06-10 10:00:00', 2, 40, 10)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'DEP', 'SEM-APROVACAO', TIMESTAMP '2026-06-11 10:00:00', 3, 70, 30)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'DEP', 'SEM-APROVACAO', TIMESTAMP '2026-06-12 10:00:00', 1, NULL, NULL)");
        var resumo = new TokensForaPoliticaRepositoryJdbc(JdbcClient.create(dataSource)).mensal(
                "EMP", LocalDateTime.of(2026, 6, 1, 0, 0), LocalDateTime.of(2026, 7, 1, 0, 0), "DEP", null);

        assertThat(resumo.chamadas()).isEqualTo(6);
        assertThat(resumo.chamadasFora()).isEqualTo(4);
        assertThat(resumo.tokensFora()).isEqualTo(100);
        assertThat(resumo.chamadasCobertas()).isEqualTo(2);
        assertThat(resumo.chamadasForaSemTokens()).isEqualTo(1);
    }
}
