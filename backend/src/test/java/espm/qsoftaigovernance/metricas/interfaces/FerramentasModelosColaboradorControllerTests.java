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

class FerramentasModelosColaboradorControllerTests {

    @Test
    void agregaFerramentasEModelosSomenteDoColaboradorAutenticado() {
        var dataSource = dataSource("tool_model_usage_data");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE TABLE ai_tools (ai_tool_id VARCHAR(64), tool_name VARCHAR(100))");
        jdbc.execute("CREATE TABLE ai_models (ai_tool_id VARCHAR(64), model_id VARCHAR(64), model_name VARCHAR(100))");
        jdbc.execute("CREATE TABLE ai_usage_logs (company_id VARCHAR(64), employee_id VARCHAR(64), ai_tool_id VARCHAR(64), model_id VARCHAR(64), occurred_at TIMESTAMP, request_count INT, input_tokens BIGINT, output_tokens BIGINT)");
        jdbc.update("INSERT INTO ai_tools VALUES ('TOOL', 'Assistente')");
        jdbc.update("INSERT INTO ai_models VALUES ('TOOL', 'MODEL', 'Modelo A')");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', 'TOOL', 'MODEL', TIMESTAMP '2026-09-10 10:00:00', 2, 100, 50)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', 'TOOL', 'MODEL', TIMESTAMP '2026-09-11 10:00:00', 3, 200, 75)");
        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'OUTRO', 'TOOL', 'MODEL', TIMESTAMP '2026-09-10 10:00:00', 100, 999, 999)");
        var controller = new FerramentasModelosColaboradorController(JdbcClient.create(dataSource), escopo("FUNC"));

        var resposta = controller.consultar("EMP", YearMonth.of(2026, 9), YearMonth.of(2026, 9));

        assertThat(resposta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(resposta.getBody()).containsExactly(new FerramentasModelosColaboradorController.UsoFerramentaModelo(
                "TOOL", "Assistente", "MODEL", "Modelo A", 5, 425L, 5));

        jdbc.update("INSERT INTO ai_usage_logs VALUES ('EMP', 'FUNC', 'TOOL', 'MODEL', TIMESTAMP '2026-09-12 10:00:00', 1, NULL, 40)");
        assertThat(controller.consultar("EMP", YearMonth.of(2026, 9), YearMonth.of(2026, 9)).getBody())
                .containsExactly(new FerramentasModelosColaboradorController.UsoFerramentaModelo(
                        "TOOL", "Assistente", "MODEL", "Modelo A", 6, null, 5));
    }

    @Test
    void rejeitaIdentidadeSemColaborador() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new FerramentasModelosColaboradorController(
                JdbcClient.create(dataSource("tool_model_usage_scope")), escopo(null));

        assertThatThrownBy(() -> controller.consultar("EMP", setembro, setembro))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void rejeitaEmpresaOuPeriodoInvalidos() {
        var setembro = YearMonth.of(2026, 9);
        var controller = new FerramentasModelosColaboradorController(
                JdbcClient.create(dataSource("tool_model_usage_validation")), empresaId -> {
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
