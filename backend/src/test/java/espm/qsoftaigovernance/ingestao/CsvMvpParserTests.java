package espm.qsoftaigovernance.ingestao;

import espm.qsoftaigovernance.governanca.application.ValidarConsumoIaUseCase;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.infrastructure.CsvMvpParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class CsvMvpParserTests {

    private static final String EMPRESA = "TENANT-1";
    private final ValidarConsumoIaUseCase validarConsumo = mock(ValidarConsumoIaUseCase.class);
    private final CsvMvpParser parser = new CsvMvpParser(validarConsumo);

    @ParameterizedTest(name = "reconhece {0} como {1}")
    @MethodSource("arquivosValidos")
    void reconheceEValidaCadaUmDosDezesseteTipos(
            String nomeArquivo,
            TipoArquivoCsv tipo,
            String cabecalho,
            String linha
    ) {
        var resultado = parser.analisar(
                nomeArquivo,
                (cabecalho + "\n" + linha + "\n").getBytes(StandardCharsets.UTF_8),
                EMPRESA
        );

        assertThat(resultado.tipo()).isEqualTo(tipo);
        assertThat(resultado.versao()).isEqualTo("v1");
        assertThat(resultado.linhas()).singleElement().satisfies(registro -> {
            assertThat(registro.valida()).isTrue();
            assertThat(registro.erro()).isNull();
            assertThat(registro.registro()).containsKeys(tipo.colunas().toArray(String[]::new));
        });
    }

    @Test
    void rejeitaTipoDesconhecidoComMotivoExplicito() {
        assertThatThrownBy(() -> parser.analisar(
                "clientes.csv", "id,nome\n1,Cliente\n".getBytes(StandardCharsets.UTF_8), EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro -> {
            assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.TIPO_ARQUIVO_DESCONHECIDO);
            assertThat(erro.getMessage()).contains("não é reconhecido");
        });
    }

    @Test
    void rejeitaEsquemaIncompativelAntesDeProduzirLinhas() {
        assertThatThrownBy(() -> parser.analisar(
                "employees.csv",
                "company_id,company_name\nTENANT-1,Empresa\n".getBytes(StandardCharsets.UTF_8),
                EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro -> {
            assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.ESQUEMA_INVALIDO);
            assertThat(erro.getMessage()).contains("versão v1", "employees.csv");
        });
    }

    @ParameterizedTest
    @MethodSource("arquivosSemDados")
    void rejeitaArquivoSemCabecalhoOuSemLinhasDeDados(String conteudo, ImportacaoException.Tipo tipo) {
        assertThatThrownBy(() -> parser.analisar(
                "companies.csv", conteudo.getBytes(StandardCharsets.UTF_8), EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro -> assertThat(erro.tipo()).isEqualTo(tipo));
    }

    @ParameterizedTest
    @MethodSource("cabecalhosInvalidos")
    void rejeitaCabecalhoVazioDuplicadoOuIncompativel(String cabecalho) {
        assertThatThrownBy(() -> parser.analisar(
                "companies.csv", (cabecalho + "\nTENANT-1,Empresa,Tecnologia,M,10\n")
                        .getBytes(StandardCharsets.UTF_8), EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro ->
                assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.ESQUEMA_INVALIDO));
    }

    @Test
    void registraLinhaComQuantidadeDeColunasDiferenteComoInvalida() {
        var resultado = parser.analisar(
                "companies.csv",
                ("company_id,company_name,industry,company_size,employee_count\n"
                        + "TENANT-1,Empresa\n").getBytes(StandardCharsets.UTF_8),
                EMPRESA
        );

        assertThat(resultado.linhas()).singleElement().satisfies(linha -> {
            assertThat(linha.valida()).isFalse();
            assertThat(linha.erro()).contains("Quantidade de colunas");
        });
    }

    @Test
    void ignoraLinhaTotalmenteVaziaEExigeAoMenosUmRegistro() {
        assertThatThrownBy(() -> parser.analisar(
                "companies.csv",
                ("company_id,company_name,industry,company_size,employee_count\n,,,,\n")
                        .getBytes(StandardCharsets.UTF_8),
                EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro ->
                assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.REQUISICAO_INVALIDA));
    }

    @Test
    void identificaChaveDuplicadaETenantDivergenteSemPersistirConteudo() {
        var resultado = parser.analisar(
                "companies.csv",
                ("company_id,company_name,industry,company_size,employee_count\n"
                        + "TENANT-1,Empresa,Tecnologia,M,10\n"
                        + "TENANT-1,Outra,Tecnologia,M,20\n"
                        + "TENANT-2,Outra,Tecnologia,M,20\n").getBytes(StandardCharsets.UTF_8),
                EMPRESA
        );

        assertThat(resultado.linhas()).hasSize(3);
        assertThat(resultado.linhas().get(0).valida()).isTrue();
        assertThat(resultado.linhas().get(1).erro()).contains("duplicado");
        assertThat(resultado.linhas().get(2).erro()).contains("tenant autenticado");
    }

    @ParameterizedTest(name = "rejeita formato de {0}")
    @MethodSource("camposComFormatoInvalido")
    void registraTiposInvalidosComoErroDaLinha(String nome, String arquivo, String cabecalho, String linha) {
        var resultado = parser.analisar(
                arquivo, (cabecalho + "\n" + linha + "\n").getBytes(StandardCharsets.UTF_8), EMPRESA
        );

        assertThat(resultado.linhas()).singleElement().satisfies(registro -> {
            assertThat(registro.valida()).isFalse();
            assertThat(registro.erro()).containsAnyOf(nome, "booleano");
        });
    }

    @Test
    void preservaVirgulaAspasEscapadasQuebraDeLinhaCrLfEBom() {
        var conteudo = "\uFEFFcompany_id,company_name,industry,company_size,employee_count\r\n"
                + "TENANT-1,\"Empresa, \"\"IA\"\"\nBrasil\",Tecnologia,M,10\r\n";

        var resultado = parser.analisar("companies.csv", conteudo.getBytes(StandardCharsets.UTF_8), EMPRESA);

        assertThat(resultado.linhas()).singleElement().satisfies(linha -> {
            assertThat(linha.valida()).isTrue();
            assertThat(linha.registro().get("company_name")).isEqualTo("Empresa, \"IA\"\nBrasil");
        });
    }

    @ParameterizedTest
    @MethodSource("csvsMalformados")
    void rejeitaPosicoesInvalidasDeAspas(String conteudo, String mensagem) {
        assertThatThrownBy(() -> parser.analisar(
                "companies.csv", conteudo.getBytes(StandardCharsets.UTF_8), EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro -> {
            assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.REQUISICAO_INVALIDA);
            assertThat(erro.getMessage()).contains(mensagem);
        });
    }

    @Test
    void rejeitaConteudoQueNaoEhUtf8() {
        assertThatThrownBy(() -> parser.analisar(
                "companies.csv", new byte[]{(byte) 0xC3, 0x28}, EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro -> {
            assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.REQUISICAO_INVALIDA);
            assertThat(erro.getMessage()).contains("UTF-8");
        });
    }

    @Test
    void converteUsoIaComOpcionaisVaziosEExecutaValidacaoDeNegocio() {
        var cabecalho = "usage_id,timestamp,employee_id,company_id,department_id,ai_tool_id,model_id,"
                + "application,request_count,input_tokens,output_tokens,latency_ms,request_status,project_id,cost_center";
        var linha = "U1,2026-01-01T10:00:00,E1,TENANT-1,D1,T1,M1,Aplicacao,1,2,3,,success,,";

        var resultado = parser.analisar(
                "ai_usage_logs.csv", (cabecalho + "\n" + linha).getBytes(StandardCharsets.UTF_8), EMPRESA
        );

        assertThat(resultado.linhas()).singleElement().satisfies(item -> {
            assertThat(item.valida()).isTrue();
            assertThat(item.consumoIa().projetoId()).isNull();
            assertThat(item.consumoIa().centroCusto()).isNull();
            assertThat(item.consumoIa().latenciaMs()).isNull();
        });
        verify(validarConsumo).validar(any());
    }

    @Test
    void converteFalhaDaValidacaoDeConsumoEmLinhaInvalidaComChave() {
        doThrow(new IllegalArgumentException("fora do contrato")).when(validarConsumo).validar(any());
        var cabecalho = "usage_id,timestamp,employee_id,company_id,department_id,ai_tool_id,model_id,"
                + "application,request_count,input_tokens,output_tokens,latency_ms,request_status,project_id,cost_center";
        var linha = "U1,2026-01-01 10:00:00,E1,TENANT-1,D1,T1,M1,Aplicacao,1,2,3,4.5,success,P1,CC-1";

        var resultado = parser.analisar(
                "ai_usage_logs.csv", (cabecalho + "\n" + linha).getBytes(StandardCharsets.UTF_8), EMPRESA
        );

        assertThat(resultado.linhas()).singleElement().satisfies(item -> {
            assertThat(item.valida()).isFalse();
            assertThat(item.erro()).contains("fora do contrato permitido");
            assertThat(item.chaveRegistro()).isEqualTo("U1");
        });
    }

    @Test
    void rejeitaArquivoAcimaDeDezMilLinhasDeDados() {
        var cabecalho = "company_id,company_name,industry,company_size,employee_count\n";
        var linha = "TENANT-1,Empresa,Tecnologia,M,10\n";
        var conteudo = cabecalho + linha.repeat(10_001);

        assertThatThrownBy(() -> parser.analisar(
                "companies.csv", conteudo.getBytes(StandardCharsets.UTF_8), EMPRESA
        )).isInstanceOfSatisfying(ImportacaoException.class, erro ->
                assertThat(erro.tipo()).isEqualTo(ImportacaoException.Tipo.ARQUIVO_MUITO_GRANDE));
    }

    private static Stream<Arguments> arquivosSemDados() {
        return Stream.of(
                Arguments.of("", ImportacaoException.Tipo.ESQUEMA_INVALIDO),
                Arguments.of("company_id,company_name,industry,company_size,employee_count\n",
                        ImportacaoException.Tipo.REQUISICAO_INVALIDA)
        );
    }

    private static Stream<String> cabecalhosInvalidos() {
        return Stream.of(
                "company_id,,industry,company_size,employee_count",
                "company_id,company_name,industry,company_size,company_id",
                "company_id,company_name,industry,company_size"
        );
    }

    private static Stream<Arguments> camposComFormatoInvalido() {
        return Stream.of(
                Arguments.of("company_id", "companies.csv",
                        "company_id,company_name,industry,company_size,employee_count",
                        ",Empresa,Tecnologia,M,10"),
                Arguments.of("employee_count", "companies.csv",
                        "company_id,company_name,industry,company_size,employee_count",
                        "TENANT-1,Empresa,Tecnologia,M,dez"),
                Arguments.of("input_price", "ai_models.csv",
                        "model_id,ai_tool_id,model_name,model_family,input_price_usd_per_1k_tokens,output_price_usd_per_1k_tokens",
                        "M1,T1,Modelo,GPT,invalido,0.02"),
                Arguments.of("hire_date", "employees.csv",
                        "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active",
                        "E1,TENANT-1,D1,Dev,Pleno,2026-02-30,CC-1,true"),
                Arguments.of("timestamp", "security_events.csv",
                        "event_id,company_id,employee_id,timestamp,ai_tool_id,event_type,severity,policy_id,action_taken",
                        "S1,TENANT-1,E1,ontem,T1,Bloqueio,Alta,P1,Bloqueado"),
                Arguments.of("billing_month", "ai_billing.csv",
                        "billing_id,company_id,billing_month,provider,ai_tool_id,model_id,cost_center,usage_quantity,total_cost,currency",
                        "B1,TENANT-1,2026-13,Provedor,T1,M1,CC-1,100,20.5,USD"),
                Arguments.of("active", "employees.csv",
                        "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active",
                        "E1,TENANT-1,D1,Dev,Pleno,2026-01-01,CC-1,sim")
        );
    }

    private static Stream<Arguments> csvsMalformados() {
        var cabecalho = "company_id,company_name,industry,company_size,employee_count\n";
        return Stream.of(
                Arguments.of(cabecalho + "TENANT-1,\"Empresa\"x,Tecnologia,M,10\n", "após"),
                Arguments.of(cabecalho + "TENANT-1,Em\"presa,Tecnologia,M,10\n", "posição inválida"),
                Arguments.of(cabecalho + "TENANT-1,\"Empresa,Tecnologia,M,10", "não finalizadas")
        );
    }

    private static Stream<Arguments> arquivosValidos() {
        return Stream.of(
                arquivo("companies.csv", TipoArquivoCsv.COMPANIES,
                        "company_id,company_name,industry,company_size,employee_count",
                        "TENANT-1,Empresa,Tecnologia,Pequena,10"),
                arquivo("departments.csv", TipoArquivoCsv.DEPARTMENTS,
                        "department_id,company_id,department_name",
                        "D1,TENANT-1,Engenharia"),
                arquivo("employees.csv", TipoArquivoCsv.EMPLOYEES,
                        "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active",
                        "E1,TENANT-1,D1,Desenvolvedor,Pleno,2026-01-01,CC-1,true"),
                arquivo("ai_tools.csv", TipoArquivoCsv.AI_TOOLS,
                        "ai_tool_id,tool_name,provider,tool_category,licensing_type",
                        "T1,Ferramenta,Provedor,Assistente,Consumo"),
                arquivo("ai_models.csv", TipoArquivoCsv.AI_MODELS,
                        "model_id,ai_tool_id,model_name,model_family,input_price_usd_per_1k_tokens,output_price_usd_per_1k_tokens",
                        "M1,T1,Modelo,GPT,0.01,0.02"),
                arquivo("ai_usage_logs.csv", TipoArquivoCsv.AI_USAGE_LOGS,
                        "usage_id,timestamp,employee_id,company_id,department_id,ai_tool_id,model_id,application,request_count,input_tokens,output_tokens,latency_ms,request_status,project_id,cost_center",
                        "U1,2026-01-01 10:00:00,E1,TENANT-1,D1,T1,M1,Aplicacao,1,2,3,4.5,success,,CC-1"),
                arquivo("ai_billing.csv", TipoArquivoCsv.AI_BILLING,
                        "billing_id,company_id,billing_month,provider,ai_tool_id,model_id,cost_center,usage_quantity,total_cost,currency",
                        "B1,TENANT-1,2026-01,Provedor,T1,M1,CC-1,100,20.5,USD"),
                arquivo("ai_budgets.csv", TipoArquivoCsv.AI_BUDGETS,
                        "company_id,cost_center,year,month,budget_amount",
                        "TENANT-1,CC-1,2026,1,1000"),
                arquivo("ai_licenses.csv", TipoArquivoCsv.AI_LICENSES,
                        "company_id,employee_id,ai_tool_id,license_type,assigned_date,expiration_date,license_status",
                        "TENANT-1,E1,T1,Enterprise,2026-01-01,,Ativa"),
                arquivo("training_records.csv", TipoArquivoCsv.TRAINING_RECORDS,
                        "training_id,employee_id,company_id,course_name,course_category,enrollment_date,completion_date,completion_status,score,duration_hours",
                        "TR1,E1,TENANT-1,Curso,IA,2026-01-01,,Em Andamento,,10.5"),
                arquivo("approved_ai_tools.csv", TipoArquivoCsv.APPROVED_AI_TOOLS,
                        "company_id,ai_tool_id,approval_status,approval_date,allowed_departments",
                        "TENANT-1,T1,Aprovado,2026-01-01,D1"),
                arquivo("security_events.csv", TipoArquivoCsv.SECURITY_EVENTS,
                        "event_id,company_id,employee_id,timestamp,ai_tool_id,event_type,severity,policy_id,action_taken",
                        "S1,TENANT-1,E1,2026-01-01 10:00:00,T1,Bloqueio,Alta,P1,Bloqueado"),
                arquivo("projects.csv", TipoArquivoCsv.PROJECTS,
                        "project_id,company_id,project_name,project_type,start_date,status",
                        "P1,TENANT-1,Projeto,Cliente,2026-01-01,Ativo"),
                arquivo("pull_requests.csv", TipoArquivoCsv.PULL_REQUESTS,
                        "pull_request_id,project_id,employee_id,created_at,merged_at,status,files_changed,additions,deletions,review_count",
                        "PR1,P1,E1,2026-01-01 10:00:00,,Aberto,1,2,3,"),
                arquivo("issues.csv", TipoArquivoCsv.ISSUES,
                        "issue_id,project_id,employee_id,issue_type,priority,created_at,closed_at,status",
                        "I1,P1,E1,Bug,Alta,2026-01-01 10:00:00,,Aberto"),
                arquivo("builds.csv", TipoArquivoCsv.BUILDS,
                        "build_id,project_id,timestamp,status,duration,tests_executed,tests_failed",
                        "BU1,P1,2026-01-01 10:00:00,Sucesso,10,5,0"),
                arquivo("deployments.csv", TipoArquivoCsv.DEPLOYMENTS,
                        "deployment_id,project_id,timestamp,environment,status",
                        "DEP1,P1,2026-01-01 10:00:00,Producao,Sucesso")
        );
    }

    private static Arguments arquivo(
            String nome,
            TipoArquivoCsv tipo,
            String cabecalho,
            String linha
    ) {
        return Arguments.of(nome, tipo, cabecalho, linha);
    }
}
