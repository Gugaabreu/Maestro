package espm.qsoftaigovernance.governanca;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.governanca.application.ConsultarConsumoIaUseCase;
import espm.qsoftaigovernance.governanca.application.ConsumoIaDuplicadoException;
import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;
import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaUseCase;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("dev")
@Transactional
class ConsumoIaPostgreSqlIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RegistrarConsumoIaUseCase registrarConsumo;

    @Autowired
    private ConsultarConsumoIaUseCase consultarConsumo;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persisteEConsultaConsumoPaginadoNoPostgreSql() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName()).isEqualTo("PostgreSQL");
        }

        var sufixo = UUID.randomUUID().toString().substring(0, 8);
        var empresaId = "PG-C-" + sufixo;
        var departamentoId = "PG-D-" + sufixo;
        var colaboradorId = "PG-E-" + sufixo;
        var ferramentaId = "PG-T-" + sufixo;
        var modeloId = "PG-M-" + sufixo;
        var consumoId = "PG-U-" + sufixo;
        var ocorridoEm = LocalDateTime.of(2026, 9, 2, 9, 30);

        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                """, empresaId, "Empresa PostgreSQL " + sufixo);
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES (?, ?, ?, LOWER(?))
                """, departamentoId, empresaId, "Departamento " + sufixo, "Departamento " + sufixo);
        jdbcTemplate.update("""
                INSERT INTO employees (
                    employee_id, company_id, department_id, job_role_id, seniority,
                    hire_date, cost_center, active
                ) VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', 'CC-PG', TRUE)
                """, colaboradorId, empresaId, departamentoId, paraEmpresa(jdbcTemplate, empresaId));
        jdbcTemplate.update("""
                INSERT INTO ai_tools (
                    ai_tool_id, tool_name, provider, tool_category, licensing_type
                ) VALUES (?, ?, ?, 'Assistente', 'Corporativa')
                """, ferramentaId, "Ferramenta " + sufixo, "Provedor " + sufixo);
        jdbcTemplate.update("""
                INSERT INTO ai_models (
                    model_id, ai_tool_id, model_name, model_family,
                    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens
                ) VALUES (?, ?, ?, 'Família PG', 0.01000000, 0.02000000)
                """, modeloId, ferramentaId, "Modelo " + sufixo);

        var comando = new RegistrarConsumoIaCommand(
                consumoId,
                ocorridoEm,
                colaboradorId,
                empresaId,
                departamentoId,
                ferramentaId,
                modeloId,
                "Gateway de IA",
                1,
                120L,
                80L,
                null,
                "error",
                null,
                null
        );
        registrarConsumo.registrar(comando);

        var pagina = consultarConsumo.consultarPorEmpresaEPeriodo(
                empresaId,
                ocorridoEm.minusHours(1),
                ocorridoEm.plusHours(1),
                0,
                20
        );

        assertThat(pagina.itens()).singleElement()
                .satisfies(consumo -> {
                    assertThat(consumo.id()).isEqualTo(consumoId);
                    assertThat(consumo.status()).isEqualTo("error");
                    assertThat(consumo.latenciaMs()).isNull();
                    assertThat(consumo.centroCusto()).isNull();
                });
        assertThat(pagina.totalElementos()).isOne();

        entityManager.clear();
        assertThatThrownBy(() -> registrarConsumo.registrar(comando))
                .isInstanceOf(ConsumoIaDuplicadoException.class)
                .hasMessage("Já existe um consumo de IA com o identificador " + consumoId);
    }
}
