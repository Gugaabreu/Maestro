package espm.qsoftaigovernance.metricas;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.metricas.application.ConsultaRanking;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.PesosRanking;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import espm.qsoftaigovernance.metricas.application.spi.PesosRankingRepository;
import espm.qsoftaigovernance.metricas.application.spi.RankingMetricasRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RankingMetricasPersistenceTests {
    @Autowired RankingMetricasRepository repository;
    @Autowired MetricasMvpRepository metricasMvpRepository;
    @Autowired PesosRankingRepository pesosRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void consultaVaziaComFiltroDeDepartamentoMantemEscopoNoSql() {
        var itens = repository.listar("EMP-INEXISTENTE", new ConsultaRanking(
                LocalDateTime.of(2026, 7, 1, 0, 0),
                LocalDateTime.of(2026, 8, 1, 0, 0), "DEP-1"
        ));

        assertThat(itens).isEmpty();
    }

    @Test
    void calculaMetricasConhecidasPorColaboradorSemMisturarOutroTenant() {
        inserirEstrutura("RANK-C1", "RANK-D1", "RANK-E1", "RANK-T", "RANK-M");
        inserirEstrutura("RANK-C2", "RANK-D2", "RANK-E2", "RANK-T2", "RANK-M2");
        inserirFuncionario("RANK-C1", "RANK-D1", "RANK-GESTOR");
        inserirUsuario("RANK-C1", "RANK-GESTOR", "MANAGER");
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES (?, ?, ?, ?)",
                "RANK-D3", "RANK-C1", "RANK-D3", "rank-d3");
        inserirFuncionario("RANK-C1", "RANK-D3", "RANK-E3");
        aprovar("RANK-C1", "RANK-D1", "RANK-T");
        aprovar("RANK-C2", "RANK-D2", "RANK-T2");
        inserirUso("RANK-U1", "RANK-C1", "RANK-D1", "RANK-E1", "RANK-T", "RANK-M", 2, 21, 10, " success ");
        inserirUso("RANK-UG", "RANK-C1", "RANK-D1", "RANK-GESTOR", "RANK-T", "RANK-M", 1, 50, 10, "success");
        inserirUso("RANK-U3", "RANK-C1", "RANK-D3", "RANK-E3", "RANK-T", "RANK-M", 1, 40, 10, "success");
        inserirUso("RANK-U2", "RANK-C2", "RANK-D2", "RANK-E2", "RANK-T2", "RANK-M2", 1, 99, 1, "error");

        var itens = repository.listar("RANK-C1", new ConsultaRanking(
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0), "RANK-D1"));

        assertThat(itens).singleElement().satisfies(item -> {
            assertThat(item.funcionarioId()).isEqualTo("RANK-E1");
            assertThat(item.met03()).isEqualByComparingTo("15.5");
            assertThat(item.met04()).isEqualByComparingTo("100");
            assertThat(item.met09()).isEqualByComparingTo("0");
            assertThat(item.met03Completa()).isTrue();
            assertThat(item.met04Completa()).isTrue();
            assertThat(item.met09Completa()).isTrue();
        });
        var resumoOficial = metricasMvpRepository.resumir("RANK-C1", new ConsultaMetricasSeguranca(
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0),
                null, "RANK-D1", "RANK-E1"));
        assertThat(resumoOficial.chamadas()).isEqualTo(2);
        assertThat(resumoOficial.chamadasComSucesso()).isEqualTo(2);
    }

    @Test
    void preservaAusenciaDeUsoEStatusOuPoliticaIncompletosSemTransformarEmIndicadorElegivel() {
        inserirEstrutura("RANK-C-PARCIAL", "RANK-D-PARCIAL", "RANK-E-SEM-USO", "RANK-T-PARCIAL", "RANK-M-PARCIAL");
        inserirFuncionario("RANK-C-PARCIAL", "RANK-D-PARCIAL", "RANK-E-PARCIAL");
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                    ai_tool_id, model_id, application, request_count, input_tokens, output_tokens,
                    latency_ms, request_status, cost_center)
                VALUES ('RANK-U-PARCIAL', TIMESTAMP '2026-07-10 12:00:00', 'RANK-E-PARCIAL',
                    'RANK-C-PARCIAL', 'RANK-D-PARCIAL', 'RANK-T-PARCIAL', 'RANK-M-PARCIAL', 'App',
                    1, 0, 0, 100, '', 'CC')
                """);

        var itens = repository.listar("RANK-C-PARCIAL", new ConsultaRanking(
                LocalDateTime.of(2026, 7, 1, 0, 0), LocalDateTime.of(2026, 8, 1, 0, 0), "RANK-D-PARCIAL"));

        assertThat(itens).extracting(RankingMetricasRepository.MetricasColaborador::funcionarioId)
                .containsExactly("RANK-E-PARCIAL", "RANK-E-SEM-USO");
        assertThat(itens).filteredOn(item -> item.funcionarioId().equals("RANK-E-SEM-USO"))
                .singleElement().satisfies(item -> {
                    assertThat(item.met03()).isNull();
                    assertThat(item.met04()).isNull();
                    assertThat(item.met09()).isNull();
                    assertThat(item.met03Completa()).isFalse();
                    assertThat(item.met04Completa()).isFalse();
                    assertThat(item.met09Completa()).isFalse();
                });
        assertThat(itens).filteredOn(item -> item.funcionarioId().equals("RANK-E-PARCIAL"))
                .singleElement().satisfies(item -> {
                    assertThat(item.met03Completa()).isTrue();
                    assertThat(item.met04Completa()).isFalse();
                    assertThat(item.met09Completa()).isFalse();
                });
    }

    @Test
    void persisteAtualizaEIsolaPesosPorEmpresa() {
        inserirEmpresa("RANK-P1");
        inserirEmpresa("RANK-P2");
        pesosRepository.salvar("RANK-P1", new PesosRanking(1, 2, 3, true));
        pesosRepository.salvar("RANK-P2", new PesosRanking(4, 5, 1, true));
        pesosRepository.salvar("RANK-P1", new PesosRanking(5, 4, 3, true));

        assertThat(pesosRepository.consultar("RANK-P1"))
                .contains(new PesosRanking(5, 4, 3, true));
        assertThat(pesosRepository.consultar("RANK-P2"))
                .contains(new PesosRanking(4, 5, 1, true));
        assertThat(pesosRepository.consultar("RANK-INEXISTENTE")).isEmpty();
    }

    @Test
    void localizaSomenteODepartamentoDoColaboradorAtivoNaEmpresa() {
        inserirEstrutura("RANK-DEP-C", "RANK-DEP-D", "RANK-DEP-E", "RANK-DEP-T", "RANK-DEP-M");

        assertThat(repository.departamentoDoColaborador("RANK-DEP-C", "RANK-DEP-E"))
                .contains("RANK-DEP-D");
        assertThat(repository.departamentoDoColaborador("RANK-DEP-C", "INEXISTENTE")).isEmpty();
        assertThat(repository.departamentoDoColaborador("OUTRA-EMP", "RANK-DEP-E")).isEmpty();
        jdbc.update("UPDATE employees SET active = FALSE WHERE company_id = ? AND employee_id = ?",
                "RANK-DEP-C", "RANK-DEP-E");
        assertThat(repository.departamentoDoColaborador("RANK-DEP-C", "RANK-DEP-E")).isEmpty();
    }

    private void inserirEstrutura(String empresa, String departamento, String funcionario, String ferramenta, String modelo) {
        inserirEmpresa(empresa);
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES (?, ?, ?, ?)",
                departamento, empresa, departamento, departamento.toLowerCase());
        inserirFuncionario(empresa, departamento, funcionario);
        jdbc.update("INSERT INTO ai_tools VALUES (?, ?, 'Fornecedor', 'IA', 'Uso')", ferramenta, ferramenta);
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, ?, 'Familia', 0, 0)", modelo, ferramenta, modelo);
    }

    private void inserirFuncionario(String empresa, String departamento, String funcionario) {
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', 'CC', TRUE)
                """, funcionario, empresa, departamento, paraEmpresa(jdbc, empresa));
    }

    private void inserirUsuario(String empresa, String funcionario, String papel) {
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
                VALUES (?, ?, ?, 'hash', TRUE, ?, ?)
                """, funcionario, empresa, funcionario.toLowerCase() + "@example.com", papel, funcionario);
    }

    private void aprovar(String empresa, String departamento, String ferramenta) {
        jdbc.update("INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date) VALUES (?, ?, 'Aprovado', DATE '2026-06-01')",
                empresa, ferramenta);
        var aprovacao = jdbc.queryForObject("SELECT approved_ai_tool_id FROM approved_ai_tools WHERE company_id = ? AND ai_tool_id = ?",
                Long.class, empresa, ferramenta);
        jdbc.update("INSERT INTO approved_ai_tool_departments (approved_ai_tool_id, company_id, department_id) VALUES (?, ?, ?)",
                aprovacao, empresa, departamento);
    }

    private void inserirUso(String uso, String empresa, String departamento, String funcionario,
                            String ferramenta, String modelo, int chamadas, long entrada, long saida, String status) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                    ai_tool_id, model_id, application, request_count, input_tokens, output_tokens,
                    latency_ms, request_status, cost_center)
                VALUES (?, TIMESTAMP '2026-07-10 12:00:00', ?, ?, ?, ?, ?, 'App', ?, ?, ?, 100, ?, 'CC')
                """, uso, funcionario, empresa, departamento, ferramenta, modelo, chamadas, entrada, saida, status);
    }

    private void inserirEmpresa(String empresa) {
        jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Media', 1)", empresa, empresa);
    }
}
