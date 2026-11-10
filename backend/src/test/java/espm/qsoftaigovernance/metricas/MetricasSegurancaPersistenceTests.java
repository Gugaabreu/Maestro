package espm.qsoftaigovernance.metricas;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSeguranca;
import espm.qsoftaigovernance.metricas.application.ConsultaMetricasSegurancaInvalidaException;
import espm.qsoftaigovernance.metricas.application.ConsultarMetricasSegurancaUseCase;
import espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca.StatusCalculo;
import espm.qsoftaigovernance.metricas.application.spi.MetricasMvpRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class MetricasSegurancaPersistenceTests {

    private static final String EMPRESA = "SUI355-C";
    private static final String OUTRA_EMPRESA = "SUI355-C2";
    private static final String DEPARTAMENTO = "SUI355-D";
    private static final String OUTRO_DEPARTAMENTO = "SUI355-D2";
    private static final String FUNCIONARIO = "SUI355-E";
    private static final String FERRAMENTA = "SUI355-T";
    private static final String MODELO = "SUI355-M";
    private static final LocalDateTime INICIO = LocalDateTime.of(2026, 7, 1, 0, 0);
    private static final LocalDateTime FIM = LocalDateTime.of(2026, 8, 1, 0, 0);

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ConsultarMetricasSegurancaUseCase metricas;

    @Autowired
    private MetricasMvpRepository metricasMvp;

    @BeforeEach
    void prepararEstrutura() {
        inserirEmpresa(EMPRESA, "Empresa SUI-355");
        inserirEmpresa(OUTRA_EMPRESA, "Outra empresa SUI-355");
        inserirDepartamento(DEPARTAMENTO, EMPRESA, "Engenharia");
        inserirDepartamento(OUTRO_DEPARTAMENTO, EMPRESA, "Financeiro");
        inserirDepartamento("SUI355-D3", OUTRA_EMPRESA, "Outro tenant");
        inserirFuncionario(FUNCIONARIO, EMPRESA, DEPARTAMENTO);
        inserirFuncionario("SUI355-E2", EMPRESA, OUTRO_DEPARTAMENTO);
        inserirFuncionario("SUI355-E3", OUTRA_EMPRESA, "SUI355-D3");
        jdbc.update("INSERT INTO ai_tools VALUES (?, ?, ?, ?, ?)",
                FERRAMENTA, "Ferramenta SUI-355", "Fornecedor", "IA", "Uso");
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, ?, ?, ?, ?)",
                MODELO, FERRAMENTA, "Modelo SUI-355", "Família", BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Test
    void usoPermitidoNaoAumentaVolumeForaDaPolitica() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO);
        inserirUso("SUI355-U1", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 40);

        var resultado = consultar(EMPRESA);

        assertThat(resultado.formulaVersion()).isEqualTo("1.0-rc2");
        assertThat(resultado.met09().chamadasTotais()).isEqualTo(40);
        assertThat(resultado.met09().chamadasForaPolitica()).isZero();
        assertThat(resultado.met09().valor()).isEqualByComparingTo("0.00000000");
        assertThat(resultado.met09().cobertura().completa()).isTrue();
        assertThat(resultado.met09().evidencias()).singleElement()
                .satisfies(evidencia -> {
                    assertThat(evidencia.regraAplicada()).isEqualTo("PERMITIDO");
                    assertThat(evidencia.chamadasForaPolitica()).isZero();
                });
    }

    @Test
    void usoBloqueadoEhPonderadoPorChamadasEFicaDetalhadoPorDepartamentoERegra() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO);
        inserirUso("SUI355-U2", EMPRESA, "SUI355-E2", OUTRO_DEPARTAMENTO, 25);

        var resultado = consultar(EMPRESA);

        assertThat(resultado.met09().chamadasTotais()).isEqualTo(25);
        assertThat(resultado.met09().chamadasForaPolitica()).isEqualTo(25);
        assertThat(resultado.met09().valor()).isEqualByComparingTo("100.00000000");
        assertThat(resultado.met09().evidencias()).singleElement()
                .satisfies(evidencia -> {
                    assertThat(evidencia.ferramentaId()).isEqualTo(FERRAMENTA);
                    assertThat(evidencia.departamentoId()).isEqualTo(OUTRO_DEPARTAMENTO);
                    assertThat(evidencia.regraAplicada()).isEqualTo("DEPARTAMENTO_NAO_PERMITIDO");
                    assertThat(evidencia.chamadasForaPolitica()).isEqualTo(25);
                });
    }

    @Test
    void politicaAusenteAplicaDenyByDefaultESinalizaCoberturaIncompleta() {
        inserirUso("SUI355-U3", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 10);

        var resultado = consultar(EMPRESA);

        assertThat(resultado.met09().chamadasForaPolitica()).isEqualTo(10);
        assertThat(resultado.met09().cobertura().completa()).isFalse();
        assertThat(resultado.met09().cobertura().comDadosObrigatorios()).isZero();
        assertThat(resultado.met09().evidencias()).singleElement()
                .extracting("regraAplicada").isEqualTo("APROVACAO_AUSENTE");
    }

    @Test
    void aprovacaoSemDepartamentosAplicaDenyByDefaultESinalizaCoberturaIncompleta() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1));
        inserirUso("SUI355-U6", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 12);

        var resultado = consultar(EMPRESA);

        assertThat(resultado.met09().chamadasForaPolitica()).isEqualTo(12);
        assertThat(resultado.met09().cobertura().completa()).isFalse();
        assertThat(resultado.met09().cobertura().comDadosObrigatorios()).isZero();
        assertThat(resultado.met09().evidencias()).singleElement()
                .extracting("regraAplicada").isEqualTo("DEPARTAMENTO_NAO_PERMITIDO");
    }

    @Test
    void eventosRelacionadosSaoPreservadosIndividualmenteENaoViraramIncidente() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO);
        inserirUso("SUI355-U4", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 100);
        inserirEvento("SUI355-S1", EMPRESA, FUNCIONARIO, "POL-1", "Bloqueio", "Alta");
        inserirEvento("SUI355-S2", EMPRESA, FUNCIONARIO, "POL-1", "Bloqueio", "Alta");

        var resultado = consultar(EMPRESA);

        assertThat(resultado.met10().eventos()).isEqualTo(2);
        assertThat(resultado.met10().chamadasTotais()).isEqualTo(100);
        assertThat(resultado.met10().valor()).isEqualByComparingTo("200.00000000");
        assertThat(resultado.met10().evidencias()).singleElement()
                .satisfies(evidencia -> {
                    assertThat(evidencia.politicaId()).isEqualTo("POL-1");
                    assertThat(evidencia.eventos()).isEqualTo(2);
                });
    }

    @Test
    void denominadorZeroRetornaIndisponivelENaoZero() {
        var resultado = consultar(EMPRESA);

        assertThat(resultado.met09().status()).isEqualTo(StatusCalculo.INDISPONIVEL);
        assertThat(resultado.met09().valor()).isNull();
        assertThat(resultado.met10().status()).isEqualTo(StatusCalculo.INDISPONIVEL);
        assertThat(resultado.met10().valor()).isNull();
    }

    @Test
    void consultasSemprePermanecemNoTenantInformado() {
        inserirUso("SUI355-U5", OUTRA_EMPRESA, "SUI355-E3", "SUI355-D3", 99);
        inserirEvento("SUI355-S3", OUTRA_EMPRESA, "SUI355-E3", "POL-X", "Bloqueio", "Crítica");

        var resultado = consultar(EMPRESA);

        assertThat(resultado.met09().chamadasTotais()).isZero();
        assertThat(resultado.met10().eventos()).isZero();
    }

    @Test
    void filtrosDeFerramentaEDepartamentoLimitamNumeradorEDenominador() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO);
        inserirUso("SUI355-U7", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 40);
        inserirUso("SUI355-U8", EMPRESA, "SUI355-E2", OUTRO_DEPARTAMENTO, 60);
        inserirEvento("SUI355-S4", EMPRESA, FUNCIONARIO, "POL-1", "Bloqueio", "Alta");
        inserirEvento("SUI355-S5", EMPRESA, "SUI355-E2", "POL-2", "Bloqueio", "Média");

        var resultado = metricas.consultar(EMPRESA, new ConsultaMetricasSeguranca(
                INICIO, FIM, FERRAMENTA, DEPARTAMENTO
        ));

        assertThat(resultado.met09().chamadasTotais()).isEqualTo(40);
        assertThat(resultado.met09().chamadasForaPolitica()).isZero();
        assertThat(resultado.met10().chamadasTotais()).isEqualTo(40);
        assertThat(resultado.met10().eventos()).isOne();
        assertThat(resultado.met10().evidencias()).singleElement()
                .extracting("politicaId").isEqualTo("POL-1");
    }

    @Test
    void resumoMvpUsaTenantPeriodoEFaturamentoUsdParaAsMetricasUmAteOito() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO);
        inserirUso("SUI355-U9", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 40);
        jdbc.update("""
                INSERT INTO ai_billing (billing_id, company_id, billing_month, provider, ai_tool_id, model_id,
                                        cost_center, usage_quantity, total_cost, currency)
                VALUES ('SUI355-B1', ?, DATE '2026-07-01', 'Provider', ?, ?, 'CC', 40, 20.0000, 'USD')
                """, EMPRESA, FERRAMENTA, MODELO);
        jdbc.update("""
                INSERT INTO ai_budgets (company_id, cost_center, budget_year, budget_month, budget_amount)
                VALUES (?, 'CC', 2026, 7, 100.0000)
                """, EMPRESA);

        var resumo = metricasMvp.resumir(EMPRESA, new ConsultaMetricasSeguranca(INICIO, FIM, null, null));

        assertThat(resumo.chamadas()).isEqualTo(40);
        assertThat(resumo.chamadasComSucesso()).isEqualTo(40);
        assertThat(resumo.chamadasComStatus()).isEqualTo(40);
        assertThat(resumo.tokensEntrada()).isEqualByComparingTo("10");
        assertThat(resumo.tokensSaida()).isEqualByComparingTo("5");
        assertThat(resumo.chamadasComTokens()).isEqualTo(40);
        assertThat(resumo.registrosFaturamento()).isOne();
        assertThat(resumo.registrosFaturamentoUsd()).isOne();
        assertThat(resumo.custoUsd()).isEqualByComparingTo("20");
        assertThat(resumo.orcamentoUsd()).isEqualByComparingTo("100");
    }

    @Test
    void resumoMvpAplicaFiltrosDeFerramentaEDepartamentoSemMisturarEscopos() {
        inserirUso("SUI355-U10", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 15);
        inserirUso("SUI355-U11", EMPRESA, "SUI355-E2", OUTRO_DEPARTAMENTO, 25);

        var apenasFerramenta = metricasMvp.resumir(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, FERRAMENTA, null));
        var apenasDepartamento = metricasMvp.resumir(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, FERRAMENTA, DEPARTAMENTO));

        assertThat(apenasFerramenta.chamadas()).isEqualTo(40);
        assertThat(apenasDepartamento.chamadas()).isEqualTo(15);
        assertThat(apenasDepartamento.usuariosAtivos()).isOne();
        assertThat(apenasDepartamento.registrosFaturamento()).isZero();
    }

    @Test
    void escopoDoColaboradorNaoAgregaDadosDeOutroUsuario() {
        aprovarFerramenta("Aprovado", LocalDate.of(2026, 6, 1), DEPARTAMENTO, OUTRO_DEPARTAMENTO);
        inserirUso("SUI355-U12", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 15);
        inserirUso("SUI355-U13", EMPRESA, "SUI355-E2", OUTRO_DEPARTAMENTO, 25);
        inserirEvento("SUI355-S6", EMPRESA, FUNCIONARIO, "POL-1", "Bloqueio", "Alta");
        inserirEvento("SUI355-S7", EMPRESA, "SUI355-E2", "POL-2", "Bloqueio", "MÃ©dia");
        var consulta = new ConsultaMetricasSeguranca(
                INICIO, FIM, FERRAMENTA, DEPARTAMENTO, FUNCIONARIO
        );

        var seguranca = metricas.consultar(EMPRESA, consulta);
        var resumo = metricasMvp.resumir(EMPRESA, consulta);

        assertThat(seguranca.met09().chamadasTotais()).isEqualTo(15);
        assertThat(seguranca.met10().eventos()).isOne();
        assertThat(seguranca.met10().evidencias()).singleElement()
                .extracting("politicaId").isEqualTo("POL-1");
        assertThat(resumo.chamadas()).isEqualTo(15);
        assertThat(resumo.usuariosAtivos()).isOne();
        assertThat(resumo.registrosFaturamento()).isZero();
    }

    @Test
    void transferenciaNaoMoveEventosHistoricosEntreDepartamentos() {
        inserirEvento("SUI355-S8", EMPRESA, FUNCIONARIO, "POL-1", "Bloqueio", "Alta");
        jdbc.update("UPDATE employees SET department_id = ? WHERE company_id = ? AND employee_id = ?",
                OUTRO_DEPARTAMENTO, EMPRESA, FUNCIONARIO);

        var departamentoOriginal = metricas.consultar(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, DEPARTAMENTO));
        var departamentoAtual = metricas.consultar(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, OUTRO_DEPARTAMENTO));

        assertThat(departamentoOriginal.met10().eventos()).isOne();
        assertThat(departamentoAtual.met10().eventos()).isZero();
    }

    @Test
    void eventoLegadoSemDepartamentoNaoEhAtribuidoAoDepartamentoAtual() {
        jdbc.update("""
                INSERT INTO security_events (event_id, company_id, employee_id, department_id,
                                             occurred_at, ai_tool_id, event_type, severity,
                                             policy_id, action_taken)
                VALUES ('SUI355-LEGACY', ?, ?, NULL, TIMESTAMP '2026-07-11 10:00:00', ?,
                        'Bloqueio', 'Alta', 'POL-LEGACY', 'Bloqueado')
                """, EMPRESA, FUNCIONARIO, FERRAMENTA);
        jdbc.update("UPDATE employees SET department_id = ? WHERE company_id = ? AND employee_id = ?",
                OUTRO_DEPARTAMENTO, EMPRESA, FUNCIONARIO);
        inserirUso("SUI355-U-LEGACY", EMPRESA, FUNCIONARIO, OUTRO_DEPARTAMENTO, 10);

        var empresa = metricas.consultar(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, null));
        var departamentoAtual = metricas.consultar(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, OUTRO_DEPARTAMENTO));

        assertThat(empresa.met10().eventos()).isOne();
        assertThat(departamentoAtual.met10().eventos()).isZero();
        assertThat(departamentoAtual.met10().valor()).isNull();
        assertThat(departamentoAtual.met10().status()).isEqualTo(StatusCalculo.INDISPONIVEL);
        assertThat(departamentoAtual.met10().cobertura().completa()).isFalse();
        assertThat(departamentoAtual.met10().cobertura().total()).isZero();
        assertThat(departamentoAtual.met10().cobertura().comDadosObrigatorios()).isZero();
        assertThat(departamentoAtual.met10().cobertura().observacao())
                .contains("eventos sem atribuição departamental");
    }

    @Test
    void colaboradorMantemOProprioHistoricoDepoisDeMudarDeDepartamento() {
        inserirUso("SUI355-U14", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 15);
        jdbc.update("UPDATE employees SET department_id = ? WHERE company_id = ? AND employee_id = ?",
                OUTRO_DEPARTAMENTO, EMPRESA, FUNCIONARIO);

        var consulta = new ConsultaMetricasSeguranca(INICIO, FIM, null, null, FUNCIONARIO);
        var resumo = metricasMvp.resumir(EMPRESA, consulta);

        assertThat(resumo.chamadas()).isEqualTo(15);
        assertThat(resumo.usuariosAtivos()).isOne();
    }

    @Test
    void rejeitaTenantAusenteEmBrancoLongoOuComUnicodeMalformado() {
        var consulta = new ConsultaMetricasSeguranca(INICIO, FIM, null, null);

        assertThatThrownBy(() -> metricas.consultar(null, consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(" ", consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar("A".repeat(65), consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar("TENANT\0INVALIDO", consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar("TENANT\uDC00", consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar("TENANT\uD800", consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar("TENANT\uD800A", consulta))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    @Test
    void aceitaParSubstitutoUnicodeBemFormadoNoIdentificador() {
        var resultado = metricas.consultar("TENANT-\uD83D\uDE80", new ConsultaMetricasSeguranca(
                INICIO, FIM, null, null
        ));

        assertThat(resultado.met09().chamadasTotais()).isZero();
    }

    @Test
    void rejeitaConsultaAusentePeriodosIncompletosOuIntervaloInvalido() {
        assertThatThrownBy(() -> metricas.consultar(EMPRESA, null))
                .isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(null, FIM, null, null)
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(INICIO, null, null, null)
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(FIM, INICIO, null, null)
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    @Test
    void rejeitaFiltrosInvalidos() {
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(INICIO, FIM, " ", null)
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(INICIO, FIM, FERRAMENTA, "D".repeat(65))
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
        assertThatThrownBy(() -> metricas.consultar(
                EMPRESA, new ConsultaMetricasSeguranca(INICIO, FIM, FERRAMENTA, null, " ")
        )).isInstanceOf(ConsultaMetricasSegurancaInvalidaException.class);
    }

    @Test
    void met11ContaRegistrosENaoPonderaNotaPorRequestCount() {
        inserirUso("SUI355-U-M11-1", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 30);
        inserirUso("SUI355-U-M11-2", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        jdbc.update("INSERT INTO ai_usage_feedback VALUES (?, ?, CURRENT_TIMESTAMP)", "SUI355-U-M11-1", 5);
        jdbc.update("INSERT INTO ai_usage_feedback VALUES (?, ?, CURRENT_TIMESTAMP)", "SUI355-U-M11-2", 1);

        var resumo = metricasMvp.resumirUtilidade(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, null));

        assertThat(resumo.registrosElegiveis()).isEqualTo(2);
        assertThat(resumo.registrosAvaliados()).isEqualTo(2);
        assertThat(resumo.somaNotas()).isEqualByComparingTo("6");
    }

    @Test
    void met11UsaOccurredAtEExcluiFalhaERequestCountZero() {
        inserirUso("SUI355-U-M11-OK", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        inserirUso("SUI355-U-M11-ZERO", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 0);
        inserirUso("SUI355-U-M11-FAIL", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        jdbc.update("UPDATE ai_usage_logs SET request_status = 'failed' WHERE usage_id = 'SUI355-U-M11-FAIL'");
        jdbc.update("INSERT INTO ai_usage_feedback VALUES (?, ?, TIMESTAMP '2026-11-01 00:00:00')",
                "SUI355-U-M11-OK", 4);

        var resumo = metricasMvp.resumirUtilidade(EMPRESA,
                new ConsultaMetricasSeguranca(INICIO, FIM, null, null));

        assertThat(resumo.registrosElegiveis()).isOne();
        assertThat(resumo.registrosAvaliados()).isOne();
        assertThat(resumo.somaNotas()).isEqualByComparingTo("4");
    }

    @Test
    void migrationV32ProtegeEscalaChaveEstrangeiraENotaUnica() {
        inserirUso("SUI355-U-M11-DB", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        inserirUso("SUI355-U-M11-Z0", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        inserirUso("SUI355-U-M11-Z6", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        inserirUso("SUI355-U-M11-NULL", EMPRESA, FUNCIONARIO, DEPARTAMENTO, 1);
        jdbc.update("INSERT INTO ai_usage_feedback VALUES (?, ?, CURRENT_TIMESTAMP)", "SUI355-U-M11-DB", 1);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ai_usage_feedback VALUES ('SUI355-U-M11-DB', 5, CURRENT_TIMESTAMP)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ai_usage_feedback VALUES ('INEXISTENTE', 4, CURRENT_TIMESTAMP)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ai_usage_feedback VALUES ('SUI355-U-M11-Z0', 0, CURRENT_TIMESTAMP)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ai_usage_feedback VALUES ('SUI355-U-M11-Z6', 6, CURRENT_TIMESTAMP)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO ai_usage_feedback VALUES ('SUI355-U-M11-NULL', NULL, CURRENT_TIMESTAMP)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_usage_feedback", Integer.class)).isOne();
    }

    private espm.qsoftaigovernance.metricas.application.ResultadoMetricasSeguranca consultar(String empresaId) {
        return metricas.consultar(empresaId, new ConsultaMetricasSeguranca(INICIO, FIM, null, null));
    }

    private void inserirEmpresa(String id, String nome) {
        jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Média', 10)", id, nome);
    }

    private void inserirDepartamento(String id, String empresaId, String nome) {
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, ?, ?)
                """, id, empresaId, nome, nome.toLowerCase());
    }

    private void inserirFuncionario(String id, String empresaId, String departamentoId) {
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                       hire_date, cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', 'CC', true)
                """, id, empresaId, departamentoId, paraEmpresa(jdbc, empresaId));
    }

    private void inserirUso(String id, String empresaId, String funcionarioId, String departamentoId, int chamadas) {
        jdbc.update("""
                INSERT INTO ai_usage_logs (usage_id, occurred_at, employee_id, company_id, department_id,
                                           ai_tool_id, model_id, application, request_count, input_tokens,
                                           output_tokens, latency_ms, request_status, cost_center)
                VALUES (?, TIMESTAMP '2026-07-10 12:00:00', ?, ?, ?, ?, ?, 'App', ?, 10, 5, 100, 'success', 'CC')
                """, id, funcionarioId, empresaId, departamentoId, FERRAMENTA, MODELO, chamadas);
    }

    private void aprovarFerramenta(String status, LocalDate data, String... departamentos) {
        jdbc.update("""
                INSERT INTO approved_ai_tools (company_id, ai_tool_id, approval_status, approval_date)
                VALUES (?, ?, ?, ?)
                """, EMPRESA, FERRAMENTA, status, data);
        var aprovacaoId = jdbc.queryForObject("""
                SELECT approved_ai_tool_id FROM approved_ai_tools
                WHERE company_id = ? AND ai_tool_id = ?
                """, Long.class, EMPRESA, FERRAMENTA);
        for (var departamento : departamentos) {
            jdbc.update("""
                    INSERT INTO approved_ai_tool_departments
                        (approved_ai_tool_id, company_id, department_id)
                    VALUES (?, ?, ?)
                    """, aprovacaoId, EMPRESA, departamento);
        }
    }

    private void inserirEvento(
            String id, String empresaId, String funcionarioId, String politicaId, String tipo, String severidade
    ) {
        jdbc.update("""
                INSERT INTO security_events (event_id, company_id, employee_id, department_id,
                                             occurred_at, ai_tool_id,
                                             event_type, severity, policy_id, action_taken)
                SELECT ?, ?, ?, department_id, TIMESTAMP '2026-07-11 10:00:00', ?, ?, ?, ?, 'Bloqueado'
                FROM employees WHERE company_id = ? AND employee_id = ?
                """, id, empresaId, funcionarioId, FERRAMENTA, tipo, severidade, politicaId,
                empresaId, funcionarioId);
    }
}
