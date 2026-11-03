package espm.qsoftaigovernance.metricas;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("dev")
@Transactional
class MetricasSegurancaPostgreSqlIT {

    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ConsultarMetricasSegurancaUseCase metricas;

    @Test
    void calculaMet09EMet10ComDenyByDefaultNoPostgreSql() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }

        var sufixo = UUID.randomUUID().toString().substring(0, 8);
        var empresa = "PG-MET-C-" + sufixo;
        var departamentoPermitido = "PG-MET-D1-" + sufixo;
        var departamentoBloqueado = "PG-MET-D2-" + sufixo;
        var funcionarioPermitido = "PG-MET-E1-" + sufixo;
        var funcionarioBloqueado = "PG-MET-E2-" + sufixo;
        var ferramenta = "PG-MET-T-" + sufixo;
        var modelo = "PG-MET-M-" + sufixo;

        jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Pequena', 2)",
                empresa, "Empresa métricas " + sufixo);
        inserirDepartamento(departamentoPermitido, empresa, "Permitido " + sufixo);
        inserirDepartamento(departamentoBloqueado, empresa, "Bloqueado " + sufixo);
        inserirFuncionario(funcionarioPermitido, empresa, departamentoPermitido);
        inserirFuncionario(funcionarioBloqueado, empresa, departamentoBloqueado);
        jdbc.update("INSERT INTO ai_tools VALUES (?, ?, ?, 'IA', 'Uso')",
                ferramenta, "Ferramenta " + sufixo, "Fornecedor " + sufixo);
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, ?, 'Família', 0, 0)",
                modelo, ferramenta, "Modelo " + sufixo);
        jdbc.update("""
                INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                VALUES (?, ?, 'Aprovado', DATE '2026-06-01')
                """, empresa, ferramenta);
        var aprovacao = jdbc.queryForObject("""
                SELECT approved_ai_tool_id FROM approved_ai_tools
                WHERE company_id = ? AND ai_tool_id = ?
                """, Long.class, empresa, ferramenta);
        jdbc.update("""
                INSERT INTO approved_ai_tool_departments
                    (approved_ai_tool_id, company_id, department_id)
                VALUES (?, ?, ?)
                """, aprovacao, empresa, departamentoPermitido);

        inserirUso("PG-MET-U1-" + sufixo, empresa, funcionarioPermitido,
                departamentoPermitido, ferramenta, modelo, 80);
        inserirUso("PG-MET-U2-" + sufixo, empresa, funcionarioBloqueado,
                departamentoBloqueado, ferramenta, modelo, 20);
        inserirEvento("PG-MET-S1-" + sufixo, empresa, funcionarioBloqueado, ferramenta);
        inserirEvento("PG-MET-S2-" + sufixo, empresa, funcionarioBloqueado, ferramenta);

        var resultado = metricas.consultar(empresa, new ConsultaMetricasSeguranca(
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, null
        ));

        assertThat(resultado.met09().chamadasTotais()).isEqualTo(100);
        assertThat(resultado.met09().chamadasForaPolitica()).isEqualTo(20);
        assertThat(resultado.met09().valor()).isEqualByComparingTo("20.00000000");
        assertThat(resultado.met09().evidencias())
                .extracting("regraAplicada")
                .containsExactly("PERMITIDO", "DEPARTAMENTO_NAO_PERMITIDO");
        assertThat(resultado.met10().eventos()).isEqualTo(2);
        assertThat(resultado.met10().valor()).isEqualByComparingTo("200.00000000");

        jdbc.update("""
                INSERT INTO security_events (event_id, company_id, employee_id, department_id,
                                             occurred_at, ai_tool_id, event_type, severity,
                                             policy_id, action_taken)
                VALUES (?, ?, ?, NULL, TIMESTAMP '2026-07-12 10:00:00', ?,
                        'Bloqueio', 'Alta', 'POL-PG-LEGACY', 'Bloqueado')
                """, "PG-MET-S3-" + sufixo, empresa, funcionarioBloqueado, ferramenta);

        var departamentoComLegado = metricas.consultar(empresa, new ConsultaMetricasSeguranca(
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), null, departamentoBloqueado
        ));
        assertThat(departamentoComLegado.met10().eventos()).isEqualTo(2);
        assertThat(departamentoComLegado.met10().valor()).isNull();
        assertThat(departamentoComLegado.met10().status())
                .isEqualTo(espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.StatusCalculo.INDISPONIVEL);
        assertThat(departamentoComLegado.met10().cobertura().completa()).isFalse();
        assertThat(departamentoComLegado.met10().cobertura().total()).isEqualTo(2);
    }

    private void inserirDepartamento(String id, String empresa, String nome) {
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, ?, LOWER(?))
                """, id, empresa, nome, nome);
    }

    private void inserirFuncionario(String id, String empresa, String departamento) {
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                       hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', 'CC', TRUE)
                """, id, empresa, departamento, paraEmpresa(jdbc, empresa));
    }

    private void inserirUso(String id, String empresa, String funcionario, String departamento,
                            String ferramenta, String modelo, int chamadas) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                                           ai_tool_id, model_id, application, request_count, input_tokens,
                                           output_tokens, latency_ms, request_status, cost_center)
                VALUES (?, TIMESTAMP '2026-07-10 12:00:00', ?, ?, ?, ?, ?, 'App', ?, 10, 5, 100,
                        'success', 'CC')
                """, id, funcionario, empresa, departamento, ferramenta, modelo, chamadas);
    }

    private void inserirEvento(String id, String empresa, String funcionario, String ferramenta) {
        jdbc.update("""
                INSERT INTO security_events (event_id, company_id, employee_id, department_id,
                                             occurred_at, ai_tool_id,
                                             event_type, severity, policy_id, action_taken)
                SELECT ?, ?, ?, department_id, TIMESTAMP '2026-07-11 10:00:00', ?,
                       'Bloqueio', 'Alta', 'POL-PG', 'Bloqueado'
                FROM employees WHERE company_id = ? AND employee_id = ?
                """, id, empresa, funcionario, ferramenta, empresa, funcionario);
    }
}
