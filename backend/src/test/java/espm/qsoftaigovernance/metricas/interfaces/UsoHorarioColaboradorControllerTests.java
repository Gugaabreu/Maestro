package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsoHorarioColaboradorControllerTests {

    @Test
    void agregaSomenteOProprioUsoEExplicitaHorasComTokensIncompletos() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:collaborator_hourly_usage;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE ai_usage_logs (
                    company_id VARCHAR(64), employee_id VARCHAR(64), occurred_at TIMESTAMP,
                    input_tokens BIGINT, output_tokens BIGINT
                )
                """);
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-09-10 09:05:00', 10, 5)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-09-10 09:45:00', 20, 10)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-09-10 10:00:00', NULL, 4)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'OUTRO', TIMESTAMP '2026-09-10 09:00:00', 100, 100)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('OUTRA', 'FUNC', TIMESTAMP '2026-09-10 09:00:00', 100, 100)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-10-01 00:00:00', 100, 100)");
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
                assertThat(empresaId).isEqualTo("EMP");
                return new ContextoUsoPessoal("FUNC", null);
            }
        };

        var resposta = new UsoHorarioColaboradorController(JdbcClient.create(dataSource), escopo)
                .consultar("EMP", YearMonth.of(2026, 9), YearMonth.of(2026, 9));

        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).containsExactly(
                new UsoHorarioColaboradorController.HoraUso(LocalDate.of(2026, 9, 10), 9, 45L, 0),
                new UsoHorarioColaboradorController.HoraUso(LocalDate.of(2026, 9, 10), 10, null, 1)
        );
    }

    @Test
    void rejeitaConsultaSemIdentidadeDeColaborador() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:collaborator_hourly_scope;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var escopo = new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
                return new ContextoUsoPessoal(null, null);
            }
        };
        var setembro = YearMonth.of(2026, 9);

        assertThatThrownBy(() -> new UsoHorarioColaboradorController(JdbcClient.create(dataSource), escopo)
                .consultar("EMP", setembro, setembro))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void rejeitaEmpresaOuPeriodoInvalidosAntesDeConsultarOEscopo() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:collaborator_hourly_validation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var controller = new UsoHorarioColaboradorController(JdbcClient.create(dataSource), empresaId -> {
            throw new AssertionError("O escopo não deve ser consultado com parâmetros inválidos.");
        });
        var setembro = YearMonth.of(2026, 9);

        assertThatThrownBy(() -> controller.consultar(" ", setembro, setembro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro.plusMonths(1), setembro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro.plusMonths(6)))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }
}
