package espm.qsoftaigovernance.database;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import jakarta.persistence.EntityManagerFactory;
import espm.qsoftaigovernance.organizacao.application.EstruturaOrganizacionalUseCase;
import espm.qsoftaigovernance.ingestao.infrastructure.HistoricoImportacaoJdbcService;
import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase;
import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.RegistrarBloqueioIaUseCase;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("postgresql-schema")
class PostgreSqlSchemaIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private EstruturaOrganizacionalUseCase estruturaOrganizacional;

    @Autowired
    private CatalogoModelosUseCase catalogoModelos;

    @Autowired
    private RegistrarBloqueioIaUseCase registrarBloqueioIa;

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String usuario;

    @Value("${spring.datasource.password}")
    private String senha;

    @Test
    @Transactional
    void persisteEValidaCatalogoOperacionalNoPostgreSql() {
        var sufixo = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        var empresaId = "PG-CAT-" + sufixo;
        var ferramentaId = "PG-TOOL-" + sufixo;
        var modeloId = "PG-MODEL-" + sufixo;
        jdbcTemplate.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                """, empresaId, "Empresa catálogo " + sufixo);
        jdbcTemplate.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES (?, ?, 'openai', 'Assistente', 'Corporativa')
                """, ferramentaId, "Ferramenta catálogo " + sufixo);
        jdbcTemplate.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family,
                    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens)
                VALUES (?, ?, ?, 'GPT', 0.001, 0.002)
                """, modeloId, ferramentaId, "modelo-" + sufixo);

        var criado = catalogoModelos.cadastrar(
                empresaId, ferramentaId, modeloId, CatalogoModelosUseCase.Status.AUTORIZADO);
        assertThat(criado.status()).isEqualTo(CatalogoModelosUseCase.Status.AUTORIZADO);
        catalogoModelos.exigirAutorizado(
                empresaId, ferramentaId, modeloId, "OPENAI", "modelo-" + sufixo);

        catalogoModelos.atualizar(
                empresaId, ferramentaId, modeloId, CatalogoModelosUseCase.Status.BLOQUEADO);
        assertThatThrownBy(() -> catalogoModelos.exigirAutorizado(
                empresaId, ferramentaId, modeloId, "openai", "modelo-" + sufixo))
                .isInstanceOf(espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException.class);
    }

    @Test
    void instalaRestricoesDeAprendizadoNoPostgreSql() {
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '40' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(definicaoIndice("learning_techniques", "uk_learning_techniques_active"))
                .contains("CREATE UNIQUE INDEX", "(code)", " WHERE ");
        assertThat(definicaoIndice("learning_offers", "uk_learning_offers_open_period"))
                .contains("CREATE UNIQUE INDEX", "(company_id, employee_id, lesson_id, period)", " WHERE ",
                        "'OFERECIDA'", "'INICIADA'");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT pg_get_constraintdef(oid) FROM pg_constraint
                WHERE conrelid = 'public.learning_trigger_rules'::regclass AND conname = 'ck_learning_trigger_type'
                """, String.class)).contains("'OCORRENCIA'", "'INDICADOR'", "'TELA'").doesNotContain("'PEDIDO'");
    }

    @Test
    void ativaGatilhosDosPaineisDeGestorEAdministrador() {
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '48' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || r.trigger_type
                FROM learning_trigger_rules r JOIN learning_techniques t ON t.technique_id = r.technique_id
                WHERE r.active AND r.company_id IS NULL AND t.active
                """, String.class)).containsExactlyInAnyOrder(
                "ML-P01:OCORRENCIA", "ML-G01:TELA", "ML-I01:TELA", "ML-I02:OCORRENCIA");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM learning_trigger_rules
                WHERE rule_id = CAST('1f76a3de-3020-417e-bb35-6c3b908e8770' AS UUID)
                   OR rule_id = CAST('0f5ae3e0-6f3b-4494-9acd-b9af8e7772a1' AS UUID)
                   OR rule_id = CAST('2958472b-6218-48e4-a7a8-1d512672e8f2' AS UUID)
                """, Integer.class)).isEqualTo(3);
    }

    @Test
    void publicaLicoesRevisadasNosPapeisAutorizados() {
        var versao = "2026-11-21.1";
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE version = '43' AND script = 'V43__learning_seed_corpus.sql' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || l.role
                FROM learning_techniques t JOIN learning_lessons l ON l.technique_id = t.technique_id
                WHERE t.corpus_version = ? AND l.origin = 'CURADA' AND l.corpus_version = t.corpus_version
                """, String.class, versao)).containsExactlyInAnyOrder(
                "ML-I02:TENANT_ADMIN", "ML-P01:COLLABORATOR", "ML-P01:MANAGER", "ML-P04:COLLABORATOR");
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code
                FROM learning_techniques t JOIN learning_corpus_entries c ON c.technique_id = t.technique_id
                WHERE t.corpus_version = ? AND c.entry_type = 'METADADOS_CORPUS'
                  AND (CAST(c.content AS jsonb)->'revisao'->>'aprovada') = 'true'
                """, String.class, versao)).containsExactlyInAnyOrder("ML-I02", "ML-P01", "ML-P04");
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || r.trigger_type
                FROM learning_techniques t JOIN learning_trigger_rules r ON r.technique_id = t.technique_id
                WHERE t.corpus_version = ? AND r.active
                """, String.class, versao)).containsExactlyInAnyOrder(
                "ML-P01:OCORRENCIA", "ML-I02:OCORRENCIA");
    }

    @Test
    void publicaSegundoLoteCuradoComRevisaoEPerfisCorretos() {
        var versao = "2026-11-21.2";
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE version = '44' AND script = 'V44__learning_seed_corpus.sql' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || l.role
                FROM learning_techniques t JOIN learning_lessons l
                     ON l.technique_id = t.technique_id AND l.corpus_version = t.corpus_version
                JOIN learning_corpus_entries c
                     ON c.technique_id = t.technique_id AND c.corpus_version = t.corpus_version
                WHERE t.corpus_version = ? AND c.entry_type = 'METADADOS_CORPUS' AND l.origin = 'CURADA'
                  AND (CAST(c.content AS jsonb)->'revisao'->>'aprovada') = 'true'
                """, String.class, versao)).containsExactlyInAnyOrder(
                "ML-G01:COLLABORATOR", "ML-G01:MANAGER", "ML-G01:TENANT_ADMIN",
                "ML-G02:COLLABORATOR", "ML-G02:MANAGER", "ML-G03:MANAGER", "ML-G03:TENANT_ADMIN",
                "ML-I01:MANAGER", "ML-I01:TENANT_ADMIN", "ML-I03:TENANT_ADMIN",
                "ML-P06:COLLABORATOR", "ML-P07:COLLABORATOR");
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || r.trigger_type
                FROM learning_trigger_rules r JOIN learning_techniques t ON t.technique_id = r.technique_id
                WHERE t.corpus_version = ? AND r.active
                """, String.class, versao)).containsExactly("ML-G01:TELA", "ML-I01:TELA");
    }

    @Test
    void publicaUltimasLicoesCuradasPorPedidoNosPerfisCorretos() {
        var versao = "2026-11-22.1";
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE version = '45' AND script = 'V45__learning_seed_corpus.sql' AND success = TRUE
                """, Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForList("""
                SELECT t.code || ':' || l.role
                FROM learning_techniques t JOIN learning_lessons l
                     ON l.technique_id = t.technique_id AND l.corpus_version = t.corpus_version
                JOIN learning_corpus_entries c
                     ON c.technique_id = t.technique_id AND c.corpus_version = t.corpus_version
                WHERE t.corpus_version = ? AND c.entry_type = 'METADADOS_CORPUS' AND l.origin = 'CURADA'
                  AND (CAST(c.content AS jsonb)->'revisao'->>'aprovada') = 'true'
                  AND (CAST(c.content AS jsonb)->'gatilho'->>'tipo') = 'PEDIDO'
                """, String.class, versao)).containsExactlyInAnyOrder(
                "ML-P02:COLLABORATOR", "ML-P02:MANAGER", "ML-P03:COLLABORATOR",
                "ML-P03:MANAGER", "ML-P05:COLLABORATOR");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM learning_trigger_rules r JOIN learning_techniques t ON t.technique_id = r.technique_id
                WHERE t.corpus_version = ?
                """, Integer.class, versao)).isZero();
    }

    @Test
    void provisionaGeracaoDoAprendizadoNoTenantDaPlataforma() {
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auth_users u JOIN employees e
                     ON e.employee_id = u.user_id AND e.company_id = u.company_id
                WHERE u.company_id = 'MAESTRO' AND u.user_id = 'MAESTRO-APRENDIZADO'
                  AND u.access_role = 'COLLABORATOR' AND NOT u.active AND NOT e.active
                """, Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM demo_tenants WHERE company_id = 'MAESTRO'
                """, Integer.class)).isZero();

        catalogoModelos.exigirAutorizado("MAESTRO", "T13", "M20", "OpenAI", "gpt-4o-mini");
    }

    @Test
    @Transactional
    void registraMetadadosDoAtorTecnicoSomenteNaPlataforma() {
        registrarBloqueioIa.registrarBloqueio(
                new ContextoUsoIa("MAESTRO", "MAESTRO-APRENDIZADO", CategoriaRisco.BAIXO),
                "OpenAI", "gpt-4o-mini");

        assertThat(jdbcTemplate.queryForList("""
                SELECT company_id FROM ai_gateway_usage_metadata
                WHERE user_id = 'MAESTRO-APRENDIZADO' AND model = 'gpt-4o-mini' AND status = 'BLOQUEADA'
                """, String.class)).isNotEmpty().containsOnly("MAESTRO");
    }

    private String definicaoIndice(String tabela, String indice) {
        return jdbcTemplate.queryForObject("""
                SELECT indexdef FROM pg_indexes
                WHERE schemaname = 'public' AND tablename = ? AND indexname = ?
                """, String.class, tabela, indice);
    }

    @Test
    void aplicaMigrationEValidaEsquemaFisicoNoPostgreSql() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductName())
                    .isEqualTo("PostgreSQL");
        }

        var tabelasObrigatorias = jdbcTemplate.query("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                  AND table_name IN ('companies', 'departments', 'job_roles', 'employees', 'auth_users',
                      'import_batches', 'import_file_idempotency', 'import_attempt_history',
                      'authorized_ai_models', 'ai_governance_policies', 'ai_governance_alerts',
                      'ai_usage_feedback')
                """, (resultado, linha) -> resultado.getString(1));

        var chavesEstrangeirasObrigatorias = jdbcTemplate.query("""
                SELECT constraint_name
                FROM information_schema.table_constraints
                WHERE constraint_schema = 'public'
                  AND constraint_type = 'FOREIGN KEY'
                  AND constraint_name IN ('fk_employees_company', 'fk_employees_department',
                      'fk_employees_job_role', 'fk_auth_users_employee',
                      'fk_authorized_ai_models_company', 'fk_authorized_ai_models_model',
                      'fk_ai_governance_policies_company', 'fk_ai_governance_policies_model',
                      'fk_ai_governance_alerts_user', 'fk_ai_governance_alerts_policy',
                      'fk_ai_usage_feedback_usage')
                """, (resultado, linha) -> resultado.getString(1));

        var migrationsAplicadas = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version IN (
                    '1', '2', '3', '4', '5', '6', '7', '8', '9', '10', '11', '12', '13', '14', '15', '16', '17', '18', '19', '20', '21', '22'
                )
                  AND success = TRUE
                """, Integer.class);

        var colunasOpcionais = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND is_nullable = 'YES'
                  AND (table_name, column_name) IN (
                      ('employees', 'cost_center'),
                      ('ai_usage_logs', 'latency_ms'),
                      ('ai_usage_logs', 'cost_center'),
                      ('pull_requests', 'review_count')
                  )
                """, Integer.class);
        var migrationMet11 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history WHERE version = '32' AND success = TRUE
                """, Integer.class);

        assertThat(tabelasObrigatorias).containsExactlyInAnyOrder(
                "companies", "departments", "job_roles", "employees", "auth_users",
                "import_batches", "import_file_idempotency", "import_attempt_history",
                "authorized_ai_models", "ai_governance_policies", "ai_governance_alerts", "ai_usage_feedback"
        );
        assertThat(chavesEstrangeirasObrigatorias).containsExactlyInAnyOrder(
                "fk_employees_company", "fk_employees_department",
                "fk_employees_job_role", "fk_auth_users_employee",
                "fk_authorized_ai_models_company", "fk_authorized_ai_models_model",
                "fk_ai_governance_policies_company", "fk_ai_governance_policies_model",
                "fk_ai_governance_alerts_user", "fk_ai_governance_alerts_policy", "fk_ai_usage_feedback_usage"
        );
        assertThat(migrationsAplicadas).isEqualTo(22);
        assertThat(colunasOpcionais).isEqualTo(4);
        assertThat(migrationMet11).isOne();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE version = '33' AND success = TRUE", Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM pg_trigger WHERE tgname = 'trg_employee_membership_change' AND NOT tgisinternal", Integer.class)).isOne();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'employees'
                  AND column_name = 'job_role_id' AND is_nullable = 'NO'
                """, Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'employees'
                  AND column_name = 'job_role'
                """, Integer.class)).isZero();

        var colunasAlertasV22 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'ai_governance_alerts'
                  AND column_name IN ('severity', 'department_id', 'alert_status', 'acknowledged_at', 'acknowledged_by',
                                      'resolved_at', 'resolved_by', 'resolution_note')
                """, Integer.class);
        var restricoesAlertasV22 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE constraint_schema = 'public' AND table_name = 'ai_governance_alerts'
                  AND constraint_name IN ('ck_ai_governance_alerts_severity',
                                          'ck_ai_governance_alerts_status', 'fk_ai_governance_alerts_department',
                                          'ck_ai_governance_alerts_acknowledgement')
                """, Integer.class);
        assertThat(colunasAlertasV22).isEqualTo(8);
        assertThat(restricoesAlertasV22).isEqualTo(4);
        assertThat(entityManagerFactory.getMetamodel().getEntities())
                .extracting(entidade -> entidade.getJavaType().getSimpleName())
                .contains("EmpresaJpaEntity", "DepartamentoJpaEntity", "CargoJpaEntity",
                        "ColaboradorJpaEntity", "UsuarioAutenticacaoJpaEntity");

        var restricoesDaV11 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.table_constraints
                WHERE constraint_schema = 'public'
                  AND (table_name, constraint_name, constraint_type) IN (
                      ('departments', 'ck_departments_name_normalized', 'CHECK'),
                      ('departments', 'uk_departments_company_name_normalized', 'UNIQUE'),
                      ('job_roles', 'ck_job_roles_name_normalized', 'CHECK'),
                      ('job_roles', 'uk_job_roles_company_name_normalized', 'UNIQUE')
                  )
                """, Integer.class);
        assertThat(restricoesDaV11).isEqualTo(4);

        var colunasDaV16 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND (table_name, column_name) IN (
                      ('import_batches', 'processing_version'),
                      ('import_batches', 'previous_batch_id'),
                      ('import_batches', 'duplicate_of_batch_id')
                  )
                """, Integer.class);
        var restricoesDaV16 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM information_schema.table_constraints
                WHERE constraint_schema = 'public'
                  AND constraint_name IN (
                      'fk_import_batches_previous', 'fk_import_batches_duplicate',
                      'uk_import_batches_previous', 'ck_import_batches_lineage',
                      'uk_import_file_idempotency_batch'
                  )
                """, Integer.class);
        assertThat(colunasDaV16).isEqualTo(3);
        assertThat(restricoesDaV16).isEqualTo(5);
    }

    @Test
    @Transactional
    void rejeitaRestricaoDeQuantidadeNegativa() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T21-INVALID', 'Empresa Inválida', 'Tecnologia', 'Pequena', -1)
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void rejeitaDepartamentoDeOutraEmpresa() {
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T21-A', 'Empresa A', 'Tecnologia', 'Pequena', 1)
                """);
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T21-B', 'Empresa B', 'Tecnologia', 'Pequena', 1)
                """);
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES ('T21-B-D01', 'T21-B', 'Engenharia', 'engenharia')
                """);

        var cargoId = paraEmpresa(jdbcTemplate, "T21-A");

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO employees (
                    employee_id,
                    company_id,
                    department_id,
                    job_role_id,
                    seniority,
                    hire_date,
                    cost_center,
                    active
                ) VALUES (
                    'T21-A-E01',
                    'T21-A',
                    'T21-B-D01',
                    ?,
                    'Pleno',
                    DATE '2026-01-01',
                    'CC-T21-A',
                    TRUE
                )
                """, cargoId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void rejeitaNomeNormalizadoIncorretoNoPostgreSql() {
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T21-NORM-C', 'Empresa normalizacao', 'Tecnologia', 'Pequena', 1)
                """);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES ('T21-NORM-D', 'T21-NORM-C', 'Engenharia', 'valor-incorreto')
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void rejeitaNomeComOutraCapitalizacaoNoPostgreSql() {
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES ('T21-DUP-C', 'Empresa duplicidade', 'Tecnologia', 'Pequena', 1)
                """);
        jdbcTemplate.update("""
                INSERT INTO job_roles (
                    job_role_id, company_id, job_role_name, job_role_name_normalized
                ) VALUES ('T21-DUP-R1', 'T21-DUP-C', 'Pessoa QA', 'pessoa qa')
                """);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO job_roles (
                    job_role_id, company_id, job_role_name, job_role_name_normalized
                ) VALUES ('T21-DUP-R2', 'T21-DUP-C', 'PESSOA QA', 'pessoa qa')
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void normalizaNomeUnicodeComoOJavaNoPostgreSql() {
        var nomeDepartamento = "\u0130caro";
        var nomeCargo = "\u0130caro QA";
        var nomeLongo = "\u0130".repeat(150);
        estruturaOrganizacional.cadastrarEmpresa(new EstruturaOrganizacionalUseCase.EmpresaEntrada(
                "T21-UNICODE-C", "Empresa Unicode", "Tecnologia", "Pequena", 1
        ));
        estruturaOrganizacional.cadastrarDepartamento(
                "T21-UNICODE-C", new EstruturaOrganizacionalUseCase.DepartamentoEntrada(
                        "T21-UNICODE-D", nomeDepartamento
                )
        );
        estruturaOrganizacional.cadastrarCargo(
                "T21-UNICODE-C", new EstruturaOrganizacionalUseCase.CargoEntrada(
                        "T21-UNICODE-R", nomeCargo
                )
        );
        estruturaOrganizacional.cadastrarDepartamento(
                "T21-UNICODE-C", new EstruturaOrganizacionalUseCase.DepartamentoEntrada(
                        "T21-UNICODE-D-L", nomeLongo
                )
        );
        estruturaOrganizacional.cadastrarCargo(
                "T21-UNICODE-C", new EstruturaOrganizacionalUseCase.CargoEntrada(
                        "T21-UNICODE-R-L", nomeLongo
                )
        );

        assertThat(jdbcTemplate.queryForObject(
                "SELECT department_name_normalized FROM departments WHERE department_id = ?",
                String.class, "T21-UNICODE-D"
        )).isEqualTo(nomeDepartamento.toLowerCase(Locale.ROOT));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT job_role_name_normalized FROM job_roles WHERE job_role_id = ?",
                String.class, "T21-UNICODE-R"
        )).isEqualTo(nomeCargo.toLowerCase(Locale.ROOT));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT department_name_normalized FROM departments WHERE department_id = ?",
                String.class, "T21-UNICODE-D-L"
        )).isEqualTo(nomeLongo.toLowerCase(Locale.ROOT)).hasSize(300);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT job_role_name_normalized FROM job_roles WHERE job_role_id = ?",
                String.class, "T21-UNICODE-R-L"
        )).isEqualTo(nomeLongo.toLowerCase(Locale.ROOT)).hasSize(300);
    }

    @Test
    void aplicaV11SobreDadosLegadosComEspacosUnicode() {
        var schema = novoSchemaLegado();
        try {
            migrarSchemaLegado(schema, "10");
            var jdbc = jdbcLegado(schema);
            jdbc.update("""
                    INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                    VALUES ('LEGACY-C', 'Empresa legado', 'Tecnologia', 'Pequena', 1)
                    """);
            jdbc.update("""
                    INSERT INTO departments (department_id, company_id, department_name)
                    VALUES ('LEGACY-D', 'LEGACY-C', ?)
                    """, "\u2002Engenharia\u2002");
            jdbc.update("""
                    INSERT INTO job_roles (job_role_id, company_id, job_role_name)
                    VALUES ('LEGACY-R', 'LEGACY-C', ?)
                    """, "\u2002Pessoa QA\u2002");

            migrarSchemaLegado(schema, "11");

            assertThat(jdbc.queryForObject(
                    "SELECT department_name_normalized FROM departments WHERE department_id = 'LEGACY-D'",
                    String.class
            )).isEqualTo("engenharia");
            assertThat(jdbc.queryForObject(
                    "SELECT job_role_name_normalized FROM job_roles WHERE job_role_id = 'LEGACY-R'",
                    String.class
            )).isEqualTo("pessoa qa");
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO departments (department_id, company_id, department_name,
                        department_name_normalized)
                    VALUES ('LEGACY-D2', 'LEGACY-C', 'engenharia', 'engenharia')
                    """)).isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO job_roles (job_role_id, company_id, job_role_name,
                        job_role_name_normalized)
                    VALUES ('LEGACY-R2', 'LEGACY-C', 'PESSOA QA', 'pessoa qa')
                    """)).isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void falhaDeFormaSeguraSeLegadoJaContiverNomesEquivalentes() {
        var schema = novoSchemaLegado();
        try {
            migrarSchemaLegado(schema, "10");
            var jdbc = jdbcLegado(schema);
            jdbc.update("""
                    INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                    VALUES ('LEGACY-C', 'Empresa legado', 'Tecnologia', 'Pequena', 1)
                    """);
            jdbc.update("""
                    INSERT INTO departments (department_id, company_id, department_name)
                    VALUES ('LEGACY-D1', 'LEGACY-C', 'Engenharia')
                    """);
            jdbc.update("""
                    INSERT INTO departments (department_id, company_id, department_name)
                    VALUES ('LEGACY-D2', 'LEGACY-C', ?)
                    """, "\u2002ENGENHARIA");

            assertThatThrownBy(() -> migrarSchemaLegado(schema, "11"))
                    .isInstanceOf(FlywayException.class);
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM departments WHERE company_id = 'LEGACY-C'", Integer.class
            )).isEqualTo(2);
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '11' AND success = TRUE",
                    Integer.class
            )).isZero();
            assertThat(jdbcTemplate.queryForObject("""
                    SELECT COUNT(*) FROM information_schema.columns
                    WHERE table_schema = ? AND table_name = 'departments'
                      AND column_name = 'department_name_normalized'
                    """, Integer.class, schema)).isZero();
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void aplicaV19AposBackfillV18SobreLotesV17Populados() {
        var schema = novoSchemaLegado();
        try {
            migrarSchemaLegado(schema, "17");
            var jdbc = jdbcLegado(schema);
            for (var sufixo : new String[]{"A", "B"}) {
                jdbc.update("""
                        INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                        VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                        """, "LEG-C-" + sufixo, "Empresa " + sufixo);
                jdbc.update("""
                        INSERT INTO departments (department_id, company_id, department_name,
                                                 department_name_normalized)
                        VALUES (?, ?, 'Engenharia', 'engenharia')
                        """, "LEG-D-" + sufixo, "LEG-C-" + sufixo);
                jdbc.update("""
                        INSERT INTO employees (employee_id, company_id, department_id, job_role,
                                               seniority, hire_date, active)
                        VALUES (?, ?, ?, 'QA', 'Pleno', DATE '2026-01-01', TRUE)
                        """, "LEG-U-" + sufixo, "LEG-C-" + sufixo, "LEG-D-" + sufixo);
                jdbc.update("""
                        INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash,
                                                access_role, active)
                        VALUES (?, ?, ?, 'hash-teste', 'TENANT_USER', TRUE)
                        """, "LEG-U-" + sufixo, "LEG-C-" + sufixo,
                        "leg-" + sufixo.toLowerCase(Locale.ROOT) + "@example.com");
            }
            jdbc.update("""
                    INSERT INTO import_batches (batch_id, company_id, created_by_user_id,
                        source_file_name, source_sha256, file_type, schema_version, processing_version,
                        status, total_rows, valid_rows, invalid_rows, created_at)
                    VALUES ('LEG-OLD', 'LEG-C-A', 'LEG-U-A', 'ai_usage_logs.csv',
                        ?, 'AI_USAGE_LOGS', 'v1', 1, 'COM_ERROS', 2, 1, 1, CURRENT_TIMESTAMP)
                    """, "a".repeat(64));
            jdbc.update("""
                    INSERT INTO import_batches (batch_id, company_id, created_by_user_id,
                        source_file_name, source_sha256, file_type, schema_version, processing_version,
                        previous_batch_id, status, total_rows, valid_rows, invalid_rows, created_at,
                        confirmed_at)
                    VALUES ('LEG-NEW', 'LEG-C-A', 'LEG-U-A', 'ai_usage_logs.csv',
                        ?, 'AI_USAGE_LOGS', 'v1', 2, 'LEG-OLD', 'CONFIRMADO', 2, 2, 0,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, "b".repeat(64));
            jdbc.update("""
                    INSERT INTO import_batch_rows (batch_id, row_number, valid, error_message, usage_id)
                    VALUES ('LEG-OLD', 2, FALSE, 'Erro estrutural', NULL),
                           ('LEG-OLD', 3, TRUE, NULL, 'LEG-USE-MANT'),
                           ('LEG-NEW', 2, TRUE, NULL, 'LEG-USE-MANT'),
                           ('LEG-NEW', 3, TRUE, NULL, 'LEG-USE-CORR')
                    """);

            migrarSchemaLegado(schema, "19");

            assertThat(jdbc.queryForObject("""
                    SELECT corrected_rows FROM import_attempt_history
                    WHERE company_id = 'LEG-C-A' AND batch_id = 'LEG-NEW'
                    """, Integer.class)).isZero();
            assertThat(jdbc.queryForObject("""
                    SELECT accepted_rows FROM import_attempt_history WHERE batch_id = 'LEG-NEW'
                    """, Integer.class)).isEqualTo(2);
            assertThat(jdbc.queryForObject("""
                    SELECT correction_count_complete FROM import_attempt_history
                    WHERE batch_id = 'LEG-NEW'
                    """, Boolean.class)).isFalse();
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM import_attempt_history WHERE company_id = 'LEG-C-B'
                    """, Integer.class)).isZero();
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM import_attempt_history
                    WHERE total_rows <> accepted_rows + rejected_rows + corrected_rows
                        + pending_rows + cancelled_rows
                    """, Integer.class)).isZero();
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM flyway_schema_history WHERE version = '18' AND success = TRUE
                    """, Integer.class)).isOne();
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO import_attempt_history (attempt_id, company_id, user_id, batch_id,
                        source_file_name, status, started_at, last_activity_at, finished_at)
                    VALUES (?, 'LEG-C-B', 'LEG-U-B', 'LEG-NEW', 'ai_usage_logs.csv',
                        'PRONTO', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, UUID.randomUUID().toString()))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO import_attempt_history (attempt_id, company_id, user_id,
                        source_file_name, status, started_at, last_activity_at, finished_at)
                    VALUES (?, 'LEG-C-B', 'LEG-U-A', 'ai_usage_logs.csv',
                        'FALHOU', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, UUID.randomUUID().toString()))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void v19RejeitaVinculosLegadosEntreTenantsSemAplicacaoParcial() {
        for (var tipoVinculo : new String[]{"ANTERIOR", "DUPLICADO"}) {
            var schema = novoSchemaLegado();
            try {
                migrarSchemaLegado(schema, "17");
                var jdbc = jdbcLegado(schema);
                for (var sufixo : new String[]{"A", "B"}) {
                    jdbc.update("""
                            INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                            VALUES (?, ?, 'Tecnologia', 'Pequena', 1)
                            """, "LEG-C-" + sufixo, "Empresa " + sufixo);
                    jdbc.update("""
                            INSERT INTO departments (department_id, company_id, department_name,
                                                     department_name_normalized)
                            VALUES (?, ?, 'Engenharia', 'engenharia')
                            """, "LEG-D-" + sufixo, "LEG-C-" + sufixo);
                    jdbc.update("""
                            INSERT INTO employees (employee_id, company_id, department_id, job_role,
                                                   seniority, hire_date, active)
                            VALUES (?, ?, ?, 'QA', 'Pleno', DATE '2026-01-01', TRUE)
                            """, "LEG-U-" + sufixo, "LEG-C-" + sufixo, "LEG-D-" + sufixo);
                    jdbc.update("""
                            INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash,
                                                    access_role, active)
                            VALUES (?, ?, ?, 'hash-teste', 'TENANT_USER', TRUE)
                            """, "LEG-U-" + sufixo, "LEG-C-" + sufixo,
                            "leg-v19-" + sufixo.toLowerCase(Locale.ROOT) + "@example.com");
                }
                jdbc.update("""
                        INSERT INTO import_batches (batch_id, company_id, created_by_user_id,
                            source_file_name, source_sha256, file_type, schema_version, processing_version,
                            status, total_rows, valid_rows, invalid_rows, created_at)
                        VALUES ('LEG-BASE-B', 'LEG-C-B', 'LEG-U-B', 'ai_usage_logs.csv', ?,
                            'AI_USAGE_LOGS', 'v1', 1, 'PRONTO', 0, 0, 0, CURRENT_TIMESTAMP)
                        """, "b".repeat(64));
                var versao = tipoVinculo.equals("ANTERIOR") ? 2 : 1;
                jdbc.update("""
                        INSERT INTO import_batches (batch_id, company_id, created_by_user_id,
                            source_file_name, source_sha256, file_type, schema_version, processing_version,
                            previous_batch_id, duplicate_of_batch_id, status,
                            total_rows, valid_rows, invalid_rows, created_at)
                        VALUES ('LEG-CROSS-A', 'LEG-C-A', 'LEG-U-A', 'ai_usage_logs.csv', ?,
                            'AI_USAGE_LOGS', 'v1', ?, ?, ?, ?, 0, 0, 0, CURRENT_TIMESTAMP)
                        """, "a".repeat(64), versao,
                        tipoVinculo.equals("ANTERIOR") ? "LEG-BASE-B" : null,
                        tipoVinculo.equals("DUPLICADO") ? "LEG-BASE-B" : null,
                        tipoVinculo.equals("ANTERIOR") ? "PRONTO" : "DUPLICADO");

                migrarSchemaLegado(schema, "18");
                var restricaoEsperada = tipoVinculo.equals("ANTERIOR")
                        ? "fk_import_batches_previous" : "fk_import_batches_duplicate";
                assertThatThrownBy(() -> migrarSchemaLegado(schema, "19"))
                        .isInstanceOf(FlywayException.class)
                        .hasMessageContaining(restricaoEsperada);
                assertThat(jdbc.queryForObject("""
                        SELECT COUNT(*) FROM flyway_schema_history WHERE version = '19' AND success = TRUE
                        """, Integer.class)).isZero();
                assertThat(jdbc.queryForObject("""
                        SELECT COUNT(*) FROM information_schema.key_column_usage
                        WHERE table_schema = ? AND constraint_name = 'fk_import_batches_previous'
                          AND column_name = 'company_id'
                        """, Integer.class, schema)).isZero();
                assertThat(jdbc.queryForObject("""
                        SELECT COUNT(*) FROM import_batches WHERE batch_id = 'LEG-CROSS-A'
                        """, Integer.class)).isOne();
            } finally {
                removerSchemaLegado(schema);
            }
        }
    }

    @Test
    void consultaNaoMarcaComoFalhaProcessamentoQueConcluiSobBloqueioNoPostgreSql() throws Exception {
        var schema = novoSchemaLegado();
        var executor = Executors.newSingleThreadExecutor();
        try {
            migrarSchemaLegado(schema, "19");
            var jdbc = jdbcLegado(schema);
            jdbc.update("""
                    INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                    VALUES ('LEG-C-LOCK', 'Empresa Lock', 'Tecnologia', 'Pequena', 1)
                    """);
            jdbc.update("""
                    INSERT INTO departments (department_id, company_id, department_name,
                                             department_name_normalized)
                    VALUES ('LEG-D-LOCK', 'LEG-C-LOCK', 'Engenharia', 'engenharia')
                    """);
            jdbc.update("""
                    INSERT INTO employees (employee_id, company_id, department_id, job_role,
                                           seniority, hire_date, active)
                    VALUES ('LEG-U-LOCK', 'LEG-C-LOCK', 'LEG-D-LOCK', 'QA', 'Pleno',
                            DATE '2026-01-01', TRUE)
                    """);
            jdbc.update("""
                    INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash,
                                            access_role, active)
                    VALUES ('LEG-U-LOCK', 'LEG-C-LOCK', 'lock@example.com', 'hash-teste',
                            'TENANT_USER', TRUE)
                    """);
            var antiga = Timestamp.from(Instant.now().minus(Duration.ofMinutes(16)));
            jdbc.update("""
                    INSERT INTO import_attempt_history (attempt_id, company_id, user_id,
                        source_file_name, status, started_at, last_activity_at)
                    VALUES ('LEG-ATTEMPT-LOCK', 'LEG-C-LOCK', 'LEG-U-LOCK',
                        'ai_usage_logs.csv', 'EM_PROCESSAMENTO', ?, ?)
                    """, antiga, antiga);
            jdbc.update("""
                    INSERT INTO import_attempt_history (attempt_id, company_id, user_id,
                        source_file_name, status, started_at, last_activity_at)
                    VALUES ('LEG-ATTEMPT-ACTIVE', 'LEG-C-LOCK', 'LEG-U-LOCK',
                        'ai_usage_logs.csv', 'EM_PROCESSAMENTO', ?, ?)
                    """, antiga, antiga);
            var historico = new HistoricoImportacaoJdbcService(jdbc, Clock.systemUTC());
            historico.acompanhar("LEG-ATTEMPT-ACTIVE");

            try (var conexao = jdbc.getDataSource().getConnection()) {
                conexao.setAutoCommit(false);
                try (var bloqueio = conexao.prepareStatement("""
                        SELECT attempt_id FROM import_attempt_history
                        WHERE attempt_id = 'LEG-ATTEMPT-LOCK' FOR UPDATE
                        """)) {
                    bloqueio.executeQuery().close();
                }
                historico.atualizarAtividade();
                assertThat(jdbc.queryForObject("""
                        SELECT last_activity_at FROM import_attempt_history
                        WHERE attempt_id = 'LEG-ATTEMPT-ACTIVE'
                        """, Timestamp.class).toInstant())
                        .isAfter(Instant.now().minus(Duration.ofMinutes(1)));
                var iniciouConsulta = new CountDownLatch(1);
                var consulta = executor.submit(() -> {
                    iniciouConsulta.countDown();
                    return historico.consultar("LEG-C-LOCK", 0, 20);
                });
                assertThat(iniciouConsulta.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> consulta.get(300, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                try (var conclusao = conexao.prepareStatement("""
                        UPDATE import_attempt_history SET status = 'PRONTO', finished_at = CURRENT_TIMESTAMP
                        WHERE attempt_id = 'LEG-ATTEMPT-LOCK'
                        """)) {
                    assertThat(conclusao.executeUpdate()).isOne();
                }
                conexao.commit();
                var concluida = consulta.get(5, TimeUnit.SECONDS).itens().stream()
                        .filter(tentativa -> tentativa.id().equals("LEG-ATTEMPT-LOCK"))
                        .findFirst().orElseThrow();
                assertThat(concluida.status()).isEqualTo("PRONTO");
            }
            assertThat(jdbc.queryForObject("""
                    SELECT status FROM import_attempt_history WHERE attempt_id = 'LEG-ATTEMPT-LOCK'
                    """, String.class)).isEqualTo("PRONTO");
            assertThat(jdbc.queryForObject("""
                    SELECT status FROM import_attempt_history WHERE attempt_id = 'LEG-ATTEMPT-ACTIVE'
                    """, String.class)).isEqualTo("EM_PROCESSAMENTO");
            historico.pararAcompanhamento("LEG-ATTEMPT-ACTIVE");
        } finally {
            executor.shutdownNow();
            removerSchemaLegado(schema);
        }
    }

    private static String novoSchemaLegado() {
        return "sui329_legacy_" + UUID.randomUUID().toString().replace("-", "");
    }

    @Test
    void v20ConverteAprovacoesLegadasEmCatalogoDeModelos() {
        var schema = novoSchemaLegado();
        try {
            migrarSchemaLegado(schema, "19");
            var jdbc = jdbcLegado(schema);
            jdbc.update("""
                    INSERT INTO companies VALUES ('LEG-C-CAT', 'Empresa catálogo', 'Tecnologia', 'Pequena', 1)
                    """);
            jdbc.update("""
                    INSERT INTO ai_tools VALUES ('LEG-T-CAT', 'Ferramenta catálogo', 'openai', 'Assistente', 'Corporativa')
                    """);
            jdbc.update("""
                    INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                    VALUES ('LEG-M-CAT', 'LEG-T-CAT', 'modelo-legado', 'GPT')
                    """);
            jdbc.update("""
                    INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                    VALUES ('LEG-C-CAT', 'LEG-T-CAT', 'Aprovado', CURRENT_DATE)
                    """);

            migrarSchemaLegado(schema, "20");

            assertThat(jdbc.queryForObject("""
                    SELECT authorization_status FROM authorized_ai_models
                    WHERE company_id = 'LEG-C-CAT' AND ai_tool_id = 'LEG-T-CAT' AND model_id = 'LEG-M-CAT'
                    """, String.class)).isEqualTo("AUTORIZADO");
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void v31PreservaVinculoEImpedeColaboradorSemCargo() {
        var schema = "cargo_v31_" + UUID.randomUUID().toString().replace("-", "");
        try {
            migrarSchemaLegado(schema, "30");
            var jdbc = jdbcLegado(schema);
            criarColaboradorParaV31(jdbc, true);

            migrarSchemaLegado(schema, "31");

            assertThat(jdbc.queryForObject("""
                    SELECT j.job_role_name FROM employees e JOIN job_roles j
                      ON j.company_id = e.company_id AND j.job_role_id = e.job_role_id
                    WHERE e.employee_id = 'E-V31'
                    """, String.class)).isEqualTo("Analista");
            assertThatThrownBy(() -> jdbc.update(
                    "UPDATE employees SET job_role_id = NULL WHERE employee_id = 'E-V31'"))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void v31BloqueiaRemocaoQuandoExisteColaboradorSemCargo() {
        var schema = "cargo_v31_" + UUID.randomUUID().toString().replace("-", "");
        try {
            migrarSchemaLegado(schema, "30");
            var jdbc = jdbcLegado(schema);
            criarColaboradorParaV31(jdbc, false);

            assertThatThrownBy(() -> migrarSchemaLegado(schema, "31"))
                    .isInstanceOf(FlywayException.class);
            assertThat(jdbc.queryForObject(
                    "SELECT job_role FROM employees WHERE employee_id = 'E-V31'", String.class))
                    .isEqualTo("Analista legado");
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*) FROM flyway_schema_history WHERE version = '31' AND success = TRUE
                    """, Integer.class)).isZero();
        } finally {
            removerSchemaLegado(schema);
        }
    }

    @Test
    void v33RegistraAlteracaoDeDepartamentoEStatusSemReescreverOEstadoAnterior() {
        var schema = "vinculo_v33_" + UUID.randomUUID().toString().replace("-", "");
        try {
            migrarSchemaLegado(schema, "32");
            var jdbc = jdbcLegado(schema);
            jdbc.update("INSERT INTO companies VALUES ('C-V33', 'Empresa V33', 'Tecnologia', 'Pequena', 1)");
            jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES ('D1-V33', 'C-V33', 'Dados', 'dados')");
            jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES ('D2-V33', 'C-V33', 'Financeiro', 'financeiro')");
            jdbc.update("INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES ('R-V33', 'C-V33', 'Analista', 'analista')");
            jdbc.update("INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active) VALUES ('E-V33', 'C-V33', 'D1-V33', 'R-V33', 'Pleno', CURRENT_DATE, TRUE)");

            migrarSchemaLegado(schema, "33");
            jdbc.update("UPDATE employees SET department_id = 'D2-V33' WHERE employee_id = 'E-V33'");
            jdbc.update("UPDATE employees SET active = FALSE WHERE employee_id = 'E-V33'");

            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employee_membership_history WHERE employee_id = 'E-V33'", Integer.class)).isEqualTo(3);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employee_membership_history WHERE employee_id = 'E-V33' AND valid_to IS NULL AND department_id = 'D2-V33' AND active = FALSE", Integer.class)).isOne();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employee_membership_history WHERE employee_id = 'E-V33' AND valid_to IS NOT NULL", Integer.class)).isEqualTo(2);
        } finally {
            removerSchemaLegado(schema);
        }
    }

    private void criarColaboradorParaV31(JdbcTemplate jdbc, boolean comCargo) {
        jdbc.update("INSERT INTO companies VALUES ('C-V31', 'Empresa V31', 'Tecnologia', 'Pequena', 1)");
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES ('D-V31', 'C-V31', 'Dados', 'dados')
                """);
        jdbc.update("""
                INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized)
                VALUES ('R-V31', 'C-V31', 'Analista', 'analista')
                """);
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role, job_role_id,
                                       seniority, hire_date, active)
                VALUES ('E-V31', 'C-V31', 'D-V31', 'Analista legado', ?, 'Pleno', CURRENT_DATE, TRUE)
                """, comCargo ? "R-V31" : null);
    }

    private JdbcTemplate jdbcLegado(String schema) {
        var separador = url.contains("?") ? "&" : "?";
        var urlDoSchema = url + separador + "currentSchema=" + schema;
        return new JdbcTemplate(new DriverManagerDataSource(urlDoSchema, usuario, senha));
    }

    private void migrarSchemaLegado(String schema, String versaoAlvo) {
        var separador = url.contains("?") ? "&" : "?";
        Flyway.configure()
                .dataSource(url + separador + "currentSchema=" + schema, usuario, senha)
                .schemas(schema)
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion(versaoAlvo))
                .placeholders(Map.of("name_casefold_collation", "COLLATE \"und-x-icu\""))
                .load()
                .migrate();
    }

    private void removerSchemaLegado(String schema) {
        // Nome criado nesta classe com prefixo fixo e UUID; não recebe entrada externa.
        jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
    }
}
