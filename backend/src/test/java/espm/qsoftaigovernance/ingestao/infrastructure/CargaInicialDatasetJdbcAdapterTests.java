package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort.CargaInicialEscopo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ParameterizedPreparedStatementSetter;

import java.sql.PreparedStatement;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CargaInicialDatasetJdbcAdapterTests {

    @TempDir
    Path diretorio;

    private JdbcTemplate jdbc;
    private CargaInicialDatasetJdbcAdapter adapter;

    @BeforeEach
    void preparar() {
        jdbc = jdbcBemSucedido();
        adapter = new CargaInicialDatasetJdbcAdapter(jdbc);
    }

    @Test
    void mapeiaEPersisteEmLotesOsDezesseteFormatos() throws Exception {
        var escopo = escopo();
        for (var entrada : registros().entrySet()) {
            var arquivo = csv(entrada.getKey().toLowerCase() + ".csv", entrada.getValue());

            var resultado = adapter.carregar(UUID.randomUUID(), arquivo, entrada.getKey(), "a".repeat(64),
                    "C01", escopo);

            assertThat(resultado.status()).isEqualTo("SUCCESS");
            assertThat(resultado.lidas()).isEqualTo(1);
            assertThat(resultado.validas()).isEqualTo(1);
            assertThat(resultado.existentes()).isEqualTo(1);
        }
    }

    @Test
    void filtraOutrosTenantsNosTresModosDeDeterminacaoDeEscopo() throws Exception {
        var escopo = new CargaInicialEscopo(Map.of("P02", "C02"), Map.of("E02", "C02"), Set.of(), Set.of());
        var departamento = csv("departments.csv", "department_id,company_id,department_name\nD02,C02,Outro\n");
        var ferramenta = csv("ai_tools.csv", registros().get("AI_TOOLS"));
        var build = csv("builds.csv", "build_id,project_id,timestamp,status,duration,tests_executed,tests_failed\n"
                + "BLD02,P02,2026-01-01 10:00:00,Sucesso,30,10,0\n");
        var issue = csv("issues.csv", "issue_id,project_id,employee_id,issue_type,priority,created_at,closed_at,status\n"
                + "I02,P02,E02,Bug,Alta,2026-01-01 10:00:00,2026-01-02 10:00:00,Fechado\n");

        for (var item : List.of(Map.entry("DEPARTMENTS", departamento), Map.entry("AI_TOOLS", ferramenta),
                Map.entry("BUILDS", build), Map.entry("ISSUES", issue))) {
            var resultado = adapter.carregar(UUID.randomUUID(), item.getValue(), item.getKey(), "b".repeat(64),
                    "C01", escopo);
            assertThat(resultado.outrosTenants()).isEqualTo(1);
            assertThat(resultado.validas()).isZero();
        }
    }

    @Test
    void rejeitaReferenciaAusenteChaveDuplicadaConflitoEEmpresaC01Ausente() throws Exception {
        var build = csv("builds.csv", "build_id,project_id,timestamp,status,duration,tests_executed,tests_failed\n"
                + "BLD01,INEXISTENTE,2026-01-01 10:00:00,Sucesso,30,10,0\n");
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), build, "BUILDS", "c".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("cross-tenant");

        var linha = registros().get("DEPARTMENTS").split("\n", -1)[1];
        var duplicado = csv("departments.csv", registros().get("DEPARTMENTS") + linha + "\n");
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), duplicado, "DEPARTMENTS", "d".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("duplicada");

        var jdbcConflito = jdbcBemSucedido();
        doReturn(new int[][]{{0}}).when(jdbcConflito).batchUpdate(anyString(), any(), any(Integer.class), any());
        var adapterConflito = new CargaInicialDatasetJdbcAdapter(jdbcConflito);
        var projeto = csv("projects.csv", registros().get("PROJECTS"));
        assertThatThrownBy(() -> adapterConflito.carregar(UUID.randomUUID(), projeto, "PROJECTS", "e".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("conteúdo diferente");

        var empresas = csv("companies.csv", "company_id,company_name,industry,company_size,employee_count\n"
                + "C02,Outra,SaaS,Pequena,2\n");
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), empresas, "COMPANIES", "f".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("C01");
    }

    @Test
    void validaAtorEAuditaCicloDuplicidadeEFalha() {
        var id = UUID.randomUUID();
        var agora = Instant.parse("2026-10-23T12:00:00Z");
        adapter.validarAtorGlobal("admin");
        adapter.iniciar(id, "C01", "admin", diretorio, "a".repeat(64), agora);
        assertThat(adapter.arquivoJaCarregado("C01", "COMPANIES", "a".repeat(64))).isTrue();
        assertThat(adapter.registrarDuplicado(id, diretorio.resolve("companies.csv"), "COMPANIES",
                "a".repeat(64)).status()).isEqualTo("DUPLICATE");
        adapter.registrarFalha(id, new espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Arquivo(
                "companies.csv", "COMPANIES", "b".repeat(64), "FAILED",
                1, 0, 0, 0, 0, 1, 0, "erro".repeat(200)));
        adapter.concluir(id, agora);
        adapter.falhar(id, "companies.csv", "erro", agora);

        verify(jdbc).update(anyString(), eqObject(id), eqObject("C01"), eqObject("admin"), any(), any(), any());
    }

    @Test
    void preparaEscopoPorStreamingERejeitaProprietarioDuplicado() throws Exception {
        var dados = registros();
        for (var tipo : List.of("PROJECTS", "EMPLOYEES", "APPROVED_AI_TOOLS", "AI_LICENSES",
                "AI_BILLING", "AI_USAGE_LOGS", "SECURITY_EVENTS")) {
            csv(nomeArquivo(tipo), dados.get(tipo));
        }

        var escopo = adapter.prepararEscopo(diretorio, "C01");

        assertThat(escopo.empresasPorProjeto()).containsEntry("P01", "C01");
        assertThat(escopo.empresasPorColaborador()).containsEntry("E01", "C01");
        assertThat(escopo.ferramentasReferenciadas()).containsExactly("T01");
        assertThat(escopo.modelosReferenciados()).containsExactly("M01");

        var projetos = dados.get("PROJECTS");
        Files.writeString(diretorio.resolve("projects.csv"), projetos + projetos.split("\n", -1)[1] + "\n");
        assertThatThrownBy(() -> adapter.prepararEscopo(diretorio, "C01"))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("duplicado");
    }

    @Test
    void persisteEscopoDepartamentalAprovadoParaTodosOuListaExplicita() throws Exception {
        var cabecalho = "company_id,ai_tool_id,approval_status,approval_date,allowed_departments\n";
        var todos = csv("approved-todos.csv", cabecalho
                + "C01,T01,Aprovado,2025-01-01,TODOS OS DEPARTAMENTOS\n");
        var explicito = csv("approved-explicito.csv", cabecalho
                + "C01,T01,Aprovado,2025-01-01,Dados\n");

        assertThat(adapter.carregar(UUID.randomUUID(), todos, "APPROVED_AI_TOOLS", "1".repeat(64),
                "C01", escopo()).status()).isEqualTo("SUCCESS");
        assertThat(adapter.carregar(UUID.randomUUID(), explicito, "APPROVED_AI_TOOLS", "2".repeat(64),
                "C01", escopo()).status()).isEqualTo("SUCCESS");
    }

    @Test
    void rejeitaInconsistenciasDosCamposTratados() throws Exception {
        var ferramenta = csv("tool.csv", registros().get("AI_TOOLS").replace(",false\n", ",true\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), ferramenta, "AI_TOOLS", "3".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("is_subscription");

        var uso = csv("usage.csv", registros().get("AI_USAGE_LOGS").replace(",true\n", ",false\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), uso, "AI_USAGE_LOGS", "4".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("latency_available");

        var colaborador = csv("employee.csv", registros().get("EMPLOYEES").replace(",true,true\n", ",talvez,true\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), colaborador, "EMPLOYEES", "5".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("active inválido");

        var faturamento = csv("billing.csv", registros().get("AI_BILLING").replace(",USD,1,USD,1,1,1\n",
                ",BRL,1,USD,1,1,1\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), faturamento, "AI_BILLING", "9".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("currency");

        var totalDivergente = csv("billing-total.csv", registros().get("AI_BILLING")
                .replace(",10,1,USD,1,USD,1,1,1\n", ",10,2,USD,1,USD,1,1,1\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), totalDivergente, "AI_BILLING",
                "a".repeat(64), "C01", escopo()))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("normalizados divergentes");

        var normalizadoDivergente = csv("billing-normalizado.csv", registros().get("AI_BILLING")
                .replace(",USD,1,USD,1,1,1\n", ",USD,1,USD,1,1,2\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), normalizadoDivergente, "AI_BILLING",
                "b".repeat(64), "C01", escopo()))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("normalizados divergentes");

        var cambioNegativo = csv("billing-cambio-negativo.csv", registros().get("AI_BILLING")
                .replace(",USD,1,USD,1,1,1\n", ",USD,1,USD,-1,1,1\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), cambioNegativo, "AI_BILLING",
                "c".repeat(64), "C01", escopo()))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("cambial divergente");

        var conversaoDivergente = csv("billing-conversao.csv", registros().get("AI_BILLING")
                .replace(",USD,1,USD,1,1,1\n", ",USD,1,USD,2,1,1\n"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), conversaoDivergente, "AI_BILLING",
                "d".repeat(64), "C01", escopo()))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("cambial divergente");
    }

    @Test
    void rejeitaTipoDesconhecidoEEncapsulaFalhaInesperadaDePersistencia() throws Exception {
        var empresa = csv("companies.csv", registros().get("COMPANIES"));
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), empresa, "DESCONHECIDO",
                "e".repeat(64), "C01", escopo()))
                .isInstanceOf(CargaInicialException.class).hasMessageContaining("desconhecido");

        var jdbcIndisponivel = mock(JdbcTemplate.class, invocacao -> {
            if (invocacao.getMethod().getName().equals("queryForObject")) {
                var tipo = (Class<?>) invocacao.getArgument(1);
                return tipo == Integer.class ? Integer.valueOf(1) : Long.valueOf(0);
            }
            if (invocacao.getMethod().getName().equals("batchUpdate")) {
                throw new IllegalStateException("banco indisponÃ­vel");
            }
            return org.mockito.Answers.RETURNS_DEFAULTS.answer(invocacao);
        });
        var indisponivel = new CargaInicialDatasetJdbcAdapter(jdbcIndisponivel);

        var capturada = org.assertj.core.api.Assertions.catchThrowable(() -> indisponivel.carregar(
                UUID.randomUUID(), empresa, "COMPANIES", "f".repeat(64), "C01", escopo()));
        assertThat(capturada)
                .isInstanceOf(CargaInicialException.class)
                .hasMessageContaining("Falha ao persistir")
                .hasCauseInstanceOf(IllegalStateException.class);
        var auditavel = (espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort
                .FalhaArquivoAuditavel) capturada;
        assertThat(auditavel.resultado().lidas()).isEqualTo(1);
        assertThat(auditavel.resultado().validas()).isEqualTo(1);
        assertThat(auditavel.resultado().inseridas()).isZero();
    }

    @Test
    void cobreAusenciasValidasEVariacoesDeReferenciaSemFabricarZero() throws Exception {
        var treinamento = csv("training-sem-nota.csv", registros().get("TRAINING_RECORDS")
                .replace(",Concluido,80,2,true\n", ",Em andamento,,2,false\n"));
        var uso = csv("usage-sem-latencia.csv", registros().get("AI_USAGE_LOGS")
                .replace(",100,SUCESSO,P01,CC01,true\n", ",-1,SUCESSO,P01,CC01,false\n"));
        var issue = csv("issue-aberta.csv", registros().get("ISSUES")
                .replace(",2026-01-02 10:00:00,Fechado\n", ",,Aberto\n"));
        var pullRequest = csv("pr-aberto.csv", registros().get("PULL_REQUESTS")
                .replace(",2026-01-02 10:00:00,Merged,1,2,1,2,true\n", ",,Aberto,1,2,1,,false\n"));

        for (var item : List.of(Map.entry("TRAINING_RECORDS", treinamento), Map.entry("AI_USAGE_LOGS", uso),
                Map.entry("ISSUES", issue), Map.entry("PULL_REQUESTS", pullRequest))) {
            assertThat(adapter.carregar(UUID.randomUUID(), item.getValue(), item.getKey(), "6".repeat(64),
                    "C01", escopo()).status()).isEqualTo("SUCCESS");
        }

        var referencia = csv("issue-referencia.csv", registros().get("ISSUES"));
        var semColaborador = new CargaInicialEscopo(Map.of("P01", "C01"), Map.of(), Set.of(), Set.of());
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), referencia, "ISSUES", "7".repeat(64),
                "C01", semColaborador)).isInstanceOf(CargaInicialException.class);
        var tenantsDivergentes = new CargaInicialEscopo(
                Map.of("P01", "C01"), Map.of("E01", "C02"), Set.of(), Set.of());
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), referencia, "ISSUES", "8".repeat(64),
                "C01", tenantsDivergentes)).isInstanceOf(CargaInicialException.class);
    }

    @Test
    void checksumAusenteOuNaoEncontradoNaoEhConsideradoDuplicado() {
        var respostas = new java.util.concurrent.atomic.AtomicInteger();
        var jdbcSemChecksum = mock(JdbcTemplate.class, invocacao -> {
            if (invocacao.getMethod().getName().equals("queryForObject")) {
                return respostas.getAndIncrement() == 0 ? Integer.valueOf(0) : null;
            }
            return org.mockito.Answers.RETURNS_DEFAULTS.answer(invocacao);
        });
        var semChecksum = new CargaInicialDatasetJdbcAdapter(jdbcSemChecksum);

        assertThat(semChecksum.arquivoJaCarregado("C01", "COMPANIES", "a".repeat(64))).isFalse();
        assertThat(semChecksum.arquivoJaCarregado("C01", "COMPANIES", "b".repeat(64))).isFalse();
        assertThatThrownBy(() -> semChecksum.validarAtorGlobal("admin"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaAtorSemPapelGlobalEBaseNaoMarcadaComoDemonstracao() throws Exception {
        var jdbcNegado = mock(JdbcTemplate.class, invocacao -> {
            if (invocacao.getMethod().getName().equals("queryForObject")) {
                var sql = (String) invocacao.getArgument(0);
                if (sql.contains("auth_users") || sql.contains("demo_tenants")) return Integer.valueOf(0);
                return Long.valueOf(0);
            }
            return org.mockito.Answers.RETURNS_DEFAULTS.answer(invocacao);
        });
        var negado = new CargaInicialDatasetJdbcAdapter(jdbcNegado);
        assertThatThrownBy(() -> negado.validarAtorGlobal("usuario"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("PLATFORM_ADMIN");

        var projeto = csv("projects.csv", registros().get("PROJECTS"));
        assertThatThrownBy(() -> negado.carregar(UUID.randomUUID(), projeto, "PROJECTS", "a".repeat(64),
                "C01", escopo())).isInstanceOf(CargaInicialException.class).hasMessageContaining("demonstração");
    }


    @Test
    void resolveRotuloCorrigidoOuLegadoSomenteNaEmpresaERejeitaAmbiguidade() throws Exception {
        var banco = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:rotulos_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1", "sa", "");
        var consulta = new JdbcTemplate(banco);
        consulta.execute("CREATE TABLE departments (department_id VARCHAR, company_id VARCHAR, department_name VARCHAR)");
        consulta.update("INSERT INTO departments VALUES (?, ?, ?)", "D02", "C02", "JURÍDICO");
        org.mockito.Mockito.doAnswer(invocacao -> {
            var argumentos = invocacao.getArguments();
            return consulta.queryForList((String) argumentos[0], String.class,
                    java.util.Arrays.copyOfRange(argumentos, 2, argumentos.length));
        }).when(jdbc).queryForList(org.mockito.ArgumentMatchers.contains("UPPER(department_name)"),
                eq(String.class), any(Object[].class));
        var arquivo = csv("approved_ai_tools.csv", registros().get("APPROVED_AI_TOOLS")
                .replace("2025-01-01,\n", "2025-01-01,JURIDICO\n"));

        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), arquivo, "APPROVED_AI_TOOLS",
                "a".repeat(64), "C01", escopo())).isInstanceOf(CargaInicialException.class);

        consulta.update("INSERT INTO departments VALUES (?, ?, ?)", "D01", "C01", "JURÍDICO");
        assertThat(adapter.carregar(UUID.randomUUID(), arquivo, "APPROVED_AI_TOOLS",
                "b".repeat(64), "C01", escopo()).status()).isEqualTo("SUCCESS");
        consulta.update("UPDATE departments SET department_name = ? WHERE company_id = ?", "JURIDICO", "C01");
        assertThat(adapter.carregar(UUID.randomUUID(), arquivo, "APPROVED_AI_TOOLS",
                "c".repeat(64), "C01", escopo()).status()).isEqualTo("SUCCESS");
        consulta.update("INSERT INTO departments VALUES (?, ?, ?)", "D03", "C01", "JURÍDICO");
        assertThatThrownBy(() -> adapter.carregar(UUID.randomUUID(), arquivo, "APPROVED_AI_TOOLS",
                "d".repeat(64), "C01", escopo())).isInstanceOf(CargaInicialException.class);
    }

    private Path csv(String nome, String conteudo) throws Exception {
        var arquivo = diretorio.resolve(nome);
        Files.writeString(arquivo, conteudo, StandardCharsets.UTF_8);
        return arquivo;
    }

    private static CargaInicialEscopo escopo() {
        return new CargaInicialEscopo(Map.of("P01", "C01"), Map.of("E01", "C01"), Set.of("T01"), Set.of("M01"));
    }

    private static Map<String, String> registros() {
        var itens = new LinkedHashMap<String, String>();
        itens.put("COMPANIES", "company_id,company_name,industry,company_size,employee_count\nC01,Demo,SaaS,Grande,10\n");
        itens.put("DEPARTMENTS", "department_id,company_id,department_name\nD01,C01,Dados\n");
        itens.put("EMPLOYEES", "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active,usa_ia\nE01,C01,D01,Analista,Pleno,2025-01-01,CC01,true,true\n");
        itens.put("PROJECTS", "project_id,company_id,project_name,project_type,start_date,status\nP01,C01,Projeto,Interno,2025-01-01,Ativo\n");
        itens.put("AI_TOOLS", "ai_tool_id,tool_name,provider,tool_category,licensing_type,is_subscription\nT01,Ferramenta,Provedor,Texto,Consumo (Pay-as-you-go),false\n");
        itens.put("AI_MODELS", "model_id,ai_tool_id,model_name,model_family,input_price_usd_per_1k_tokens,output_price_usd_per_1k_tokens,tipo_cobranca\nM01,T01,Modelo,Familia,0.1,0.2,POR_TOKEN\n");
        itens.put("APPROVED_AI_TOOLS", "company_id,ai_tool_id,approval_status,approval_date,allowed_departments\nC01,T01,Aprovado,2025-01-01,\n");
        itens.put("AI_LICENSES", "company_id,employee_id,ai_tool_id,license_type,assigned_date,expiration_date,license_status\nC01,E01,T01,Individual,2025-01-01,,Ativa\n");
        itens.put("AI_BUDGETS", "company_id,cost_center,year,month,budget_amount\nC01,CC01,2026,1,100\n");
        itens.put("AI_BILLING", "billing_id,company_id,billing_month,provider,ai_tool_id,model_id,cost_center,usage_quantity,total_cost,currency,total_cost_original,currency_original,exchange_rate_to_usd,total_cost_usd,amount_normalized\nB01,C01,2026-01-01,Provedor,T01,M01,CC01,10,1,USD,1,USD,1,1,1\n");
        itens.put("TRAINING_RECORDS", "training_id,employee_id,company_id,course_name,course_category,enrollment_date,completion_date,completion_status,score,duration_hours,score_available\nTR01,E01,C01,Curso,Governanca,2025-01-01,2025-01-02,Concluido,80,2,true\n");
        itens.put("AI_USAGE_LOGS", "usage_id,timestamp,employee_id,company_id,department_id,ai_tool_id,model_id,application,request_count,input_tokens,output_tokens,latency_ms,request_status,project_id,cost_center,latency_available\nU01,2026-01-01 10:00:00,E01,C01,D01,T01,M01,App,1,10,5,100,SUCESSO,P01,CC01,true\n");
        itens.put("SECURITY_EVENTS", "event_id,company_id,employee_id,timestamp,ai_tool_id,event_type,severity,policy_id,action_taken\nS01,C01,E01,2026-01-01 10:00:00,T01,Evento,Baixa,POL01,Registrado\n");
        itens.put("ISSUES", "issue_id,project_id,employee_id,issue_type,priority,created_at,closed_at,status\nI01,P01,E01,Bug,Alta,2026-01-01 10:00:00,2026-01-02 10:00:00,Fechado\n");
        itens.put("PULL_REQUESTS", "pull_request_id,project_id,employee_id,created_at,merged_at,status,files_changed,additions,deletions,review_count,review_count_available\nPR01,P01,E01,2026-01-01 10:00:00,2026-01-02 10:00:00,Merged,1,2,1,2,true\n");
        itens.put("BUILDS", "build_id,project_id,timestamp,status,duration,tests_executed,tests_failed\nBLD01,P01,2026-01-01 10:00:00,Sucesso,30,10,0\n");
        itens.put("DEPLOYMENTS", "deployment_id,project_id,timestamp,environment,status\nDEP01,P01,2026-01-01 10:00:00,Producao,Sucesso\n");
        return Map.copyOf(itens);
    }

    private static String nomeArquivo(String tipo) {
        return Map.of(
                "PROJECTS", "projects.csv", "EMPLOYEES", "employees.csv",
                "APPROVED_AI_TOOLS", "approved_ai_tools.csv", "AI_LICENSES", "ai_licenses.csv",
                "AI_BILLING", "ai_billing.csv", "AI_USAGE_LOGS", "ai_usage_logs.csv",
                "SECURITY_EVENTS", "security_events.csv"
        ).get(tipo);
    }

    private static JdbcTemplate jdbcBemSucedido() {
        return mock(JdbcTemplate.class, invocacao -> {
            var metodo = invocacao.getMethod();
            if (metodo.getName().equals("queryForObject")) {
                var tipo = (Class<?>) invocacao.getArgument(1);
                if (tipo == Integer.class) return 1;
                if (tipo == String.class) return "CARGO-TESTE";
                var sql = (String) invocacao.getArgument(0);
                return sql.contains("approved_ai_tool_id FROM") ? 1L : 0L;
            }
            if (metodo.getName().equals("batchUpdate") && metodo.getReturnType() == int[][].class) {
                @SuppressWarnings("unchecked")
                var valores = (List<List<Object>>) invocacao.getArgument(1);
                @SuppressWarnings("unchecked")
                var setter = (ParameterizedPreparedStatementSetter<List<Object>>) invocacao.getArgument(3);
                var statement = mock(PreparedStatement.class);
                for (var linha : valores) setter.setValues(statement, linha);
                return valores.stream().map(linha -> new int[]{1}).toArray(int[][]::new);
            }
            if (metodo.getName().equals("update")) return 1;
            if (metodo.getName().equals("queryForList")) {
                var sql = (String) invocacao.getArgument(0);
                return sql.contains("approved_ai_tool_departments") ? List.of() : List.of("D01");
            }
            return org.mockito.Answers.RETURNS_DEFAULTS.answer(invocacao);
        });
    }

    private static Object eqObject(Object valor) {
        return org.mockito.ArgumentMatchers.eq(valor);
    }
}
