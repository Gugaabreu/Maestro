package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.CatalogoModelosUseCase;
import espm.qsoftaigovernance.gatewayia.application.ModeloCatalogoNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.ModeloNaoAutorizadoException;
import espm.qsoftaigovernance.gatewayia.application.AvaliadorPoliticasIa;
import espm.qsoftaigovernance.gatewayia.application.PoliticaVioladaException;
import espm.qsoftaigovernance.gatewayia.application.PoliticasIaUseCase;
import espm.qsoftaigovernance.gatewayia.application.RegistradorAlertaGovernanca;
import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.internal.GerarRespostaIaService;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.UsoTokens;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui286_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui286@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class CatalogoModelosEndpointTests {

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final String SENHA = "senha-usuario-segura";

    @Value("${local.server.port}") int porta;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired CatalogoModelosUseCase catalogo;
    @Autowired PoliticasIaUseCase politicas;
    @Autowired AvaliadorPoliticasIa avaliadorPoliticas;
    @Autowired RegistradorAlertaGovernanca alertas;
    @Autowired MetricasOperacionais metricas;
    @Autowired MeterRegistry meterRegistry;

    private String prefixo;
    private String admin;

    @BeforeEach
    void preparar() throws Exception {
        prefixo = "SUI286-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        admin = autenticar("admin.sui286@example.com", "senha-global-segura");
        criarEmpresa("A");
        criarEmpresa("B");
        jdbc.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES (?, ?, 'openai', 'Assistente', 'Corporativa')
                """, id("TOOL"), "Ferramenta " + prefixo);
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family,
                    input_price_usd_per_1k_tokens, output_price_usd_per_1k_tokens)
                VALUES (?, ?, 'gpt-catalog-test', 'GPT', 0.001, 0.002)
                """, id("MODEL"), id("TOOL"));
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                VALUES (?, ?, 'modelo-sem-preco', 'GPT')
                """, id("MODEL-SEM-PRECO"), id("TOOL"));
        criarUsuario("A", "M", "COLLABORATOR");
        criarUsuario("A", "C", "COLLABORATOR");
        criarUsuario("A", "L", "TENANT_USER");
        criarUsuario("A", "TA", "TENANT_ADMIN");
        corpo(enviar("POST", empresa("A") + "/gerentes", json.createObjectNode()
                .put("funcionarioId", id("A-M")).put("principal", true), admin), 201);
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM ai_governance_alerts WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_governance_policies WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_gateway_usage_metadata WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM authorized_ai_models WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_models WHERE model_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM ai_tools WHERE ai_tool_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM authentication_login_events WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM department_primary_managers WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM department_managers WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM auth_users WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM employees WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM job_roles WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM departments WHERE company_id LIKE ?", prefixo + "%");
        jdbc.update("DELETE FROM companies WHERE company_id LIKE ?", prefixo + "%");
    }

    @Test
    void administradorMantemCatalogoComOrientacaoDeCusto() throws Exception {
        var criado = enviar("POST", catalogo("A"), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL"))
                .put("status", "AUTORIZADO"), admin);
        var corpo = json.readTree(corpo(criado, 201));
        assertThat(corpo.get("provedor").asString()).isEqualTo("openai");
        assertThat(corpo.get("orientacaoCustoDisponivel").asBoolean()).isTrue();
        assertThat(corpo.get("precoEntradaUsdPorMilTokens").decimalValue()).isEqualByComparingTo("0.001");
        assertThat(corpo.get("unidadeCusto").asString()).isEqualTo("USD_POR_MIL_TOKENS");

        var semPreco = json.readTree(corpo(enviar("POST", catalogo("A"), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL-SEM-PRECO"))
                .put("status", "AUTORIZADO"), admin), 201));
        assertThat(semPreco.get("orientacaoCustoDisponivel").asBoolean()).isFalse();
        assertThat(semPreco.get("precoEntradaDisponivel").asBoolean()).isFalse();
        assertThat(semPreco.get("precoSaidaDisponivel").asBoolean()).isFalse();
        assertThat(semPreco.get("precoEntradaUsdPorMilTokens").isNull()).isTrue();

        assertThat(enviar("POST", catalogo("A"), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL"))
                .put("status", "AUTORIZADO"), admin).statusCode()).isEqualTo(409);
        var inativo = enviar("PUT", item("A"), json.createObjectNode()
                .put("status", "INATIVO"), admin);
        assertThat(json.readTree(corpo(inativo, 200)).get("status").asString()).isEqualTo("INATIVO");
        var atualizado = enviar("PUT", item("A"), json.createObjectNode()
                .put("status", "BLOQUEADO"), admin);
        assertThat(json.readTree(corpo(atualizado, 200)).get("status").asString()).isEqualTo("BLOQUEADO");
    }

    @Test
    void gerenteEColaboradorConsultamSomenteCatalogoDoProprioTenant() throws Exception {
        cadastrarAutorizado("A");
        var gerente = autenticar(email("A-M"), SENHA);
        var colaborador = autenticar(email("A-C"), SENHA);
        var colaboradorNormalizado = autenticar(email("A-L"), SENHA);

        assertThat(enviar("GET", catalogo("A"), null, gerente).statusCode()).isEqualTo(200);
        assertThat(enviar("GET", item("A"), null, colaborador).statusCode()).isEqualTo(200);
        assertThat(enviar("GET", catalogo("B"), null, gerente).statusCode()).isEqualTo(403);
        assertThat(enviar("GET", catalogo("A"), null, colaboradorNormalizado).statusCode()).isEqualTo(200);
        assertThat(enviar("POST", catalogo("A"), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL"))
                .put("status", "AUTORIZADO"), gerente).statusCode()).isEqualTo(403);
        assertThat(enviar("PUT", item("A"), json.createObjectNode()
                .put("status", "BLOQUEADO"), colaborador).statusCode()).isEqualTo(403);
        assertThat(enviar("GET", catalogo("A") + "/" + id("TOOL") + "/" + id("INEXISTENTE"),
                null, colaborador).statusCode()).isEqualTo(404);
    }

    @Test
    void adminDaEmpresaConsultaSomenteCatalogoDoProprioTenantSemPoderAlteraLo() throws Exception {
        cadastrarAutorizado("A");
        var tenantAdmin = autenticar(email("A-TA"), SENHA);

        assertThat(enviar("GET", catalogo("A"), null, tenantAdmin).statusCode()).isEqualTo(200);
        assertThat(enviar("GET", catalogo("B"), null, tenantAdmin).statusCode()).isEqualTo(403);
        assertThat(enviar("POST", catalogo("A"), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL"))
                .put("status", "AUTORIZADO"), tenantAdmin).statusCode()).isEqualTo(403);
    }

    @Test
    void gatewayPermiteBloqueiaERefleteAlteracaoSemChamadaExterna() {
        var sucessosAntes = contador("qsoft.gateway.chamadas", "resultado", "success");
        var bloqueiosAntes = contador("qsoft.gateway.chamadas", "resultado", "blocked");
        var tokensAntes = resumo("qsoft.gateway.tokens.entrada");
        var custoAntes = resumo("qsoft.gateway.custo.usd");
        cadastrarAutorizadoDireto("A");
        var chamadas = new AtomicInteger();
        ProvedorIa provedor = new ProvedorIa() {
            public Identificacao identificar(SolicitacaoIa solicitacao) {
                return new Identificacao("openai", solicitacao.modelo());
            }
            public RespostaIa gerar(SolicitacaoIa solicitacao) {
                chamadas.incrementAndGet();
                return new RespostaIa("openai", "req-1", solicitacao.modelo(),
                        RespostaIa.Resultado.CONCLUIDA, "ok", RespostaIa.MotivoTermino.NAO_APLICAVEL,
                        new UsoTokens(12L, 3L, 15L), new BigDecimal("0.0042"),
                        Duration.ofMillis(1));
            }
        };
        var servico = new GerarRespostaIaService(provedor, metadado -> { }, Clock.systemUTC(), catalogo,
                (contextoUso, requisicao) -> { }, (contextoUso, requisicao) -> { }, metricas);
        var contexto = new ContextoUsoIa(id("A-C"), id("A-C"), CategoriaRisco.BAIXO);
        var solicitacao = new SolicitacaoIa(
                id("TOOL"), id("MODEL"), "gpt-catalog-test", "teste", 10);

        servico.gerar(contexto, solicitacao);
        assertThat(chamadas).hasValue(1);
        assertThat(contador("qsoft.gateway.chamadas", "resultado", "success") - sucessosAntes).isEqualTo(1);
        assertThat(resumo("qsoft.gateway.tokens.entrada") - tokensAntes).isEqualTo(12);
        assertThat(resumo("qsoft.gateway.custo.usd") - custoAntes).isEqualTo(0.0042);

        catalogo.atualizar(id("A-C"), id("TOOL"), id("MODEL"), CatalogoModelosUseCase.Status.INATIVO);
        assertThatThrownBy(() -> servico.gerar(contexto, solicitacao))
                .isInstanceOf(ModeloNaoAutorizadoException.class);
        assertThat(chamadas).hasValue(1);
        catalogo.atualizar(id("A-C"), id("TOOL"), id("MODEL"), CatalogoModelosUseCase.Status.BLOQUEADO);

        jdbc.update("""
                INSERT INTO ai_tools (ai_tool_id, tool_name, provider, tool_category, licensing_type)
                VALUES (?, ?, 'openai', 'Assistente', 'Corporativa')
                """, id("OUTRA-TOOL"), "Outra ferramenta " + prefixo);
        jdbc.update("""
                INSERT INTO ai_models (model_id, ai_tool_id, model_name, model_family)
                VALUES (?, ?, 'gpt-catalog-test', 'GPT')
                """, id("OUTRO-MODEL"), id("OUTRA-TOOL"));
        catalogo.cadastrar(id("A-C"), id("OUTRA-TOOL"), id("OUTRO-MODEL"),
                CatalogoModelosUseCase.Status.AUTORIZADO);

        assertThatThrownBy(() -> servico.gerar(contexto, solicitacao))
                .isInstanceOf(ModeloNaoAutorizadoException.class);
        assertThat(chamadas).hasValue(1);

        var auditoriaIndisponivel = new GerarRespostaIaService(
                provedor, metadado -> { throw new IllegalStateException("auditoria indisponível"); },
                Clock.systemUTC(), catalogo, (contextoUso, requisicao) -> { },
                (contextoUso, requisicao) -> { }, metricas);
        assertThatThrownBy(() -> auditoriaIndisponivel.gerar(contexto, solicitacao))
                .isInstanceOf(ModeloNaoAutorizadoException.class)
                .satisfies(erro -> assertThat(erro.getSuppressed()).hasSize(1));
        assertThat(chamadas).hasValue(1);
        assertThatThrownBy(() -> servico.gerar(contexto,
                new SolicitacaoIa(id("TOOL"), id("INEXISTENTE"), "modelo-inexistente", "teste", 10)))
                .isInstanceOf(ModeloCatalogoNaoEncontradoException.class);
        assertThat(chamadas).hasValue(1);
        assertThat(contador("qsoft.gateway.chamadas", "resultado", "blocked") - bloqueiosAntes).isEqualTo(4);
    }

    @Test
    void administradorCriaEAlteraPoliticaComVigenciaEStatus() throws Exception {
        var inicio = Instant.now().minusSeconds(60).toString();
        var criada = json.readTree(corpo(enviar("POST", politicas("A"), json.createObjectNode()
                .put("nome", "Limite por chamada")
                .put("tipoRegra", "LIMITE_TOKENS_SAIDA")
                .put("maximoTokensSaida", 100)
                .put("inicioVigencia", inicio)
                .put("status", "ATIVA"), admin), 201));
        assertThat(criada.get("empresaId").asString()).isEqualTo(id("A-C"));
        assertThat(Instant.parse(criada.get("inicioVigencia").asString()))
                .isCloseTo(Instant.parse(inicio), org.assertj.core.api.Assertions.within(1, java.time.temporal.ChronoUnit.MILLIS));
        assertThat(criada.get("status").asString()).isEqualTo("ATIVA");

        var politicaId = criada.get("id").asString();
        var alterada = json.readTree(corpo(enviar("PUT", politicas("A") + "/" + politicaId,
                json.createObjectNode().put("nome", "Limite por chamada")
                        .put("tipoRegra", "LIMITE_TOKENS_SAIDA")
                        .put("maximoTokensSaida", 200)
                        .put("inicioVigencia", inicio)
                        .put("status", "INATIVA"), admin), 200));
        assertThat(alterada.get("maximoTokensSaida").asInt()).isEqualTo(200);
        assertThat(alterada.get("status").asString()).isEqualTo("INATIVA");
        assertThat(json.readTree(corpo(enviar("GET", politicas("A"), null, admin), 200))).hasSize(1);
    }

    @Test
    void gerenteEColaboradorNaoPodemAlterarPoliticas() throws Exception {
        var payload = json.createObjectNode().put("nome", "Bloquear risco crítico")
                .put("tipoRegra", "CATEGORIA_RISCO_BLOQUEADA")
                .put("categoriaRiscoBloqueada", "CRITICO")
                .put("inicioVigencia", Instant.now().minusSeconds(60).toString())
                .put("status", "ATIVA");
        var gerente = autenticar(email("A-M"), SENHA);
        var colaborador = autenticar(email("A-C"), SENHA);

        assertThat(enviar("POST", politicas("A"), payload, gerente).statusCode()).isEqualTo(403);
        assertThat(enviar("POST", politicas("A"), payload, colaborador).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_governance_policies WHERE company_id = ?",
                Integer.class, id("A-C"))).isZero();
    }

    @Test
    void gatewayPermitePoliticaCompativelEBloqueiaViolacaoAntesDoProvedorComAlertaSeguro() {
        var alertasAntes = contador("qsoft.alertas.gerados", "categoria", "LIMITE_TOKENS");
        cadastrarAutorizadoDireto("A");
        var politica = politicas.criar(id("A-C"), new PoliticasIaUseCase.Entrada(
                "Limite de saída", PoliticasIaUseCase.TipoRegra.LIMITE_TOKENS_SAIDA,
                id("TOOL"), id("MODEL"), 20, null, null,
                Instant.now().minusSeconds(60), null, PoliticasIaUseCase.Status.ATIVA));
        var chamadas = new AtomicInteger();
        ProvedorIa provedor = new ProvedorIa() {
            public Identificacao identificar(SolicitacaoIa solicitacao) {
                return new Identificacao("openai", solicitacao.modelo());
            }
            public RespostaIa gerar(SolicitacaoIa solicitacao) {
                chamadas.incrementAndGet();
                return new RespostaIa("openai", "req-policy", solicitacao.modelo(),
                        RespostaIa.Resultado.CONCLUIDA, "ok", RespostaIa.MotivoTermino.NAO_APLICAVEL,
                        null, null, Duration.ofMillis(1));
            }
        };
        var servico = new GerarRespostaIaService(provedor, metadado -> { }, Clock.systemUTC(),
                catalogo, avaliadorPoliticas, alertas, metricas);
        var contexto = new ContextoUsoIa(id("A-C"), id("A-C"), CategoriaRisco.BAIXO);

        servico.gerar(contexto, new SolicitacaoIa(
                id("TOOL"), id("MODEL"), "gpt-catalog-test", "conteúdo permitido", 20));
        assertThat(chamadas).hasValue(1);

        var conteudoSensivel = "segredo-que-nao-pode-ser-persistido";
        assertThatThrownBy(() -> servico.gerar(contexto, new SolicitacaoIa(
                id("TOOL"), id("MODEL"), "gpt-catalog-test", conteudoSensivel, 21)))
                .isInstanceOf(PoliticaVioladaException.class);
        assertThat(chamadas).hasValue(1);
        var alerta = jdbc.queryForMap("""
                SELECT company_id, user_id, category, rule_description
                FROM ai_governance_alerts WHERE company_id = ?
                """, id("A-C"));
        assertThat(alerta).containsEntry("company_id", id("A-C"))
                .containsEntry("user_id", id("A-C"))
                .containsEntry("category", "LIMITE_TOKENS");
        assertThat(alerta.get("rule_description").toString()).doesNotContain(conteudoSensivel);
        assertThat(contador("qsoft.alertas.gerados", "categoria", "LIMITE_TOKENS") - alertasAntes)
                .isEqualTo(1);

        politicas.atualizar(id("A-C"), politica.id(), new PoliticasIaUseCase.Entrada(
                politica.nome(), politica.tipoRegra(), politica.ferramentaId(), politica.modeloId(),
                politica.maximoTokensSaida(), null, null, politica.inicioVigencia(), null,
                PoliticasIaUseCase.Status.INATIVA));
        servico.gerar(contexto, new SolicitacaoIa(
                id("TOOL"), id("MODEL"), "gpt-catalog-test", "alteração imediata", 21));
        assertThat(chamadas).hasValue(2);
    }

    private double contador(String nome, String tag, String valor) {
        return meterRegistry.find(nome).tag(tag, valor).counter() == null ? 0
                : meterRegistry.find(nome).tag(tag, valor).counter().count();
    }

    private double resumo(String nome) {
        return meterRegistry.find(nome).summary() == null ? 0 : meterRegistry.find(nome).summary().totalAmount();
    }

    private void criarEmpresa(String grupo) throws Exception {
        corpo(enviar("POST", "/api/v1/empresas", json.createObjectNode()
                .put("id", id(grupo + "-C")).put("nome", "Empresa " + id(grupo))
                .put("setor", "Tecnologia").put("porte", "Pequena").put("quantidadeColaboradores", 5), admin), 201);
        corpo(enviar("POST", empresa(grupo) + "/departamentos", json.createObjectNode()
                .put("id", id(grupo + "-D")).put("nome", "Departamento " + grupo), admin), 201);
        corpo(enviar("POST", empresa(grupo) + "/cargos", json.createObjectNode()
                .put("id", id(grupo + "-J")).put("nome", "Analista " + grupo), admin), 201);
    }

    private void criarUsuario(String grupo, String pessoa, String perfil) throws Exception {
        corpo(enviar("POST", empresa(grupo) + "/usuarios", json.createObjectNode()
                .put("id", id(grupo + "-" + pessoa)).put("departamentoId", id(grupo + "-D"))
                .put("cargoId", id(grupo + "-J")).put("senioridade", "Pleno")
                .put("dataContratacao", "2026-01-01").put("centroCusto", "CC-1")
                .put("email", email(grupo + "-" + pessoa)).put("senha", SENHA)
                .put("perfil", perfil).put("ativo", true), admin), 201);
    }

    private void cadastrarAutorizado(String grupo) throws Exception {
        corpo(enviar("POST", catalogo(grupo), json.createObjectNode()
                .put("ferramentaId", id("TOOL")).put("modeloId", id("MODEL"))
                .put("status", "AUTORIZADO"), admin), 201);
    }

    private void cadastrarAutorizadoDireto(String grupo) {
        catalogo.cadastrar(id(grupo + "-C"), id("TOOL"), id("MODEL"), CatalogoModelosUseCase.Status.AUTORIZADO);
    }

    private String autenticar(String email, String senha) throws Exception {
        return json.readTree(corpo(enviar("POST", "/api/login", json.createObjectNode()
                .put("email", email).put("password", senha), null), 200)).get("accessToken").asString();
    }

    private HttpResponse<String> enviar(String metodo, String caminho, JsonNode payload, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(15)).header("Accept", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (payload == null) builder.method(metodo, HttpRequest.BodyPublishers.noBody());
        else builder.header("Content-Type", "application/json")
                .method(metodo, HttpRequest.BodyPublishers.ofString(payload.toString()));
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String corpo(HttpResponse<String> resposta, int status) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(status);
        return resposta.body();
    }

    private String empresa(String grupo) { return "/api/v1/empresas/" + id(grupo + "-C"); }
    private String catalogo(String grupo) { return empresa(grupo) + "/catalogo-modelos"; }
    private String politicas(String grupo) { return empresa(grupo) + "/politicas-ia"; }
    private String item(String grupo) { return catalogo(grupo) + "/" + id("TOOL") + "/" + id("MODEL"); }
    private String email(String sufixo) { return (prefixo + "-" + sufixo + "@example.com").toLowerCase(Locale.ROOT); }
    private String id(String sufixo) { return prefixo + "-" + sufixo; }
}
