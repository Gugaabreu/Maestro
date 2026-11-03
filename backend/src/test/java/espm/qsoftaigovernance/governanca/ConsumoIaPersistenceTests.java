package espm.qsoftaigovernance.governanca;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.governanca.application.ConsultarConsumoIaUseCase;
import espm.qsoftaigovernance.governanca.application.ConsumoIaDuplicadoException;
import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;
import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaUseCase;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class ConsumoIaPersistenceTests {

    private static final LocalDateTime OCORRIDO_EM = LocalDateTime.of(2026, 4, 8, 11, 9, 7);

    @Autowired
    private RegistrarConsumoIaUseCase registrarConsumo;

    @Autowired
    private ConsultarConsumoIaUseCase consultarConsumo;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void prepararReferencias() {
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T31-C01', 'Empresa T3.1', 'Tecnologia', 'Pequena', 1)
                """);
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES ('T31-D01', 'T31-C01', 'Engenharia', 'engenharia')
                """);
        jdbcTemplate.update("""
                INSERT INTO employees (
                    employee_id, company_id, department_id, job_role_id, seniority,
                    hire_date, cost_center, active
                ) VALUES (
                    'T31-E01', 'T31-C01', 'T31-D01', ?, 'Pleno',
                    DATE '2026-01-01', 'CC-T31', TRUE
                )
                """, paraEmpresa(jdbcTemplate, "T31-C01"));
        jdbcTemplate.update("""
                INSERT INTO ai_tools (
                    ai_tool_id, tool_name, provider, tool_category, licensing_type
                ) VALUES ('T31-T01', 'Ferramenta T3.1', 'Provedor', 'Assistente', 'Corporativa')
                """);
        jdbcTemplate.update("""
                INSERT INTO ai_models (
                    model_id, ai_tool_id, model_name, model_family,
                    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens
                ) VALUES (
                    'T31-M01', 'T31-T01', 'Modelo T3.1', 'Família T3.1', 0.01000000, 0.02000000
                )
                """);
    }

    @Test
    void gravaEConsultaConsumoComAdaptadorJpa() {
        registrarConsumo.registrar(new RegistrarConsumoIaCommand(
                "T31-U01",
                OCORRIDO_EM,
                "T31-E01",
                "T31-C01",
                "T31-D01",
                "T31-T01",
                "T31-M01",
                "Extensão VSCode",
                18,
                1_526L,
                3_433L,
                BigDecimal.valueOf(261),
                "success",
                null,
                "CC-T31"
        ));
        registrarConsumo.registrar(new RegistrarConsumoIaCommand(
                "T31-U02",
                OCORRIDO_EM.plusHours(1),
                "T31-E01",
                "T31-C01",
                "T31-D01",
                "T31-T01",
                "T31-M01",
                "Extensão VSCode",
                2,
                100L,
                200L,
                null,
                "error",
                null,
                null
        ));

        entityManager.flush();
        entityManager.clear();

        var estatisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        var porId = consultarConsumo.consultarPorId("T31-C01", "T31-U01");
        assertThat(estatisticas.getPrepareStatementCount()).isOne();

        estatisticas.clear();
        var porPeriodo = consultarConsumo.consultarPorEmpresaEPeriodo(
                "T31-C01",
                OCORRIDO_EM.minusDays(1),
                OCORRIDO_EM.plusDays(1),
                0,
                1
        );
        assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(2);

        estatisticas.clear();
        var segundaPagina = consultarConsumo.consultarPorEmpresaEPeriodo(
                "T31-C01",
                OCORRIDO_EM.minusDays(1),
                OCORRIDO_EM.plusDays(1),
                1,
                1
        );
        assertThat(estatisticas.getPrepareStatementCount()).isEqualTo(2);

        assertThat(porId).isPresent();
        assertThat(porId.orElseThrow().tokensSaida()).isEqualTo(3_433L);
        assertThat(consultarConsumo.consultarPorId("OUTRA-EMPRESA", "T31-U01")).isEmpty();
        assertThat(porPeriodo.itens()).extracting("id").containsExactly("T31-U01");
        assertThat(porPeriodo.totalElementos()).isEqualTo(2);
        assertThat(porPeriodo.totalPaginas()).isEqualTo(2);
        assertThat(segundaPagina.itens()).extracting("id").containsExactly("T31-U02");
        assertThat(segundaPagina.itens()).singleElement().satisfies(consumo -> {
            assertThat(consumo.latenciaMs()).isNull();
            assertThat(consumo.centroCusto()).isNull();
        });
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ai_usage_logs WHERE usage_id IN ('T31-U01', 'T31-U02')",
                Integer.class
        )).isEqualTo(2);
    }

    @Test
    void traduzViolacaoDeChavePrimariaParaErroDeNegocio() {
        var comando = new RegistrarConsumoIaCommand(
                "T31-U-DUPLICADO",
                OCORRIDO_EM,
                "T31-E01",
                "T31-C01",
                "T31-D01",
                "T31-T01",
                "T31-M01",
                "Gateway de IA",
                1,
                10L,
                20L,
                BigDecimal.TEN,
                "success",
                null,
                "CC-T31"
        );

        registrarConsumo.registrar(comando);

        assertThatThrownBy(() -> registrarConsumo.registrar(comando))
                .isInstanceOf(ConsumoIaDuplicadoException.class)
                .hasMessage("Já existe um consumo de IA com o identificador T31-U-DUPLICADO");
    }
}
