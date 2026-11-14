package espm.qsoftaigovernance.metricas.interfaces;

import espm.qsoftaigovernance.identidade.application.AcessoEmpresaNegadoException;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResultadosTarefasControllerTests {

    @Test
    void consultaPessoalRetornaSomenteTarefasDaIdentidadeAutenticada() {
        var banco = novoBanco();
        banco.jdbc().update("""
                INSERT INTO work_task_outcomes VALUES
                  ('T1', 'EMP', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-04-10 10:00:00', 80, TRUE, 'INTEGRACAO'),
                  ('T2', 'EMP', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-04-11 10:00:00', 50, TRUE, 'INTEGRACAO'),
                  ('T3', 'EMP', 'DEP', 'E2', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-04-12 10:00:00', 20, TRUE, 'INTEGRACAO')
                """);
        banco.jdbc().update("INSERT INTO work_task_ai_usage VALUES ('T2', 'U1')");
        var pessoal = new ResultadosTarefasController(JdbcClient.create(banco.jdbc().getDataSource()),
                new EscopoEmpresaUseCase() {
                    @Override public void exigirAcesso(String empresaId) { }
                    @Override public ContextoUsoPessoal exigirConsultaUsoPessoal(String empresaId) {
                        if (!"EMP".equals(empresaId)) throw new AcessoEmpresaNegadoException();
                        return new ContextoUsoPessoal("E1", "DEP");
                    }
                });

        var resultado = pessoal.consultarMeuResultado("EMP", YearMonth.of(2026, 4), YearMonth.of(2026, 4)).getBody();
        assertThat(resultado).isNotNull();
        assertThat(resultado.tarefas()).hasSize(2);
        assertThat(resultado.tarefas()).extracting(ResultadosTarefasController.TarefaPessoal::minutos)
                .containsExactly(80, 50);
        assertThat(resultado.tarefas()).extracting(ResultadosTarefasController.TarefaPessoal::comIa)
                .containsExactly(false, true);
        assertThatThrownBy(() -> pessoal.consultarMeuResultado("OUTRA", YearMonth.of(2026, 4), YearMonth.of(2026, 4)))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    @Test
    void agregaResultadosComESemIaNoPeriodoSolicitado() {
        var banco = novoBanco();
        banco.jdbc().update("INSERT INTO auth_users VALUES ('EMP', 'E1', 'Ana')");
        banco.jdbc().update("""
                INSERT INTO work_task_outcomes VALUES
                  ('T1', 'EMP', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-05-10 10:00:00', 30, TRUE, 'INTEGRACAO'),
                  ('T2', 'EMP', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-05-11 10:00:00', 50, FALSE, 'INTEGRACAO'),
                  ('T3', 'EMP', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-05-12 10:00:00', 20, TRUE, 'INTEGRACAO'),
                  ('T4', 'OUTRA', 'DEP', 'E1', 'RELATORIO', 'SIMPLES', TIMESTAMP '2026-05-12 10:00:00', 10, TRUE, 'INTEGRACAO')
                """);
        banco.jdbc().update("INSERT INTO ai_usage_logs VALUES ('U1', 'EMP', 100, 50)");
        banco.jdbc().update("INSERT INTO work_task_ai_usage VALUES ('T1', 'U1')");

        var resposta = banco.controller().consultar("EMP", null,
                YearMonth.of(2026, 5), YearMonth.of(2026, 5)).getBody();

        assertThat(resposta).isNotNull();
        assertThat(resposta.mes()).isEqualTo("2026-05");
        assertThat(resposta.estado()).isEqualTo("DISPONIVEL");
        assertThat(resposta.linhas()).hasSize(2);
        assertThat(resposta.linhas()).extracting(ResultadosTarefasController.Linha::comIa)
                .containsExactly(false, true);
        var comIa = resposta.linhas().stream().filter(ResultadosTarefasController.Linha::comIa)
                .findFirst().orElseThrow();
        assertThat(comIa.colaboradorNome()).isEqualTo("Ana");
        assertThat(comIa.tarefas()).isOne();
        assertThat(comIa.aprovadas()).isOne();
        assertThat(comIa.minutosTotais()).isEqualTo(30);
        assertThat(comIa.minutosPorAprovada()).isEqualByComparingTo("30.0");
        assertThat(comIa.tokensPorAprovada()).isEqualByComparingTo("150.0");
        var semIa = resposta.linhas().stream().filter(linha -> !linha.comIa()).findFirst().orElseThrow();
        assertThat(semIa.tarefas()).isEqualTo(2);
        assertThat(semIa.aprovadas()).isOne();
        assertThat(semIa.minutosTotais()).isEqualTo(70);
    }

    @Test
    void resolveMesMaisRecenteERepresentaAusenciaDeDados() {
        var comDados = novoBanco();
        comDados.jdbc().update("""
                INSERT INTO work_task_outcomes VALUES
                  ('T1', 'EMP', 'DEP', 'E1', 'ANALISE', 'COMPLEXA', TIMESTAMP '2026-04-10 10:00:00', 40, TRUE, 'INTEGRACAO')
                """);
        var recente = comDados.controller().consultar("EMP", null, null, null).getBody();
        assertThat(recente).isNotNull();
        assertThat(recente.mes()).isEqualTo("2026-04");
        assertThat(recente.estado()).isEqualTo("DISPONIVEL");
        assertThat(recente.linhas()).singleElement()
                .extracting(ResultadosTarefasController.Linha::colaboradorNome).isEqualTo("E1");

        var vazio = novoBanco().controller().consultar("EMP", null, null, null).getBody();
        assertThat(vazio).isNotNull();
        assertThat(vazio.mes()).isNull();
        assertThat(vazio.estado()).isEqualTo("SEM_DADOS");
        assertThat(vazio.linhas()).isEmpty();

        var mesSemDados = novoBanco().controller()
                .consultar("EMP", YearMonth.of(2026, 3), null, null).getBody();
        assertThat(mesSemDados).isNotNull();
        assertThat(mesSemDados.mes()).isEqualTo("2026-03");
        assertThat(mesSemDados.estado()).isEqualTo("SEM_DADOS");
    }

    @Test
    void rejeitaIdentificadorPeriodoEEscoposNaoAdministrativos() {
        var banco = novoBanco();
        var janeiro = YearMonth.of(2026, 1);

        assertThatThrownBy(() -> banco.controller().consultar(" ", janeiro, null, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> banco.controller().consultar("EMP", null, janeiro, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> banco.controller().consultar("EMP", null, null, janeiro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> banco.controller().consultar("EMP", null, janeiro.plusMonths(1), janeiro))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> banco.controller().consultar("EMP", null, janeiro, janeiro.plusMonths(12)))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);

        assertThatThrownBy(() -> controllerComContexto(new EscopoEmpresaUseCase.ContextoMetricas(
                "E1", null, null, null)).consultar("EMP", janeiro, null, null))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        assertThatThrownBy(() -> controllerComContexto(new EscopoEmpresaUseCase.ContextoMetricas(
                null, "DEP", "DEP", null)).consultar("EMP", janeiro, null, null))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
        assertThatThrownBy(() -> controllerComContexto(new EscopoEmpresaUseCase.ContextoMetricas(
                null, null, null, "AUDITOR")).consultar("EMP", janeiro, null, null))
                .isInstanceOf(AcessoEmpresaNegadoException.class);
    }

    private static Banco novoBanco() {
        var dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE work_task_outcomes (
                  task_id VARCHAR(64) PRIMARY KEY, company_id VARCHAR(64), department_id VARCHAR(64),
                  employee_id VARCHAR(64), task_type VARCHAR(100), complexity VARCHAR(20),
                  completed_at TIMESTAMP, work_minutes INTEGER, approved BOOLEAN, data_origin VARCHAR(30))
                """);
        jdbc.execute("CREATE TABLE work_task_ai_usage (task_id VARCHAR(64), usage_id VARCHAR(64))");
        jdbc.execute("CREATE TABLE ai_usage_logs (usage_id VARCHAR(64), company_id VARCHAR(64), input_tokens BIGINT, output_tokens BIGINT)");
        jdbc.execute("CREATE TABLE auth_users (company_id VARCHAR(64), user_id VARCHAR(64), full_name VARCHAR(200))");
        var controller = new ResultadosTarefasController(JdbcClient.create(dataSource), escopoAdministrador());
        return new Banco(jdbc, controller);
    }

    private static ResultadosTarefasController controllerComContexto(
            EscopoEmpresaUseCase.ContextoMetricas contexto) {
        var banco = novoBanco();
        return new ResultadosTarefasController(JdbcClient.create(banco.jdbc().getDataSource()),
                escopo(contexto));
    }

    private static EscopoEmpresaUseCase escopoAdministrador() {
        return escopo(new EscopoEmpresaUseCase.ContextoMetricas(null, null, null, null));
    }

    private static EscopoEmpresaUseCase escopo(EscopoEmpresaUseCase.ContextoMetricas contexto) {
        return new EscopoEmpresaUseCase() {
            @Override public void exigirAcesso(String empresaId) { }
            @Override public ContextoMetricas exigirConsultaMetricas(String empresaId) {
                return contexto;
            }
        };
    }

    private record Banco(JdbcTemplate jdbc, ResultadosTarefasController controller) { }
}
