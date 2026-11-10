package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChamadasMensaisColaboradorControllerTests {

    @Test
    void preencheMesesSemUsoEIsolaOColaboradorAutenticado() {
        var dataSource = dataSource("monthly_calls_data");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-09-10 10:00:00', 2)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', TIMESTAMP '2026-09-15 10:00:00', 3)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'OUTRO', TIMESTAMP '2026-09-10 10:00:00', 100)");
        var controller = new ChamadasMensaisColaboradorController(JdbcClient.create(dataSource), escopo("FUNC"));

        var resposta = controller.consultar("EMP", YearMonth.of(2026, 9), YearMonth.of(2026, 10));

        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).containsExactly(
                new ChamadasMensaisColaboradorController.MesChamadas("2026-09", 5),
                new ChamadasMensaisColaboradorController.MesChamadas("2026-10", 0));
    }

    @Test
    void rejeitaIdentidadeSemColaborador() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new ChamadasMensaisColaboradorController(
                JdbcClient.create(dataSource("monthly_calls_scope")), escopo(null));

        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void rejeitaEmpresaOuPeriodoInvalidos() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new ChamadasMensaisColaboradorController(
                JdbcClient.create(dataSource("monthly_calls_validation")), empresaId -> {
                    throw new AssertionError("Escopo não deve ser consultado.");
                });

        assertThatThrownBy(() -> controller.consultar(" ", setembro, setembro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro.plusMonths(1), setembro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro.plusMonths(6)))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    private static JdbcDataSource dataSource(String nome) {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + nome + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        return dataSource;
    }

    private static EscopoEmpresaUseCase escopo(String funcionarioId) {
        return new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }

            @Override public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
                return new ContextoUsoPessoal(funcionarioId, null);
            }
        };
    }
}
