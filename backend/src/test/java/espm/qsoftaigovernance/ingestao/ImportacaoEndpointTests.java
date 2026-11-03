package espm.qsoftaigovernance.ingestao;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import io.micrometer.core.instrument.MeterRegistry;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.AnalisarArquivoCommand;
import espm.qsoftaigovernance.ingestao.application.internal.RegistrarTentativaImportacaoService;
import espm.qsoftaigovernance.ingestao.infrastructure.HistoricoImportacaoJdbcService;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_importacao_http;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "server.tomcat.max-swallow-size=8MB"
})
@ActiveProfiles("test")
class ImportacaoEndpointTests {

    private static final String CABECALHO = """
            usage_id,timestamp,employee_id,company_id,department_id,ai_tool_id,model_id,application,request_count,input_tokens,output_tokens,latency_ms,request_status,project_id,cost_center""";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SENHA = "senha-importacao-segura";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper json;

    @Autowired
    private RegistrarTentativaImportacaoService registrarTentativa;

    @Autowired
    private HistoricoImportacaoJdbcService historicoJdbc;

    @Autowired
    private MeterRegistry meterRegistry;

    private String prefixo;
    private String tokenA;
    private String tokenB;
    private String tokenAdminA;
    private String tokenAdminB;

    @BeforeEach
    void preparar() throws Exception {
        prefixo = "IMP-" + UUID.randomUUID().toString().substring(0, 8);
        for (var grupo : new String[]{"A", "B"}) {
            jdbc.update("INSERT INTO companies VALUES (?, ?, 'Tecnologia', 'Pequena', 1)",
                    id("C" + grupo), "Empresa " + grupo + " " + prefixo);
            jdbc.update("""
                    INSERT INTO departments (
                        department_id, company_id, department_name, department_name_normalized
                    ) VALUES (?, ?, ?, LOWER(?))
                    """,
                    id("D" + grupo), id("C" + grupo), "Engenharia " + grupo, "Engenharia " + grupo);
            jdbc.update("""
                    INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                           hire_date, cost_center, active)
                    VALUES (?, ?, ?, ?, 'Pleno', DATE '2026-01-01', 'CC-1', TRUE)
                    """, id("E" + grupo), id("C" + grupo), id("D" + grupo), paraEmpresa(jdbc, id("C" + grupo)));
            jdbc.update("""
                    INSERT INTO projects (project_id, company_id, project_name, project_type, start_date, status)
                    VALUES (?, ?, 'Projeto importação', 'Software', DATE '2026-01-01', 'Ativo')
                    """, id("P" + grupo), id("C" + grupo));
            jdbc.update("""
                    INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                    VALUES (?, ?, 'Provedor', 'Assistente', 'Consumo (Pay-as-you-go)')
                    """, id("T" + grupo), "Ferramenta " + grupo + " " + prefixo);
            jdbc.update("""
                    INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                    VALUES (?, ?, 'Modelo', 'Família')
                    """, id("M" + grupo), id("T" + grupo));
            jdbc.update("""
                    INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active)
                    VALUES (?, ?, ?, ?, TRUE)
                    """, id("E" + grupo), id("C" + grupo), email(grupo), passwordEncoder.encode(SENHA));
            jdbc.update("""
                    INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority,
                                           hire_date, cost_center, active)
                    VALUES (?, ?, ?, ?, 'Sênior', DATE '2026-01-01', 'CC-1', TRUE)
                    """, id("ADMIN-" + grupo), id("C" + grupo), id("D" + grupo), paraEmpresa(jdbc, id("C" + grupo)));
            jdbc.update("""
                    INSERT INTO auth_users (
                        user_id, company_id, email_normalized, password_hash, access_role, active
                    ) VALUES (?, ?, ?, ?, 'TENANT_ADMIN', TRUE)
                    """, id("ADMIN-" + grupo), id("C" + grupo), emailAdmin(grupo), passwordEncoder.encode(SENHA));
        }
        tokenA = autenticar("A");
        tokenB = autenticar("B");
        tokenAdminA = autenticarEmail(emailAdmin("A"));
        tokenAdminB = autenticarEmail(emailAdmin("B"));
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM import_attempt_history WHERE company_id IN (?, ?)", id("CA"), id("CB"));
        jdbc.update("DELETE FROM import_batches WHERE company_id IN (?, ?)", id("CA"), id("CB"));
        jdbc.update("DELETE FROM ai_usage_logs WHERE company_id IN (?, ?)", id("CA"), id("CB"));
        for (var grupo : new String[]{"A", "B"}) {
            jdbc.update("DELETE FROM authentication_login_events WHERE company_id = ?", id("C" + grupo));
            jdbc.update("DELETE FROM refresh_tokens WHERE user_id IN (?, ?)",
                    id("E" + grupo), id("ADMIN-" + grupo));
            jdbc.update("DELETE FROM auth_users WHERE company_id = ?", id("C" + grupo));
            jdbc.update("DELETE FROM ai_models WHERE model_id = ?", id("M" + grupo));
            jdbc.update("DELETE FROM ai_tools WHERE ai_tool_id = ?", id("T" + grupo));
            jdbc.update("DELETE FROM projects WHERE project_id = ?", id("P" + grupo));
            jdbc.update("DELETE FROM employees WHERE company_id = ?", id("C" + grupo));
            jdbc.update("DELETE FROM job_roles WHERE company_id = ?", id("C" + grupo));
            jdbc.update("DELETE FROM departments WHERE department_id = ?", id("D" + grupo));
            jdbc.update("DELETE FROM companies WHERE company_id = ?", id("C" + grupo));
        }
    }

    @Test
    void uploadPreviewConfirmacaoResultadoEHistoricoPreservamOLoteValidado() throws Exception {
        var sucessosAntes = contadorImportacoes("success");
        var upload = upload(csv(id("U1"), id("CA")), id("CA"), tokenA);
        assertThat(upload.statusCode()).isEqualTo(201);
        assertThat(upload.headers().firstValue("X-Import-Attempt-Id").orElseThrow()).isNotBlank();
        assertThat(upload.headers().firstValue("Location").orElseThrow()).contains("/api/v1/importacoes/");
        assertThat(contadorImportacoes("success") - sucessosAntes).isEqualTo(1);
        assertThat(meterRegistry.get("qsoft.importacoes.ativas").gauge().value()).isZero();
        var lote = json.readTree(upload.body());
        var loteId = lote.get("id").asString();
        assertThat(lote.get("status").asString()).isEqualTo("PRONTO");
        assertThat(lote.get("versaoProcessamento").asInt()).isOne();
        assertThat(lote.get("loteAnteriorId").isNull()).isTrue();
        assertThat(lote.get("loteDuplicadoDeId").isNull()).isTrue();
        assertThat(lote.get("totalLinhas").asInt()).isOne();
        assertThat(quantidadeFinal()).isZero();

        var preview = get("/" + loteId + "/preview", id("CA"), tokenA);
        assertThat(preview.statusCode()).isEqualTo(200);
        var linha = json.readTree(preview.body()).get("linhas").get(0);
        assertThat(linha.get("valida").asBoolean()).isTrue();
        assertThat(linha.get("dados").get("id").asString()).isEqualTo(id("U1"));
        assertThat(linha.get("dados").get("aplicacao").asString()).isEqualTo("Editor, IA");
        assertThat(quantidadeFinal()).isZero();

        var confirmacao = acao(loteId, "confirmacao", id("CA"), tokenA);
        assertThat(confirmacao.statusCode()).isEqualTo(200);
        assertThat(json.readTree(confirmacao.body()).get("status").asString()).isEqualTo("CONFIRMADO");
        assertThat(quantidadeFinal()).isOne();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_usage_logs WHERE usage_id = ? AND application = ?",
                Integer.class, id("U1"), "Editor, IA")).isOne();

        var resultado = get("/" + loteId, id("CA"), tokenA);
        assertThat(json.readTree(resultado.body()).get("status").asString()).isEqualTo("CONFIRMADO");
        var historico = get("", id("CA"), tokenA);
        assertThat(json.readTree(historico.body()).get("totalElementos").asLong()).isOne();
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("usuarioId").asString()).isEqualTo(id("EA"));
        assertThat(tentativa.get("empresaId").asString()).isEqualTo(id("CA"));
        assertThat(tentativa.get("loteId").asString()).isEqualTo(loteId);
        assertThat(tentativa.get("nomeArquivo").asString()).isEqualTo("ai_usage_logs.csv");
        assertThat(tentativa.get("versaoProcessamento").asInt()).isOne();
        assertThat(tentativa.get("status").asString()).isEqualTo("CONFIRMADO");
        assertThat(tentativa.get("finalizadaEm").isNull()).isFalse();
        assertThat(tentativa.get("total").asInt()).isOne();
        assertThat(tentativa.get("aceitos").asInt()).isOne();
        assertQueReconcilia(tentativa);
        var relatorio = json.readTree(relatorio(id("CA"), tokenA).body());
        assertThat(relatorio.get("tentativas").asLong()).isOne();
        assertThat(relatorio.get("aceitos").asLong()).isOne();
        assertQueReconcilia(relatorio);
        assertErro(acao(loteId, "confirmacao", id("CA"), tokenA), 422);
        assertThat(quantidadeFinal()).isOne();
    }

    @Test
    void homologaCicloE2EDosDezesseteCsvsComTenantIdempotenciaErrosERelatorio() throws Exception {
        var lotes = new LinkedHashMap<String, String>();
        for (var arquivo : arquivosE2e().entrySet()) {
            var resposta = upload(arquivo.getValue(), arquivo.getKey(), id("CA"), tokenA);
            assertThat(resposta.statusCode()).as(arquivo.getKey()).isEqualTo(201);
            var lote = json.readTree(resposta.body());
            assertThat(lote.get("nomeArquivo").asString()).isEqualTo(arquivo.getKey());
            assertThat(lote.get("status").asString()).isEqualTo("PRONTO");
            assertThat(lote.get("linhasValidas").asInt()).isOne();
            assertThat(lote.get("empresaId").asString()).isEqualTo(id("CA"));
            var loteId = lote.get("id").asString();
            lotes.put(arquivo.getKey(), loteId);
            var preview = json.readTree(get("/" + loteId + "/preview", id("CA"), tokenA).body());
            assertThat(preview.get("linhas")).as(arquivo.getKey()).singleElement()
                    .satisfies(linha -> assertThat(linha.get("valida").asBoolean()).isTrue());
        }

        assertThat(lotes).hasSize(17);
        for (var lote : lotes.entrySet()) {
            if (!lote.getKey().equals("ai_usage_logs.csv")) {
                var rejeicao = acao(lote.getValue(), "confirmacao", id("CA"), tokenA);
                assertErro(rejeicao, 422);
                assertThat(json.readTree(rejeicao.body()).get("detail").asString())
                        .contains("disponível", "persistência");
            }
        }

        var loteConsumo = lotes.get("ai_usage_logs.csv");
        assertThat(acao(loteConsumo, "confirmacao", id("CA"), tokenA).statusCode()).isEqualTo(200);
        assertThat(quantidadeFinal()).isOne();

        var reenvio = upload(arquivosE2e().get("ai_usage_logs.csv"),
                "ai_usage_logs.csv", id("CA"), tokenA);
        assertThat(reenvio.statusCode()).isEqualTo(200);
        assertThat(json.readTree(reenvio.body()).get("status").asString()).isEqualTo("DUPLICADO");
        assertThat(quantidadeFinal()).isOne();
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM import_batch_rows linha
                JOIN import_batches lote ON lote.batch_id = linha.batch_id
                WHERE lote.company_id = ?
                """, Integer.class, id("CA"))).isEqualTo(17);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_billing WHERE company_id = ?", Integer.class, id("CA"))).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM security_events WHERE company_id = ?", Integer.class, id("CA"))).isZero();

        var referenciaInvalida = arquivosE2e().get("ai_usage_logs.csv")
                .replace(id("EA"), id("FUNCIONARIO-INEXISTENTE"));
        var loteInvalido = json.readTree(upload(referenciaInvalida,
                "ai_usage_logs.csv", id("CA"), tokenA).body());
        assertThat(loteInvalido.get("status").asString()).isEqualTo("COM_ERROS");
        var previewInvalido = json.readTree(get("/" + loteInvalido.get("id").asString()
                + "/preview", id("CA"), tokenA).body());
        assertThat(previewInvalido.get("linhas").get(0).get("erro").asString())
                .contains("employee_id", "não existe");
        assertErro(acao(loteInvalido.get("id").asString(), "confirmacao", id("CA"), tokenA), 422);
        assertThat(quantidadeFinal()).isOne();

        var esquemaInvalido = upload("company_id,nome\n" + id("CA") + ",Empresa\n",
                "companies.csv", id("CA"), tokenA);
        assertErro(esquemaInvalido, 400);
        assertThat(quantidadeFinal()).isOne();

        assertErro(get("/" + loteConsumo, id("CB"), tokenA), 403);
        assertErro(get("/" + loteConsumo, id("CB"), tokenB), 404);

        var relatorio = json.readTree(relatorio(id("CA"), tokenA).body());
        assertThat(relatorio.get("tentativas").asLong()).isEqualTo(20);
        assertQueReconcilia(relatorio);
    }

    @Test
    void administradorDoTenantConsultaImportacoesSemReceberPermissaoDeUploadOuCrossTenant() throws Exception {
        var lote = json.readTree(upload(csv(id("U-ADMIN"), id("CA")), id("CA"), tokenA).body());

        assertThat(get("/tentativas", id("CA"), tokenAdminA).statusCode()).isEqualTo(200);
        assertThat(get("/" + lote.get("id").asString(), id("CA"), tokenAdminA).statusCode()).isEqualTo(200);
        assertErro(get("/tentativas", id("CB"), tokenAdminA), 403);
        assertErro(get("/tentativas", id("CA"), tokenAdminB), 403);
        assertThat(upload(csv(id("U-ADMIN-NEGADO"), id("CA")), id("CA"), tokenAdminA).statusCode())
                .isEqualTo(403);
        assertThat(quantidadeFinal()).isZero();
    }

    @Test
    void reenvioDoMesmoArquivoCriaTentativaRastreavelSemDuplicarStagingOuCargaFinal() throws Exception {
        var conteudo = csv(id("UIDEMP"), id("CA"));
        var primeiro = json.readTree(upload(conteudo, id("CA"), tokenA).body());
        var loteCanonicoId = primeiro.get("id").asString();

        assertThat(acao(loteCanonicoId, "confirmacao", id("CA"), tokenA).statusCode()).isEqualTo(200);
        var reenvio = upload(conteudo, id("CA"), tokenA);

        assertThat(reenvio.statusCode()).isEqualTo(200);
        var duplicado = json.readTree(reenvio.body());
        var loteDuplicadoId = duplicado.get("id").asString();
        assertThat(loteDuplicadoId).isNotEqualTo(loteCanonicoId);
        assertThat(duplicado.get("status").asString()).isEqualTo("DUPLICADO");
        assertThat(duplicado.get("versaoProcessamento").asInt()).isOne();
        assertThat(duplicado.get("loteAnteriorId").isNull()).isTrue();
        assertThat(duplicado.get("loteDuplicadoDeId").asString()).isEqualTo(loteCanonicoId);
        assertThat(duplicado.get("totalLinhas").asInt()).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_batches WHERE company_id = ?", Integer.class, id("CA")))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM import_batch_rows linha
                JOIN import_batches lote ON lote.batch_id = linha.batch_id
                WHERE lote.company_id = ?
                """, Integer.class, id("CA"))).isOne();
        assertThat(quantidadeFinal()).isOne();

        var preview = json.readTree(get("/" + loteDuplicadoId + "/preview", id("CA"), tokenA).body());
        assertThat(preview.get("totalElementos").asInt()).isZero();
        assertThat(preview.get("linhas")).isEmpty();
        assertErro(acao(loteDuplicadoId, "confirmacao", id("CA"), tokenA), 422);
        assertThat(quantidadeFinal()).isOne();
    }

    @Test
    void arquivoCorrigidoCriaNovaVersaoVinculadaEPodeSerConfirmado() throws Exception {
        var usoId = id("UCORRIGIDO");
        var invalido = csv(usoId, id("CA")).replace(",1,120,80,", ",valor-invalido,120,80,");
        var loteAnterior = json.readTree(upload(invalido, id("CA"), tokenA).body());
        var loteAnteriorId = loteAnterior.get("id").asString();
        assertThat(loteAnterior.get("status").asString()).isEqualTo("COM_ERROS");
        assertThat(loteAnterior.get("versaoProcessamento").asInt()).isOne();

        var correcao = upload(csv(usoId, id("CA")), "ai_usage_logs.csv", id("CA"), tokenA, loteAnteriorId);

        assertThat(correcao.statusCode()).isEqualTo(201);
        var novaVersao = json.readTree(correcao.body());
        var novaVersaoId = novaVersao.get("id").asString();
        assertThat(novaVersao.get("status").asString()).isEqualTo("PRONTO");
        assertThat(novaVersao.get("versaoProcessamento").asInt()).isEqualTo(2);
        assertThat(novaVersao.get("loteAnteriorId").asString()).isEqualTo(loteAnteriorId);
        assertThat(novaVersao.get("loteDuplicadoDeId").isNull()).isTrue();
        assertThat(acao(novaVersaoId, "confirmacao", id("CA"), tokenA).statusCode()).isEqualTo(200);
        assertThat(quantidadeFinal()).isOne();
        var tentativas = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens");
        var tentativaCorrigida = tentativas.get(0);
        assertThat(tentativaCorrigida.get("status").asString()).isEqualTo("CONFIRMADO");
        assertThat(tentativaCorrigida.get("corrigidos").asInt()).isOne();
        assertThat(tentativaCorrigida.get("contagemCorrigidosCompleta").asBoolean()).isTrue();
        assertThat(tentativaCorrigida.get("aceitos").asInt()).isZero();
        assertQueReconcilia(tentativaCorrigida);

        var outraCorrecao = csv(usoId + "-2", id("CA"));
        var conflito = upload(
                outraCorrecao, "ai_usage_logs.csv", id("CA"), tokenA, loteAnteriorId
        );
        assertErro(conflito, 409);
        assertThat(json.readTree(conflito.body()).get("codigo").asString())
                .isEqualTo("IMPORTACAO_CONFLITO_REPROCESSAMENTO");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_batches WHERE company_id = ?", Integer.class, id("CA")))
                .isEqualTo(2);
        assertThat(quantidadeFinal()).isOne();
    }

    @Test
    void correcaoSegueChaveDeNegocioMesmoComReordenacaoESubstituicao() throws Exception {
        var usoCorrigido = id("U-CORR");
        var usoMantido = id("U-MANT");
        var usoNovo = id("U-NOVO");
        var anteriorCsv = CABECALHO + "\n"
                + linhaCsv(usoCorrigido, id("CA")).replace(",1,120,80,", ",invalido,120,80,") + "\n"
                + linhaCsv(usoMantido, id("CA")) + "\n";
        var anterior = json.readTree(upload(anteriorCsv, id("CA"), tokenA).body()).get("id").asString();
        var novaVersaoCsv = CABECALHO + "\n" + linhaCsv(usoMantido, id("CA")) + "\n"
                + linhaCsv(usoNovo, id("CA")) + "\n" + linhaCsv(usoCorrigido, id("CA")) + "\n";
        var novo = json.readTree(upload(novaVersaoCsv, "ai_usage_logs.csv", id("CA"), tokenA, anterior)
                .body()).get("id").asString();

        assertThat(acao(novo, "confirmacao", id("CA"), tokenA).statusCode()).isEqualTo(200);
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("corrigidos").asInt()).isOne();
        assertThat(tentativa.get("aceitos").asInt()).isEqualTo(2);
        assertQueReconcilia(tentativa);
    }

    @Test
    void substituicaoNaMesmaPosicaoNaoEhContadaComoCorrecao() throws Exception {
        var invalido = csv(id("U-ANTIGO"), id("CA"))
                .replace(",1,120,80,", ",invalido,120,80,");
        var anterior = json.readTree(upload(invalido, id("CA"), tokenA).body()).get("id").asString();
        var atual = json.readTree(upload(csv(id("U-OUTRO"), id("CA")),
                "ai_usage_logs.csv", id("CA"), tokenA, anterior).body()).get("id").asString();

        assertThat(acao(atual, "confirmacao", id("CA"), tokenA).statusCode()).isEqualTo(200);
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("corrigidos").asInt()).isZero();
        assertThat(tentativa.get("aceitos").asInt()).isOne();
        assertQueReconcilia(tentativa);
    }

    @Test
    void falhaAoConcluirHistoricoDesfazPersistenciaDoLote() {
        var comando = new AnalisarArquivoCommand(id("CA"), id("EA"), "ai_usage_logs.csv",
                csv(id("U-ROLLBACK"), id("CA")).getBytes(StandardCharsets.UTF_8), null);

        assertThatThrownBy(() -> registrarTentativa.analisar("tentativa-inexistente", comando))
                .isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches WHERE company_id = ?",
                Integer.class, id("CA"))).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batch_rows", Integer.class)).isZero();
    }

    @Test
    void consultaRecuperaTentativaInterrompidaSomenteDoTenantSolicitado() throws Exception {
        var tentativaA = UUID.randomUUID().toString();
        var tentativaB = UUID.randomUUID().toString();
        for (var par : new String[][]{{tentativaA, id("CA"), id("EA")},
                {tentativaB, id("CB"), id("EB")}}) {
            jdbc.update("""
                    INSERT INTO import_attempt_history (attempt_id, company_id, user_id,
                        source_file_name, status, started_at, last_activity_at)
                    VALUES (?, ?, ?, 'ai_usage_logs.csv', 'EM_PROCESSAMENTO', ?, ?)
                    """, par[0], par[1], par[2],
                    java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(16))),
                    java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(16))));
        }

        assertThat(get("/tentativas", id("CA"), tokenA).statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("""
                SELECT status FROM import_attempt_history WHERE attempt_id = ?
                """, String.class, tentativaA)).isEqualTo("FALHOU");
        assertThat(jdbc.queryForObject("""
                SELECT failure_code FROM import_attempt_history WHERE attempt_id = ?
                """, String.class, tentativaA)).isEqualTo("PROCESSAMENTO_INTERROMPIDO");
        assertThat(jdbc.queryForObject("""
                SELECT status FROM import_attempt_history WHERE attempt_id = ?
                """, String.class, tentativaB)).isEqualTo("EM_PROCESSAMENTO");
    }

    @Test
    void tentativaAntigaAindaAtivaNaoEhRecuperadaComoFalha() throws Exception {
        var tentativaId = historicoJdbc.iniciar(id("CA"), id("EA"), "ai_usage_logs.csv");
        jdbc.update("""
                UPDATE import_attempt_history SET started_at = ?, last_activity_at = ? WHERE attempt_id = ?
                """, java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(16))),
                java.sql.Timestamp.from(Instant.now().minus(Duration.ofMinutes(16))), tentativaId);
        historicoJdbc.acompanhar(tentativaId);
        try {
            historicoJdbc.atualizarAtividade();
            assertThat(get("/tentativas", id("CA"), tokenA).statusCode()).isEqualTo(200);
            assertThat(jdbc.queryForObject("""
                    SELECT status FROM import_attempt_history WHERE attempt_id = ?
                    """, String.class, tentativaId)).isEqualTo("EM_PROCESSAMENTO");
        } finally {
            historicoJdbc.pararAcompanhamento(tentativaId);
        }
    }

    @Test
    void arquivoValidoDeOutroTipoFicaDisponivelNoStagingComTipoEVersao() throws Exception {
        var conteudo = "company_id,company_name,industry,company_size,employee_count\n"
                + id("CA") + ",Empresa importada,Tecnologia,Pequena,25\n";

        var upload = upload(conteudo, "companies.csv", id("CA"), tokenA);

        assertThat(upload.statusCode()).isEqualTo(201);
        var lote = json.readTree(upload.body());
        assertThat(lote.get("tipoArquivo").asString()).isEqualTo("COMPANIES");
        assertThat(lote.get("versaoEsquema").asString()).isEqualTo("v1");
        assertThat(lote.get("status").asString()).isEqualTo("PRONTO");
        var preview = json.readTree(get("/" + lote.get("id").asString() + "/preview", id("CA"), tokenA).body());
        assertThat(preview.get("linhas")).singleElement().satisfies(linha -> {
            assertThat(linha.get("valida").asBoolean()).isTrue();
            assertThat(linha.at("/dados/company_id").asString()).isEqualTo(id("CA"));
            assertThat(linha.at("/dados/company_name").asString()).isEqualTo("Empresa importada");
            assertThat(linha.at("/dados/employee_count").asString()).isEqualTo("25");
        });
        assertErro(acao(lote.get("id").asString(), "confirmacao", id("CA"), tokenA), 422);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM companies WHERE company_id = ?", Integer.class, id("CA")
        )).isOne();
    }

    @Test
    void tipoDesconhecidoEhRejeitadoComMotivoExplicitoSemCriarStaging() throws Exception {
        var errosAntes = contadorImportacoes("error");
        var resposta = upload("id,nome\n1,Cliente\n", "clientes.csv", id("CA"), tokenA);

        assertErro(resposta, 400);
        assertThat(json.readTree(resposta.body()).get("codigo").asString())
                .isEqualTo("IMPORTACAO_TIPO_DESCONHECIDO");
        assertThat(json.readTree(resposta.body()).get("detail").asString()).contains("não é reconhecido");
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("nomeArquivo").asString()).isEqualTo("clientes.csv");
        assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_batches WHERE company_id = ?", Integer.class, id("CA")
        )).isZero();
        assertThat(contadorImportacoes("error") - errosAntes).isEqualTo(1);
        assertThat(meterRegistry.get("qsoft.importacoes.ativas").gauge().value()).isZero();
    }

    @Test
    void esquemaInvalidoEhRejeitadoIntegralmenteSemCriarStaging() throws Exception {
        var resposta = upload(
                "company_id,company_name\n" + id("CA") + ",Empresa\n",
                "employees.csv",
                id("CA"),
                tokenA
        );

        assertErro(resposta, 400);
        assertThat(json.readTree(resposta.body()).get("codigo").asString())
                .isEqualTo("IMPORTACAO_ESQUEMA_INVALIDO");
        assertThat(json.readTree(resposta.body()).get("detail").asString())
                .contains("versão v1", "employees.csv");
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("nomeArquivo").asString()).isEqualTo("employees.csv");
        assertThat(tentativa.get("versaoEsquema").asString()).isEqualTo("v1");
        assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_batches WHERE company_id = ?", Integer.class, id("CA")
        )).isZero();
    }

    @Test
    void linhaInvalidaMantemArquivoNoStagingSemCargaParcialNoDestino() throws Exception {
        var quantidadeAntes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE company_id = ?", Integer.class, id("CA"));
        var conteudo = "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active\n"
                + id("E-NOVO-1") + "," + id("CA") + "," + id("DA")
                + ",Analista,Pleno,2026-02-01,CC-2,true\n"
                + id("E-NOVO-2") + "," + id("CA") + "," + id("DA")
                + ",Analista,Pleno,data-invalida,CC-2,true\n";

        var upload = upload(conteudo, "employees.csv", id("CA"), tokenA);

        assertThat(upload.statusCode()).isEqualTo(201);
        var lote = json.readTree(upload.body());
        assertThat(lote.get("status").asString()).isEqualTo("COM_ERROS");
        assertThat(lote.get("linhasValidas").asInt()).isOne();
        assertThat(lote.get("linhasInvalidas").asInt()).isOne();
        var linhas = json.readTree(get("/" + lote.get("id").asString() + "/preview", id("CA"), tokenA).body())
                .get("linhas");
        assertThat(linhas).hasSize(2);
        assertThat(linhas.get(0).get("valida").asBoolean()).isTrue();
        assertThat(linhas.get(0).at("/dados/employee_id").asString()).isEqualTo(id("E-NOVO-1"));
        assertThat(linhas.get(1).get("valida").asBoolean()).isFalse();
        assertThat(linhas.get(1).get("erro").asString()).contains("hire_date");
        assertThat(linhas.get(1).get("dados").isNull()).isTrue();
        assertErro(acao(lote.get("id").asString(), "confirmacao", id("CA"), tokenA), 422);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE company_id = ?", Integer.class, id("CA")))
                .isEqualTo(quantidadeAntes);
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("status").asString()).isEqualTo("COM_ERROS");
        assertThat(tentativa.get("pendentes").asInt()).isOne();
        assertThat(tentativa.get("rejeitados").asInt()).isOne();
        assertQueReconcilia(tentativa);
        assertQueReconcilia(json.readTree(relatorio(id("CA"), tokenA).body()));
    }

    @Test
    void cancelamentoNaoPersisteCargaFinal() throws Exception {
        var loteId = json.readTree(upload(csv(id("U2"), id("CA")), id("CA"), tokenA).body())
                .get("id").asString();

        var cancelamento = acao(loteId, "cancelamento", id("CA"), tokenA);
        assertThat(cancelamento.statusCode()).isEqualTo(200);
        assertThat(json.readTree(cancelamento.body()).get("status").asString()).isEqualTo("CANCELADO");
        var tentativaCancelada = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativaCancelada.get("cancelados").asInt()).isOne();
        assertThat(tentativaCancelada.get("pendentes").asInt()).isZero();
        assertQueReconcilia(tentativaCancelada);
        assertThat(quantidadeFinal()).isZero();
        assertErro(acao(loteId, "confirmacao", id("CA"), tokenA), 422);
        assertThat(quantidadeFinal()).isZero();
    }

    @Test
    void tenantNaoAcessaLoteDeOutraEmpresa() throws Exception {
        var loteId = json.readTree(upload(csv(id("U3"), id("CA")), id("CA"), tokenA).body())
                .get("id").asString();

        assertErro(get("/" + loteId, id("CB"), tokenA), 403);
        assertErro(get("/" + loteId, id("CB"), tokenB), 404);
        assertErro(get("/" + loteId + "/preview", id("CB"), tokenB), 404);
        assertErro(acao(loteId, "confirmacao", id("CB"), tokenA), 403);
        assertErro(acao(loteId, "cancelamento", id("CB"), tokenB), 404);
        assertErro(get("", id("CB"), tokenA), 403);
        assertThat(json.readTree(get("", id("CB"), tokenB).body()).get("totalElementos").asLong()).isZero();
        assertErro(get("/tentativas", id("CB"), tokenA), 403);
        assertThat(json.readTree(get("/tentativas", id("CB"), tokenB).body())
                .get("totalElementos").asLong()).isZero();
        assertErro(relatorio(id("CB"), tokenA), 403);
        assertThat(json.readTree(relatorio(id("CB"), tokenB).body()).get("tentativas").asLong()).isZero();
        assertThat(quantidadeFinal()).isZero();
    }

    @Test
    void consultaDeHistoricoEDeRelatorioRejeitaEmpresaIdInvalido() throws Exception {
        assertErro(get("/tentativas", "", tokenA), 400);
        assertErro(relatorio("", tokenA), 400);
        assertErro(get("/tentativas", "x".repeat(65), tokenA), 400);
        assertErro(relatorio("x".repeat(65), tokenA), 400);
    }

    @Test
    void historicoNaoAceitaUsuarioOuLoteDeOutroTenantNoBanco() throws Exception {
        var loteB = json.readTree(upload(csv(id("U-OUTRO-TENANT"), id("CB")), id("CB"), tokenB).body())
                .get("id").asString();
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO import_attempt_history (attempt_id, company_id, user_id, source_file_name,
                    status, started_at, last_activity_at, finished_at)
                VALUES (?, ?, ?, 'ai_usage_logs.csv', 'FALHOU', CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID().toString(), id("CA"), id("EB")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO import_attempt_history (attempt_id, company_id, user_id, batch_id,
                    source_file_name, status, started_at, last_activity_at, finished_at)
                VALUES (?, ?, ?, ?, 'ai_usage_logs.csv', 'PRONTO', CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, UUID.randomUUID().toString(), id("CA"), id("EA"), loteB))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void conflitoDuranteConfirmacaoReverteTodaACargaEMantemLotePronto() throws Exception {
        var primeiroUso = id("U6");
        var usoEmConflito = id("U7");
        var conteudo = CABECALHO + "\n" + linhaCsv(primeiroUso, id("CA"))
                + "\n" + linhaCsv(usoEmConflito, id("CA")) + "\n";
        var loteId = json.readTree(upload(conteudo, id("CA"), tokenA).body()).get("id").asString();

        jdbc.update("""
                INSERT INTO ai_usage_logs (
                    usage_id, occurred_at, employee_id, company_id, department_id, ai_tool_id, model_id,
                    application, request_count, input_tokens, output_tokens, latency_ms, request_status,
                    project_id, cost_center
                ) VALUES (?, TIMESTAMP '2026-09-02 10:15:00', ?, ?, ?, ?, ?,
                          'Registro concorrente', 1, 1, 1, 1, 'success', ?, 'CC-1')
                """, usoEmConflito, id("EA"), id("CA"), id("DA"), id("TA"), id("MA"), id("PA"));

        assertErro(acao(loteId, "confirmacao", id("CA"), tokenA), 409);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_usage_logs WHERE usage_id = ?", Integer.class, primeiroUso)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_usage_logs WHERE usage_id = ?", Integer.class, usoEmConflito)).isOne();
        assertThat(json.readTree(get("/" + loteId, id("CA"), tokenA).body()).get("status").asString())
                .isEqualTo("PRONTO");
    }

    @Test
    void loteComErroPermaneceNoStagingENaoExpoeConteudoNoErroHttp() throws Exception {
        var csv = csv(id("U4"), id("CB")) + "SEGREDO-NAO-DEVE-APARECER";
        var upload = upload(csv, id("CA"), tokenA);
        assertThat(upload.statusCode()).isEqualTo(201);
        var loteId = json.readTree(upload.body()).get("id").asString();
        assertThat(json.readTree(upload.body()).get("status").asString()).isEqualTo("COM_ERROS");
        assertThat(quantidadeFinal()).isZero();

        var preview = json.readTree(get("/" + loteId + "/preview", id("CA"), tokenA).body());
        assertThat(preview.get("linhas").get(0).get("erro").asString())
                .isEqualTo("company_id não corresponde ao tenant autenticado.");
        var confirmacao = acao(loteId, "confirmacao", id("CA"), tokenA);
        assertErro(confirmacao, 422);
        assertThat(confirmacao.body()).doesNotContain("SEGREDO-NAO-DEVE-APARECER", "INSERT INTO", "stackTrace");
        assertThat(quantidadeFinal()).isZero();
    }

    @Test
    void uploadExigeAutenticacaoERejeitaCsvMalformado() throws Exception {
        var semToken = upload(csv(id("U5"), id("CA")), id("CA"), null);
        assertThat(semToken.statusCode()).isEqualTo(401);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_attempt_history", Integer.class)).isZero();

        var malformado = upload(csv(id("U5"), id("CA")).replace("\"Editor, IA\"", "\"Editor\"X"),
                id("CA"), tokenA);
        assertErro(malformado, 400);
        assertThat(malformado.headers().firstValue("X-Import-Attempt-Id").orElseThrow()).isNotBlank();
        assertThat(malformado.body()).doesNotContain("Editor", "stackTrace", "INSERT INTO");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches", Integer.class)).isZero();
        var falha = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(falha.get("status").asString()).isEqualTo("FALHOU");
        assertThat(falha.get("codigoFalha").asString()).isNotBlank();
        assertThat(falha.get("loteId").isNull()).isTrue();
        assertThat(falha.get("finalizadaEm").isNull()).isFalse();
        assertQueReconcilia(falha);
        var relatorioFalhas = json.readTree(relatorio(id("CA"), tokenA).body());
        assertThat(relatorioFalhas.get("tentativas").asLong()).isOne();
        assertThat(relatorioFalhas.get("total").asLong()).isZero();

        var exemplo = csv(id("U5"), id("CA"));
        var acimaDoLimite = exemplo.substring(0, exemplo.indexOf('\n') + 1) + "x\n".repeat(10_001);
        assertErro(upload(acimaDoLimite, id("CA"), tokenA), 413);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches", Integer.class)).isZero();
    }

    @Test
    void tentativaSemArquivoTambemFicaRastreavel() throws Exception {
        var limite = "----qsoft" + UUID.randomUUID();
        var requisicao = request("?empresaId=" + codificar(id("CA")), tokenA)
                .header("Content-Type", "multipart/form-data; boundary=" + limite)
                .POST(HttpRequest.BodyPublishers.ofString("--" + limite + "--\r\n"))
                .build();

        var resposta = HTTP.send(requisicao, HttpResponse.BodyHandlers.ofString());

        assertErro(resposta, 400);
        var tentativaId = resposta.headers().firstValue("X-Import-Attempt-Id").orElseThrow();
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("id").asString()).isEqualTo(tentativaId);
        assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
        assertThat(tentativa.get("loteId").isNull()).isTrue();
        assertQueReconcilia(tentativa);
    }

    @Test
    void empresaAusenteOuMalformadaRegistraFalhaNoTenantDoJwt() throws Exception {
        var conteudo = csv(id("U-EMP-INV"), id("CA"));
        var semEmpresa = uploadComQuery(conteudo, "ai_usage_logs.csv", "", tokenA);
        var empresaVazia = uploadComQuery(conteudo, "ai_usage_logs.csv", "?empresaId=", tokenA);

        assertThat(semEmpresa.statusCode()).isEqualTo(400);
        assertThat(empresaVazia.statusCode()).isEqualTo(400);
        var tentativas = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens");
        assertThat(tentativas).hasSize(2);
        for (var tentativa : tentativas) {
            assertThat(tentativa.get("empresaId").asString()).isEqualTo(id("CA"));
            assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
            assertThat(tentativa.get("loteId").isNull()).isTrue();
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches WHERE company_id = ?",
                Integer.class, id("CA"))).isZero();
    }

    @Test
    void tentativaCrossTenantNegadaFicaSomenteNoHistoricoDoSolicitante() throws Exception {
        var resposta = upload(csv(id("U-NEGADO"), id("CB")), id("CB"), tokenA);

        assertThat(resposta.statusCode()).isEqualTo(403);
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("empresaId").asString()).isEqualTo(id("CA"));
        assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
        assertThat(tentativa.get("loteId").isNull()).isTrue();
        assertThat(json.readTree(get("/tentativas", id("CB"), tokenB).body())
                .get("totalElementos").asLong()).isZero();
    }

    @Test
    void arquivoAcimaDoLimiteMultipartGeraFalhaRastreavel() throws Exception {
        var resposta = upload("x".repeat(5 * 1024 * 1024 + 1), id("CA"), tokenA);

        assertErro(resposta, 413);
        var tentativaId = resposta.headers().firstValue("X-Import-Attempt-Id").orElseThrow();
        var tentativa = json.readTree(get("/tentativas", id("CA"), tokenA).body()).get("itens").get(0);
        assertThat(tentativa.get("id").asString()).isEqualTo(tentativaId);
        assertThat(tentativa.get("status").asString()).isEqualTo("FALHOU");
        assertThat(tentativa.get("codigoFalha").asString()).isEqualTo("ARQUIVO_MUITO_GRANDE");
        assertThat(tentativa.get("nomeArquivo").asString()).isEqualTo("ai_usage_logs.csv");
        assertThat(tentativa.get("nomeArquivoVerificado").asBoolean()).isFalse();
        assertThat(tentativa.get("tipoArquivo").isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_batches WHERE company_id = ?",
                Integer.class, id("CA"))).isZero();
    }

    private String csv(String usoId, String empresaId) {
        return CABECALHO + "\n" + linhaCsv(usoId, empresaId) + "\n";
    }

    private String linhaCsv(String usoId, String empresaId) {
        return "%s,2026-09-02 10:15:00,%s,%s,%s,%s,%s,\"Editor, IA\",1,120,80,250.125,success,%s,CC-1"
                .formatted(usoId, id("EA"), empresaId, id("DA"), id("TA"), id("MA"), id("PA"));
    }

    private HttpResponse<String> upload(String csv, String empresaId, String token) throws Exception {
        return upload(csv, "ai_usage_logs.csv", empresaId, token);
    }

    private Map<String, String> arquivosE2e() {
        var empresa = id("CA");
        var departamento = id("DA");
        var colaborador = id("EA");
        var ferramenta = id("TA");
        var modelo = id("MA");
        var projeto = id("PA");
        var arquivos = new LinkedHashMap<String, String>();
        arquivos.put("companies.csv", "company_id,company_name,industry,company_size,employee_count\n"
                + empresa + ",Empresa,Tecnologia,Pequena,10\n");
        arquivos.put("departments.csv", "department_id,company_id,department_name\n"
                + departamento + "," + empresa + ",Engenharia\n");
        arquivos.put("employees.csv", "employee_id,company_id,department_id,job_role,seniority,hire_date,cost_center,active\n"
                + colaborador + "," + empresa + "," + departamento + ",Desenvolvedor,Pleno,2026-01-01,CC-1,true\n");
        arquivos.put("ai_tools.csv", "ai_tool_id,tool_name,provider,tool_category,licensing_type\n"
                + ferramenta + ",Ferramenta,Provedor,Assistente,Consumo\n");
        arquivos.put("ai_models.csv", "model_id,ai_tool_id,model_name,model_family,input_price_usd_per_1k_tokens,output_price_usd_per_1k_tokens\n"
                + modelo + "," + ferramenta + ",Modelo,GPT,0.01,0.02\n");
        arquivos.put("ai_usage_logs.csv", CABECALHO + "\n" + linhaCsv(id("E2E-U1"), empresa) + "\n");
        arquivos.put("ai_billing.csv", "billing_id,company_id,billing_month,provider,ai_tool_id,model_id,cost_center,usage_quantity,total_cost,currency\nB1,"
                + empresa + ",2026-01,Provedor," + ferramenta + "," + modelo + ",CC-1,100,20.5,USD\n");
        arquivos.put("ai_budgets.csv", "company_id,cost_center,year,month,budget_amount\n"
                + empresa + ",CC-1,2026,1,1000\n");
        arquivos.put("ai_licenses.csv", "company_id,employee_id,ai_tool_id,license_type,assigned_date,expiration_date,license_status\n"
                + empresa + "," + colaborador + "," + ferramenta + ",Enterprise,2026-01-01,,Ativa\n");
        arquivos.put("training_records.csv", "training_id,employee_id,company_id,course_name,course_category,enrollment_date,completion_date,completion_status,score,duration_hours\nTR1,"
                + colaborador + "," + empresa + ",Curso,IA,2026-01-01,,Em Andamento,,10.5\n");
        arquivos.put("approved_ai_tools.csv", "company_id,ai_tool_id,approval_status,approval_date,allowed_departments\n"
                + empresa + "," + ferramenta + ",Aprovado,2026-01-01," + departamento + "\n");
        arquivos.put("security_events.csv", "event_id,company_id,employee_id,timestamp,ai_tool_id,event_type,severity,policy_id,action_taken\nS1,"
                + empresa + "," + colaborador + ",2026-01-01 10:00:00," + ferramenta + ",Bloqueio,Alta,P1,Bloqueado\n");
        arquivos.put("projects.csv", "project_id,company_id,project_name,project_type,start_date,status\n"
                + projeto + "," + empresa + ",Projeto,Cliente,2026-01-01,Ativo\n");
        arquivos.put("pull_requests.csv", "pull_request_id,project_id,employee_id,created_at,merged_at,status,files_changed,additions,deletions,review_count\nPR1,"
                + projeto + "," + colaborador + ",2026-01-01 10:00:00,,Aberto,1,2,3,\n");
        arquivos.put("issues.csv", "issue_id,project_id,employee_id,issue_type,priority,created_at,closed_at,status\nI1,"
                + projeto + "," + colaborador + ",Bug,Alta,2026-01-01 10:00:00,,Aberto\n");
        arquivos.put("builds.csv", "build_id,project_id,timestamp,status,duration,tests_executed,tests_failed\nBU1,"
                + projeto + ",2026-01-01 10:00:00,Sucesso,10,5,0\n");
        arquivos.put("deployments.csv", "deployment_id,project_id,timestamp,environment,status\nDEP1,"
                + projeto + ",2026-01-01 10:00:00,Producao,Sucesso\n");
        return Map.copyOf(arquivos);
    }

    private HttpResponse<String> upload(String csv, String nomeArquivo, String empresaId, String token)
            throws Exception {
        return upload(csv, nomeArquivo, empresaId, token, null);
    }

    private HttpResponse<String> upload(
            String csv,
            String nomeArquivo,
            String empresaId,
            String token,
            String loteAnteriorId
    ) throws Exception {
        var query = "?empresaId=" + codificar(empresaId)
                + (loteAnteriorId == null ? "" : "&loteAnteriorId=" + codificar(loteAnteriorId));
        return uploadComQuery(csv, nomeArquivo, query, token);
    }

    private HttpResponse<String> uploadComQuery(String csv, String nomeArquivo, String query, String token)
            throws Exception {
        var limite = "----qsoft" + UUID.randomUUID();
        var corpo = "--" + limite + "\r\n"
                + "Content-Disposition: form-data; name=\"arquivo\"; filename=\"" + nomeArquivo + "\"\r\n"
                + "Content-Type: text/csv\r\n\r\n" + csv + "\r\n--" + limite + "--\r\n";
        var request = request(query, token)
                .header("X-Import-Source-Name", nomeArquivo)
                .header("Content-Type", "multipart/form-data; boundary=" + limite)
                .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.getBytes(StandardCharsets.UTF_8))).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String caminho, String empresaId, String token) throws Exception {
        var request = request(caminho + "?empresaId=" + codificar(empresaId), token).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> relatorio(String empresaId, String token) throws Exception {
        var inicio = Instant.now().minus(Duration.ofDays(1));
        var fim = Instant.now().plus(Duration.ofDays(1));
        var caminho = "/relatorio?empresaId=" + codificar(empresaId)
                + "&inicio=" + codificar(inicio.toString()) + "&fim=" + codificar(fim.toString());
        return HTTP.send(request(caminho, token).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private void assertQueReconcilia(tools.jackson.databind.JsonNode valores) {
        assertThat(valores.get("total").asLong()).isEqualTo(
                valores.get("aceitos").asLong() + valores.get("rejeitados").asLong()
                        + valores.get("corrigidos").asLong() + valores.get("pendentes").asLong()
                        + valores.get("cancelados").asLong());
    }

    private HttpResponse<String> acao(String loteId, String acao, String empresaId, String token) throws Exception {
        var request = request("/" + loteId + "/" + acao + "?empresaId=" + codificar(empresaId), token)
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String caminho, String token) {
        var request = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + porta + "/api/v1/importacoes" + caminho)
        ).timeout(Duration.ofSeconds(10)).header("Accept", "application/json");
        return token == null ? request : request.header("Authorization", "Bearer " + token);
    }

    private String autenticar(String grupo) throws Exception {
        return autenticarEmail(email(grupo));
    }

    private String autenticarEmail(String email) throws Exception {
        var payload = json.createObjectNode().put("email", email).put("password", SENHA);
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + "/api/login"))
                .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
        var resposta = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(resposta.statusCode()).isEqualTo(200);
        return json.readTree(resposta.body()).get("accessToken").asString();
    }

    private void assertErro(HttpResponse<String> resposta, int status) {
        assertThat(resposta.statusCode()).withFailMessage(resposta.body()).isEqualTo(status);
        assertThat(resposta.headers().firstValue("Content-Type").orElseThrow())
                .contains("application/problem+json");
        var corpo = json.readTree(resposta.body());
        assertThat(corpo.get("codigo").asString()).isNotBlank();
        assertThat(corpo.get("detail").asString()).isNotBlank();
    }

    private int quantidadeFinal() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ai_usage_logs WHERE company_id = ?",
                Integer.class, id("CA"));
    }

    private String email(String grupo) {
        return prefixo.toLowerCase() + grupo.toLowerCase() + "@example.com";
    }

    private double contadorImportacoes(String resultado) {
        var contador = meterRegistry.find("qsoft.importacoes.tentativas")
                .tag("resultado", resultado).counter();
        return contador == null ? 0 : contador.count();
    }

    private String emailAdmin(String grupo) {
        return prefixo.toLowerCase() + "-admin-" + grupo.toLowerCase() + "@example.com";
    }

    private String id(String sufixo) {
        return prefixo + "-" + sufixo;
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }
}
