package espm.qsoftaigovernance.aprendizado.interfaces;

import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import espm.qsoftaigovernance.governanca.infrastructure.TraceIdFilter;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.AfterTransaction;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:aprendizado_http;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        // O catálogo desta suíte é sintético. PostgreSqlSchemaIT exercita a publicação.
        "spring.flyway.target=40",
        "finops.alertas.agendamento-habilitado=false"
})
@ActiveProfiles("test")
@Import(AprendizadoHttpTests.RelogioTeste.class)
@Transactional
class AprendizadoHttpTests {
    private static final Instant AGORA = Instant.parse("2026-11-19T20:00:00Z");
    private static final String EMPRESA = "MICRO-A";
    private static final String OUTRA_EMPRESA = "MICRO-B";
    private static final String COLABORADOR = "MICRO-PESSOA";
    private static final String COLEGA = "MICRO-COLEGA";
    private static final String GESTOR = "MICRO-GESTOR";
    private static final String ADMIN_EMPRESA = "MICRO-ADMIN";
    private static final String PESSOA_OUTRA_EMPRESA = "MICRO-OUTRA";
    private static final String PEDIDO = "{\"codigoTecnica\":\"ML-P02\"}";
    private static final String MARCADOR = "[EXEMPLO_FICTICIO]";
    private static final String RESPOSTA_CORRETA = MARCADOR + " Classificar itens em uma tabela.";

    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired WebApplicationContext contexto;
    @Autowired @Qualifier("springSecurityFilterChain") Filter seguranca;
    @Autowired TraceIdFilter rastreamento;

    @MockitoBean GeradorLicao gerador;

    private MockMvc http;
    private String autorizacao;

    @BeforeTransaction
    void prepararIdentidades() {
        cadastrarEmpresa(EMPRESA);
        cadastrarEmpresa(OUTRA_EMPRESA);
        cadastrarColaborador(EMPRESA, COLABORADOR);
        cadastrarColaborador(EMPRESA, COLEGA);
        cadastrarColaborador(EMPRESA, GESTOR);
        cadastrarColaborador(EMPRESA, ADMIN_EMPRESA);
        jdbc.update("UPDATE auth_users SET access_role = 'MANAGER' WHERE user_id = ?", GESTOR);
        jdbc.update("UPDATE auth_users SET access_role = 'TENANT_ADMIN' WHERE user_id = ?", ADMIN_EMPRESA);
        jdbc.update("INSERT INTO department_managers (manager_id, company_id, department_id) VALUES (?, ?, ?)",
                GESTOR, EMPRESA, departamento(EMPRESA));
        cadastrarColaborador(OUTRA_EMPRESA, PESSOA_OUTRA_EMPRESA);
    }

    @BeforeEach
    void preparar() {
        http = MockMvcBuilders.webAppContextSetup(contexto).addFilters(rastreamento, seguranca).build();
        cadastrarLicao("ML-P02");
        autorizacao = bearer(EMPRESA, COLABORADOR);
    }

    @AfterTransaction
    void limparIdentidades() {
        jdbc.update("DELETE FROM authentication_login_events WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM department_managers WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM auth_users WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM employees WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM job_roles WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM departments WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
        jdbc.update("DELETE FROM companies WHERE company_id IN (?, ?)", EMPRESA, OUTRA_EMPRESA);
    }

    @Test
    void praticaPorPedidoGuardaProgressoECorrigeSemGravarOTexto() throws Exception {
        var oferta = solicitarLicao();
        assertThat(solicitarLicao()).isEqualTo(oferta);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_offers", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT rule_id FROM learning_offers", UUID.class)).isNull();

        http.perform(get(oferta).header("Authorization", autorizacao))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.estado").value("OFERECIDA"))
                .andExpect(jsonPath("$.passosVistos").isEmpty())
                .andExpect(jsonPath("$.origem").value("CURADA"))
                .andExpect(jsonPath("$.rubrica").doesNotHaveJsonPath());
        http.perform(post(oferta + "/passos/CONCEITO").header("Authorization", autorizacao))
                .andExpect(problemaComTrace(409, "SUBMISSAO_NAO_PERMITIDA"));
        for (var passo : List.of("TEORIA", "CONCEITO", "PRATICA", "DESAFIO")) {
            http.perform(post(oferta + "/passos/" + passo).header("Authorization", autorizacao))
                    .andExpect(status().isNoContent());
        }
        http.perform(post(oferta + "/passos/DESAFIO").header("Authorization", autorizacao))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_progress", Integer.class)).isEqualTo(4);

        var envio = post(oferta + "/desafio").header("Authorization", autorizacao).contentType(APPLICATION_JSON);
        http.perform(envio.content(corpoDesafio(RESPOSTA_CORRETA)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("APRENDIZADO_INVALIDO"));
        var primeira = avaliar(oferta, "primeiro-envio", "Somente um item.");
        var reprovada = http.perform(primeira).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("NAO_APROVADO"))
                .andExpect(jsonPath("$.criteriosNaoAtendidos[0]").value("MARCADOR"))
                .andExpect(jsonPath("$.tentativasRestantes").value(2))
                .andReturn().getResponse().getContentAsString();

        http.perform(avaliar(oferta, "primeiro-envio", "Somente um item.")).andExpect(status().isOk())
                .andExpect(content().json(reprovada));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_challenge_results", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT idempotency_key FROM learning_challenge_results", String.class))
                .matches("[0-9a-f]{64}");

        publicarNovaRubrica();
        http.perform(avaliar(oferta, "primeiro-envio", "Somente um item.")).andExpect(status().isOk())
                .andExpect(content().json(reprovada));

        http.perform(avaliar(oferta, "segunda-tentativa", RESPOSTA_CORRETA))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultado").value("APROVADO"))
                .andExpect(jsonPath("$.criteriosAtendidos[0]").value("MARCADOR"))
                .andExpect(jsonPath("$.tentativasRestantes").value(1))
                .andExpect(jsonPath("$.texto").doesNotHaveJsonPath());
        http.perform(get(oferta).header("Authorization", autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CONCLUIDA"))
                .andExpect(jsonPath("$.passosVistos.length()").value(4));
        assertThat(jdbc.queryForList("SELECT criteria_met FROM learning_challenge_results", String.class))
                .allSatisfy(criterios -> assertThat(criterios).doesNotContain(RESPOSTA_CORRETA));

        http.perform(post(oferta + "/utilidade").header("Authorization", autorizacao).contentType(APPLICATION_JSON)
                .content("{\"nota\":6}")).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_feedback", Integer.class)).isZero();
        http.perform(post(oferta + "/utilidade").header("Authorization", autorizacao).contentType(APPLICATION_JSON)
                .content("{\"nota\":4}")).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT usefulness_score FROM learning_feedback", Integer.class)).isEqualTo(4);
        for (int nota : List.of(4, 5)) {
            http.perform(post(oferta + "/utilidade").header("Authorization", autorizacao)
                    .contentType(APPLICATION_JSON).content("{\"nota\":" + nota + "}"))
                    .andExpect(status().isNoContent());
        }
        assertThat(jdbc.queryForObject("SELECT usefulness_score FROM learning_feedback", Integer.class)).isEqualTo(5);
    }

    @Test
    void sinalDeRiscoSoEfetivaOfertaEmComandoEParaOProprioColaborador() throws Exception {
        var tecnica = cadastrarLicao("ML-P01");
        jdbc.update("""
                INSERT INTO learning_trigger_rules (rule_id, technique_id, trigger_type, active, conditions, precedence)
                VALUES (?, ?, 'OCORRENCIA', TRUE, CAST('[]' AS JSONB), 1)
                """, UUID.randomUUID(), tecnica);
        jdbc.update("""
                INSERT INTO ai_governance_alerts
                    (alert_id, company_id, user_id, department_id, occurred_at, category, severity, rule_description)
                VALUES (?, ?, ?, ?, ?, 'RISCO_BLOQUEADO', 'CRITICA', 'Política de teste')
                """, UUID.randomUUID(), EMPRESA, COLABORADOR, departamento(EMPRESA), OffsetDateTime.ofInstant(AGORA.minusSeconds(1), ZoneOffset.UTC));

        http.perform(get(base(EMPRESA)).queryParam("tela", "PAINEL_COLABORADOR").header("Authorization", autorizacao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas").isEmpty())
                .andExpect(jsonPath("$.catalogo.length()").value(2));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_offers", Integer.class)).isZero();

        http.perform(contexto(bearer(EMPRESA, COLEGA))).andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas").isEmpty());
        var primeiraResposta = http.perform(contexto(autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas[0].codigoTecnica").value("ML-P01"))
                .andReturn().getResponse().getContentAsString();
        var ofertaId = json.readTree(primeiraResposta).path("ofertas").path(0).path("ofertaId").asString();
        http.perform(contexto(autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas.length()").value(1))
                .andExpect(jsonPath("$.ofertas[0].ofertaId").value(ofertaId));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_offers", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT offer_id FROM learning_offers", UUID.class))
                .isEqualTo(UUID.fromString(ofertaId));
        assertThat(jdbc.queryForObject("SELECT employee_id FROM learning_offers", String.class)).isEqualTo(COLABORADOR);
    }

    @Test
    void telasDeGestorEAdminRespeitamOPerfilDoTitular() throws Exception {
        var admin = bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN");
        http.perform(get(base(EMPRESA)).queryParam("tela", "PAINEL_ADMIN").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.catalogo").isEmpty());
        http.perform(post(base(EMPRESA) + "/contextuais").header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"tela\":\"PAINEL_ADMIN\"}"))
                .andExpect(status().isOk());

        var gestor = bearer(EMPRESA, GESTOR, "MANAGER");
        http.perform(get(base(EMPRESA)).queryParam("tela", "PAINEL_GESTOR").header("Authorization", gestor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.catalogo").isEmpty());
        http.perform(post(base(EMPRESA) + "/contextuais").header("Authorization", gestor)
                        .contentType(APPLICATION_JSON)
                        .content("{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-08-01\",\"to\":\"2026-10-01\"}"))
                .andExpect(status().isOk());

        http.perform(get(base(EMPRESA)).queryParam("tela", "PAINEL_GESTOR").header("Authorization", autorizacao))
                .andExpect(problemaComTrace(403, "ACESSO_NEGADO"));
        http.perform(post(base(EMPRESA) + "/contextuais").header("Authorization", autorizacao)
                        .contentType(APPLICATION_JSON).content("{\"tela\":\"PAINEL_ADMIN\"}"))
                .andExpect(problemaComTrace(403, "ACESSO_NEGADO"));
        http.perform(post(base(EMPRESA) + "/contextuais").header("Authorization", bearerGlobal())
                        .contentType(APPLICATION_JSON)
                        .content("{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-08-01\",\"to\":\"2026-10-01\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void catalogoEficaciaRespeitaPerfilTenantEFiltros() throws Exception {
        var rota = "/api/v1/empresas/" + EMPRESA + "/aprendizado/catalogo-eficacia";
        var parametros = "?inicio=2026-08-01&fim=2026-11-01";
        http.perform(get(rota + parametros).header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.escopo").value("EMPRESA"));
        http.perform(get(rota + parametros).header("Authorization", bearer(EMPRESA, GESTOR, "MANAGER")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.escopo").value("DEPARTAMENTO"))
                .andExpect(jsonPath("$.escopoId").value(departamento(EMPRESA)));
        http.perform(get(rota + parametros).header("Authorization", autorizacao)).andExpect(status().isForbidden());
        http.perform(get(rota + parametros).header("Authorization", bearerGlobal())).andExpect(status().isForbidden());
        http.perform(get("/api/v1/empresas/" + OUTRA_EMPRESA + "/aprendizado/catalogo-eficacia" + parametros)
                        .header("Authorization", bearer(EMPRESA, GESTOR, "MANAGER")))
                .andExpect(problemaComTrace(403, "ACESSO_NEGADO"));
        http.perform(get(rota + parametros + "&employee=x")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
        http.perform(get(rota + "?fim=2026-11-01&filtro=x")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
        http.perform(get(rota + "?inicio=2026-08-01&filtro=x")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
        http.perform(get(rota + "?inicio=2026-08-01&inicio=2026-09-01&fim=2026-11-01")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
        http.perform(get(rota + "?inicio=2026-08-01&fim=2026-10-01&fim=2026-11-01")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
        http.perform(get(rota + "?inicio=2026-08-XX&fim=2026-11-01")
                        .header("Authorization", bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pedidoExplicitoUsaSomenteOCatalogoDoPerfilAutenticado() throws Exception {
        cadastrarLicao("ML-G01", "MANAGER");
        cadastrarLicao("ML-G03", "TENANT_ADMIN");

        var gestor = bearer(EMPRESA, GESTOR, "MANAGER");
        http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", gestor)
                        .contentType(APPLICATION_JSON).content("{\"codigoTecnica\":\"ML-G01\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.codigoTecnica").value("ML-G01"));
        http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", gestor)
                        .contentType(APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isNotFound());

        var admin = bearer(EMPRESA, ADMIN_EMPRESA, "TENANT_ADMIN");
        http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", admin)
                        .contentType(APPLICATION_JSON).content("{\"codigoTecnica\":\"ML-G03\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.codigoTecnica").value("ML-G03"));
        http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", bearerGlobal())
                        .contentType(APPLICATION_JSON).content("{\"codigoTecnica\":\"ML-G03\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void contextoDeGestorRejeitaJanelaForaDoContratoAntesDoEscopo() throws Exception {
        var gestor = bearer(EMPRESA, GESTOR, "MANAGER");
        for (var corpo : List.of(
                "{\"tela\":\"PAINEL_GESTOR\"}",
                "{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-08-02\",\"to\":\"2026-10-01\"}",
                "{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-02-01\",\"to\":\"2026-10-01\"}",
                "{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-08-01\",\"to\":\"2026-12-01\"}",
                "{\"tela\":\"PAINEL_GESTOR\",\"from\":\"2026-08-01\",\"to\":\"2026-10-01\",\"extra\":true}")) {
            http.perform(post(base(EMPRESA) + "/contextuais").header("Authorization", gestor)
                            .contentType(APPLICATION_JSON).content(corpo))
                    .andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_offers", Integer.class)).isZero();
    }

    @Test
    void soOTitularDaOfertaPodeLerOuAlterarOProgresso() throws Exception {
        var oferta = solicitarLicao();
        http.perform(get(oferta)).andExpect(status().isUnauthorized());
        http.perform(get(oferta).header("Authorization", bearer(EMPRESA, COLEGA)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.codigo").value("RECURSO_NAO_ENCONTRADO"));
        http.perform(post(oferta + "/passos/TEORIA").header("Authorization", bearer(EMPRESA, COLEGA)))
                .andExpect(status().isNotFound());

        var outraAutorizacao = bearer(OUTRA_EMPRESA, PESSOA_OUTRA_EMPRESA);
        http.perform(get(oferta).header("Authorization", outraAutorizacao))
                .andExpect(problemaComTrace(403, "ACESSO_NEGADO"));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM authentication_login_events
                WHERE company_id = ? AND target_company_id = ? AND user_id = ?
                """, Integer.class, OUTRA_EMPRESA, EMPRESA, PESSOA_OUTRA_EMPRESA)).isEqualTo(1);
        var ofertaNaOutraEmpresa = oferta.replace(base(EMPRESA), base(OUTRA_EMPRESA));
        http.perform(get(ofertaNaOutraEmpresa).header("Authorization", outraAutorizacao))
                .andExpect(problemaComTrace(404, "RECURSO_NAO_ENCONTRADO"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_progress", Integer.class)).isZero();
    }

    @Test
    void novaOfertaNoMesmoMesAposSeteDiasPreservaTentativaAnterior() throws Exception {
        var antiga = solicitarLicao();
        for (var passo : List.of("TEORIA", "CONCEITO", "PRATICA", "DESAFIO")) {
            http.perform(post(antiga + "/passos/" + passo).header("Authorization", autorizacao))
                    .andExpect(status().isNoContent());
        }
        http.perform(avaliar(antiga, "primeira-oferta", "Somente um item.")).andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("NAO_APROVADO"));

        var id = UUID.fromString(antiga.substring(antiga.lastIndexOf('/') + 1));
        datarOferta(id, AGORA.minus(7, ChronoUnit.DAYS).plusSeconds(1));
        assertThat(solicitarLicao()).isEqualTo(antiga);

        datarOferta(id, AGORA.minus(7, ChronoUnit.DAYS));
        var nova = solicitarLicao();
        assertThat(nova).isNotEqualTo(antiga);
        assertThat(jdbc.queryForList("SELECT period FROM learning_offers", String.class))
                .containsExactly("2026-11", "2026-11");
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM learning_challenge_results WHERE offer_id = ?", Integer.class, id)).isEqualTo(1);
        http.perform(get(nova).header("Authorization", autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.tentativasRestantes").value(3));
    }

    private void datarOferta(UUID id, Instant instante) {
        var data = OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
        jdbc.update("UPDATE learning_offers SET offered_at = ? WHERE offer_id = ?", data, id);
        jdbc.update("UPDATE learning_progress SET seen_at = ? WHERE offer_id = ?", data, id);
        jdbc.update("UPDATE learning_challenge_results SET evaluated_at = ? WHERE offer_id = ?", data, id);
    }

    @Test
    void jsonMalformadoRetornaProblemDetailComTraceIdDoCabecalho() throws Exception {
        var traceId = "sui392-json-invalido";
        http.perform(post(base(EMPRESA) + "/contextuais")
                        .header("Authorization", autorizacao)
                        .header(TraceContext.HEADER, traceId)
                        .contentType(APPLICATION_JSON)
                        .content("{\"tela\":"))
                .andExpect(problemaComTrace(400, "APRENDIZADO_INVALIDO"))
                .andExpect(header().string(TraceContext.HEADER, traceId));
    }

    @Test
    void rejeitaEntradasForaDoContratoSemGravarAcoes() throws Exception {
        var base = base(EMPRESA);
        for (var filtro : List.of("tela", "funcionarioId")) {
            http.perform(get(base).queryParam(filtro, "OUTRA_TELA").header("Authorization", autorizacao))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("APRENDIZADO_INVALIDO"));
        }
        http.perform(get(base).queryParam("tela", "PAINEL_COLABORADOR").queryParam("funcionarioId", COLEGA)
                        .header("Authorization", autorizacao))
                .andExpect(status().isBadRequest());
        for (var jsonInvalido : List.of("[]", "{}", "{\"tela\":3}", "{\"tela\":\"OUTRA_TELA\"}",
                "{\"tela\":\"PAINEL_COLABORADOR\",\"empresaId\":\"OUTRA\"}")) {
            http.perform(post(base + "/contextuais").header("Authorization", autorizacao)
                    .contentType(APPLICATION_JSON).content(jsonInvalido)).andExpect(status().isBadRequest());
        }
        http.perform(post(base + "/pedidos").header("Authorization", autorizacao).contentType(APPLICATION_JSON)
                .content("{\"codigoTecnica\":\"ML-P99\"}")).andExpect(status().isNotFound());
        http.perform(post(base + "/pedidos").header("Authorization", autorizacao).contentType(APPLICATION_JSON)
                .content("{\"codigoTecnica\":\"codigo-invalido\"}")).andExpect(status().isBadRequest());
        http.perform(get(base + "/id-invalido").header("Authorization", autorizacao))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_offers", Integer.class)).isZero();

        var oferta = solicitarLicao();
        http.perform(post(oferta + "/passos/INTRODUCAO").header("Authorization", autorizacao))
                .andExpect(status().isBadRequest());
        for (var notaInvalida : List.of("{\"nota\":\"5\"}", "{\"nota\":4.5}", "{\"nota\":2147483648}")) {
            http.perform(post(oferta + "/utilidade").header("Authorization", autorizacao)
                    .contentType(APPLICATION_JSON).content(notaInvalida)).andExpect(status().isBadRequest());
        }
        http.perform(avaliar(oferta, "chave-grande-" + "x".repeat(128), "Exemplo fictício"))
                .andExpect(status().isBadRequest());
        http.perform(avaliar(oferta, "chave-valida", "x".repeat(50_001))).andExpect(status().isBadRequest());
        http.perform(avaliar(oferta, "chave-valida", "   ")).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_challenge_results", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_progress", Integer.class)).isZero();
    }

    @Test
    void catalogoRecusaLicaoIncompativelComRubricaOuPerfil() throws Exception {
        var semMarcadores = cadastrarLicao("ML-P01");
        var foraDoPerfil = cadastrarLicao("ML-P03");
        jdbc.update("UPDATE learning_lessons SET challenge_statement = ? WHERE technique_id = ?",
                "Enunciado sem marcadores nem termos obrigatórios.", semMarcadores);
        jdbc.update("UPDATE learning_techniques SET target_roles = CAST(? AS JSONB) WHERE technique_id = ?",
                "[\"MANAGER\"]", foraDoPerfil);

        http.perform(get(base(EMPRESA)).header("Authorization", autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.catalogo.length()").value(1))
                .andExpect(jsonPath("$.catalogo[0].codigoTecnica").value("ML-P02"));
    }

    @Test
    void dispensaDeOfertaIniciadaProtegeContraReenvioDoDesafio() throws Exception {
        var oferta = solicitarLicao();
        http.perform(post(oferta + "/passos/TEORIA").header("Authorization", autorizacao))
                .andExpect(status().isNoContent());
        http.perform(post(oferta + "/dispensa").header("Authorization", autorizacao))
                .andExpect(status().isNoContent());
        http.perform(get(base(EMPRESA)).header("Authorization", autorizacao)).andExpect(status().isOk())
                .andExpect(jsonPath("$.ofertas").isEmpty());
        http.perform(avaliar(oferta, "depois-da-dispensa", RESPOSTA_CORRETA)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_challenge_results", Integer.class)).isZero();
    }

    @Test
    void falhaAoConcluirReverteAvaliacaoEPermiteReenvioComAMesmaChave() throws Exception {
        var oferta = solicitarLicao();
        var id = UUID.fromString(oferta.substring(oferta.lastIndexOf('/') + 1));
        var tecnica = jdbc.queryForObject("SELECT technique_id FROM learning_techniques WHERE code = 'ML-P02'", UUID.class);
        for (var passo : List.of("TEORIA", "CONCEITO", "PRATICA", "DESAFIO")) {
            http.perform(post(oferta + "/passos/" + passo).header("Authorization", autorizacao))
                    .andExpect(status().isNoContent());
        }

        // As gravações sob teste começam uma transação própria a partir da fixture commitada.
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            jdbc.execute("""
                    ALTER TABLE learning_offers ADD CONSTRAINT ck_falha_teste_aprendizado
                    CHECK (offer_id <> CAST('%s' AS UUID) OR state <> 'CONCLUIDA')
                    """.formatted(id));
            try {
                http.perform(avaliar(oferta, "chave-transacional", RESPOSTA_CORRETA))
                        .andExpect(status().isInternalServerError())
                        .andExpect(jsonPath("$.codigo").value("ERRO_INTERNO"));
                assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM learning_challenge_results WHERE offer_id = ?", Integer.class, id)).isZero();
                assertThat(jdbc.queryForObject("SELECT state FROM learning_offers WHERE offer_id = ?", String.class, id))
                        .isEqualTo("INICIADA");
            } finally {
                jdbc.execute("ALTER TABLE learning_offers DROP CONSTRAINT ck_falha_teste_aprendizado");
            }
            http.perform(avaliar(oferta, "chave-transacional", RESPOSTA_CORRETA))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.tentativasRestantes").value(2));
        } finally {
            jdbc.update("DELETE FROM learning_challenge_results WHERE offer_id = ?", id);
            jdbc.update("DELETE FROM learning_progress WHERE offer_id = ?", id);
            jdbc.update("DELETE FROM learning_offers WHERE offer_id = ?", id);
            jdbc.update("DELETE FROM learning_lessons WHERE technique_id = ?", tecnica);
            jdbc.update("DELETE FROM learning_techniques WHERE technique_id = ?", tecnica);
            TestTransaction.start();
        }
    }


    @Test
    void publicaVarianteDaVersaoVigenteEPreservaOfertaCuradaJaIniciada() throws Exception {
        var tecnica = cadastrarLicao("ML-P01");
        var antiga = pedirP01(autorizacao);
        http.perform(post(antiga + "/passos/TEORIA").header("Authorization", autorizacao))
                .andExpect(status().isNoContent());
        when(gerador.gerar(eq("ML-P01"), eq("COLLABORATOR"), any())).thenAnswer(invocacao -> {
            GeradorLicao.LicaoMestra fonte = invocacao.getArgument(2);
            return new GeradorLicao.Resultado(fonte.teoria(), fonte.conceito(), "Prática adaptada",
                    fonte.desafio(), "gpt-4o-mini", "trace-sintetico");
        });

        http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.publicadas[0].situacao").value("PUBLICADA"))
                .andExpect(jsonPath("$.reprovadas").isEmpty());
        var salva = jdbc.queryForMap("""
                SELECT technique_id, corpus_version, model, trace_id, generated_at
                FROM learning_lessons WHERE origin = 'GERADA'
                """);
        assertThat(salva).containsEntry("technique_id", tecnica).containsEntry("corpus_version", "teste-1")
                .containsEntry("model", "gpt-4o-mini").containsEntry("trace_id", "trace-sintetico");
        assertThat(salva.get("generated_at")).isEqualTo(AGORA.atOffset(ZoneOffset.UTC));

        http.perform(get(antiga).header("Authorization", autorizacao))
                .andExpect(jsonPath("$.origem").value("CURADA"))
                .andExpect(jsonPath("$.pratica").value("Prática de teste"));
        var outraAutorizacao = bearer(EMPRESA, COLEGA);
        http.perform(get(pedirP01(outraAutorizacao)).header("Authorization", outraAutorizacao))
                .andExpect(jsonPath("$.origem").value("GERADA"))
                .andExpect(jsonPath("$.pratica").value("Prática adaptada"));
        http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                .andExpect(jsonPath("$.publicadas[0].situacao").value("JA_PUBLICADA"));
        verify(gerador, times(1)).gerar(eq("ML-P01"), eq("COLLABORATOR"), any());
    }

    @Test
    void indisponibilidadeEVarianteInvalidaMantemConteudoCurado() throws Exception {
        cadastrarLicao("ML-P01");
        when(gerador.gerar(eq("ML-P01"), eq("COLLABORATOR"), any()))
                .thenThrow(new GeradorLicao.Falha(GeradorLicao.Motivo.INDISPONIVEL))
                .thenThrow(new GeradorLicao.Falha(GeradorLicao.Motivo.RESPOSTA_INVALIDA))
                .thenReturn(new GeradorLicao.Resultado("Teoria de teste", "Conceito de teste", "Prazo: 72 dias",
                        "Peça para classificar [EXEMPLO_FICTICIO].", "gpt-4o-mini", "trace-sintetico"));
        for (var estado : List.of("GERACAO_INDISPONIVEL", "RESPOSTA_INVALIDA", "FORA_DA_CURADORIA")) {
            http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.publicadas").isEmpty())
                    .andExpect(jsonPath("$.reprovadas[0].situacao").value(estado));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_lessons WHERE origin = 'GERADA'", Integer.class))
                .isZero();
        http.perform(get(pedirP01(autorizacao)).header("Authorization", autorizacao))
                .andExpect(jsonPath("$.origem").value("CURADA"));
    }

    @Test
    void somenteAdminDaPlataformaPodeSolicitarParesDoPiloto() throws Exception {
        http.perform(comandoGeracao()).andExpect(status().isUnauthorized());
        for (var papel : List.of("COLLABORATOR", "MANAGER", "TENANT_ADMIN")) {
            http.perform(comandoGeracao().header("Authorization", bearer(EMPRESA, COLABORADOR, papel)))
                    .andExpect(status().isForbidden());
        }
        var foraDoRecorte = """
                {"pares":[{"codigoTecnica":"ML-P02","perfil":"COLLABORATOR"}]}
                """;
        http.perform(comandoGeracao().content(foraDoRecorte).header("Authorization", bearerGlobal()))
                .andExpect(problemaComTrace(400, "APRENDIZADO_INVALIDO"));
        var comCampoExtra = """
                {"pares":[{"codigoTecnica":"ML-P01","perfil":"COLLABORATOR","texto":"não aceito"}]}
                """;
        http.perform(comandoGeracao().content(comCampoExtra).header("Authorization", bearerGlobal()))
                .andExpect(problemaComTrace(400, "APRENDIZADO_INVALIDO"));
        http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                .andExpect(jsonPath("$.reprovadas[0].situacao").value("FONTE_INDISPONIVEL"));
        verifyNoInteractions(gerador);
    }


    @Test
    void loteInvalidoNaoTentaGerarNenhumaLicao() throws Exception {
        var corposInvalidos = List.of("[]", "{}", "{\"pares\":true}", "{\"pares\":[]}",
                "{\"pares\":[1,2,3,4]}", "{\"pares\":[true]}",
                "{\"pares\":[{\"codigoTecnica\":1,\"perfil\":\"COLLABORATOR\"}]}",
                "{\"pares\":[{\"codigoTecnica\":\"ML-P01\",\"perfil\":1}]}",
                """
                {"pares":[{"codigoTecnica":"ML-P01","perfil":"COLLABORATOR"},
                          {"codigoTecnica":"ML-P01","perfil":"COLLABORATOR"}]}
                """);
        var admin = bearerGlobal();
        for (var corpo : corposInvalidos) {
            http.perform(comandoGeracao().header("Authorization", admin).content(corpo))
                    .andExpect(problemaComTrace(400, "APRENDIZADO_INVALIDO"));
        }
        verifyNoInteractions(gerador);
    }

    @Test
    void trocaDaVersaoDuranteGeracaoImpedePublicacaoSobreAFonteAnterior() throws Exception {
        var tecnica = cadastrarLicao("ML-P01");
        var antiga = pedirP01(autorizacao);
        when(gerador.gerar(eq("ML-P01"), eq("COLLABORATOR"), any())).thenAnswer(invocacao -> {
            GeradorLicao.LicaoMestra fonte = invocacao.getArgument(2);
            jdbc.update("UPDATE learning_techniques SET active = FALSE WHERE technique_id = ?", tecnica);
            return new GeradorLicao.Resultado(fonte.teoria(), fonte.conceito(), "Prática adaptada",
                    fonte.desafio(), "gpt-4o-mini", "trace-da-versao-anterior");
        });

        http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicadas").isEmpty())
                .andExpect(jsonPath("$.reprovadas[0].situacao").value("FONTE_INDISPONIVEL"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM learning_lessons WHERE origin = 'GERADA'", Integer.class))
                .isZero();
        http.perform(get(antiga).header("Authorization", autorizacao))
                .andExpect(status().isOk()).andExpect(jsonPath("$.origem").value("CURADA"));
    }

    @Test
    void publicacaoConcluidaDuranteAChamadaAoProvedorPreservaAOrigemQueChegouPrimeiro() throws Exception {
        var tecnica = cadastrarLicao("ML-P01");
        when(gerador.gerar(eq("ML-P01"), eq("COLLABORATOR"), any())).thenAnswer(invocacao -> {
            GeradorLicao.LicaoMestra fonte = invocacao.getArgument(2);
            jdbc.update("""
                    INSERT INTO learning_lessons (lesson_id, technique_id, role, theory, concept, practice,
                        challenge_statement, corpus_version, origin, model, trace_id, generated_at)
                    SELECT ?, technique_id, role, theory, concept, 'Prática da primeira publicação',
                        challenge_statement, corpus_version, 'GERADA', 'gpt-4o-mini', 'trace-primeiro', ?
                    FROM learning_lessons WHERE technique_id = ? AND origin = 'CURADA'
                    """, UUID.randomUUID(), AGORA.atOffset(ZoneOffset.UTC), tecnica);
            return new GeradorLicao.Resultado(fonte.teoria(), fonte.conceito(), "Outra prática",
                    fonte.desafio(), "gpt-4o-mini", "trace-segundo");
        });

        http.perform(comandoGeracao().header("Authorization", bearerGlobal()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publicadas[0].situacao").value("JA_PUBLICADA"));
        assertThat(jdbc.queryForList("SELECT trace_id FROM learning_lessons WHERE origin = 'GERADA'", String.class))
                .containsExactly("trace-primeiro");
        http.perform(get(pedirP01(autorizacao)).header("Authorization", autorizacao))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pratica").value("Prática da primeira publicação"));
    }

    private static MockHttpServletRequestBuilder comandoGeracao() {
        return post("/api/v1/admin/aprendizado/geracao").contentType(APPLICATION_JSON)
                .content("""
                        {"pares":[{"codigoTecnica":"ML-P01","perfil":"COLLABORATOR"}]}
                        """);
    }

    private String pedirP01(String bearer) throws Exception {
        var resposta = http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("""
                                {"codigoTecnica":"ML-P01"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return base(EMPRESA) + "/" + json.readTree(resposta).path("ofertaId").asString();
    }

    private static ResultMatcher problemaComTrace(int statusEsperado, String codigo) {
        return resultado -> {
            status().is(statusEsperado).match(resultado);
            content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON).match(resultado);
            header().string("Cache-Control", "no-store").match(resultado);
            jsonPath("$.codigo").value(codigo).match(resultado);
            var traceId = resultado.getResponse().getHeader(TraceContext.HEADER);
            assertThat(traceId).isNotBlank();
            jsonPath("$.traceId").value(traceId).match(resultado);
        };
    }

    private String solicitarLicao() throws Exception {
        var resposta = http.perform(post(base(EMPRESA) + "/pedidos").header("Authorization", autorizacao)
                        .contentType(APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isOk()).andExpect(jsonPath("$.codigoTecnica").value("ML-P02"))
                .andReturn().getResponse().getContentAsString();
        return base(EMPRESA) + "/" + json.readTree(resposta).path("ofertaId").asString();
    }

    private MockHttpServletRequestBuilder avaliar(
            String oferta, String chave, String texto
    ) {
        return post(oferta + "/desafio").header("Authorization", autorizacao).header("Idempotency-Key", chave)
                .contentType(APPLICATION_JSON).content(corpoDesafio(texto));
    }

    private String corpoDesafio(String texto) {
        return json.createObjectNode().put("texto", texto).toString();
    }

    private static MockHttpServletRequestBuilder contexto(String bearer) {
        return post(base(EMPRESA) + "/contextuais").header("Authorization", bearer)
                .contentType(APPLICATION_JSON).content("{\"tela\":\"PAINEL_COLABORADOR\"}");
    }

    private static String base(String empresa) {
        return "/api/v1/empresas/" + empresa + "/aprendizado/ofertas";
    }

    private static String departamento(String empresa) {
        return empresa + "-DEP";
    }

    private void cadastrarEmpresa(String empresa) {
        jdbc.update("""
                INSERT INTO companies (company_id, company_name, industry, company_size, employee_count)
                VALUES (?, ?, 'Tecnologia', 'Pequena', 2)
                """, empresa, empresa);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES (?, ?, 'Operações', 'operações')
                """, departamento(empresa), empresa);
    }

    private void cadastrarColaborador(String empresa, String pessoa) {
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date,
                    cost_center, active)
                VALUES (?, ?, ?, ?, 'Pleno', DATE '2025-01-01', 'TESTE', TRUE)
                """, pessoa, empresa, departamento(empresa), paraEmpresa(jdbc, empresa));
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role, full_name)
                VALUES (?, ?, LOWER(?), 'hash-controlado', TRUE, 'COLLABORATOR', 'Colaborador sintético')
                """, pessoa, empresa, pessoa + "@example.test");
    }

    private void publicarNovaRubrica() {
        var antiga = jdbc.queryForObject("SELECT technique_id FROM learning_techniques WHERE code = 'ML-P02'", UUID.class);
        jdbc.update("UPDATE learning_techniques SET active = FALSE WHERE technique_id = ?", antiga);
        var rubricaAntiga = jdbc.queryForObject("SELECT rubric FROM learning_techniques WHERE technique_id = ?",
                String.class, antiga);
        var no = json.readTree(rubricaAntiga);
        var atualizada = (no.isString() ? no.asString() : rubricaAntiga)
                .replace("[EXEMPLO_FICTICIO]", "[OUTRO_EXEMPLO]").replace("Inclua um marcador de exemplo.", "Novo feedback.");
        var nova = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO learning_techniques (technique_id, code, title, lesson_type, target_roles,
                    target_duration_seconds, rubric, corpus_version, active)
                VALUES (?, 'ML-P02', 'Nova versão', 'PROMPTS', CAST('["COLLABORATOR"]' AS JSONB),
                    90, CAST(? AS JSONB), 'teste-2', TRUE)
                """, nova, atualizada);
        jdbc.update("""
                INSERT INTO learning_lessons (lesson_id, technique_id, role, theory, concept, practice,
                    challenge_statement, corpus_version, origin)
                VALUES (?, ?, 'COLLABORATOR', 'Nova teoria', 'Novo conceito', 'Nova prática',
                    'Peça para classificar [OUTRO_EXEMPLO].', 'teste-2', 'CURADA')
                """, UUID.randomUUID(), nova);
    }

    private UUID cadastrarLicao(String codigo) {
        return cadastrarLicao(codigo, "COLLABORATOR");
    }

    private UUID cadastrarLicao(String codigo, String perfil) {
        var tecnica = UUID.randomUUID();
        String rubrica = """
                {
                  "marcadoresObrigatorios": ["[EXEMPLO_FICTICIO]"],
                  "termosChave": ["classificar"],
                  "criterios": [
                    {"codigo": "MARCADOR", "obrigatorio": true,
                     "verificacao": {"tipo": "PRESENCA_DE_MARCADOR", "marcadores": ["[EXEMPLO_FICTICIO]"]},
                     "feedback": "Inclua um marcador de exemplo."}
                  ]
                }
                """;
        jdbc.update("""
                INSERT INTO learning_techniques (technique_id, code, title, lesson_type, target_roles,
                    target_duration_seconds, rubric, corpus_version, active)
                VALUES (?, ?, 'Classificar itens fictícios', 'PROMPTS', CAST(? AS JSONB),
                    90, CAST(? AS JSONB), 'teste-1', TRUE)
                """, tecnica, codigo, "[\"" + perfil + "\"]", rubrica);
        jdbc.update("""
                INSERT INTO learning_lessons (lesson_id, technique_id, role, theory, concept, practice,
                    challenge_statement, corpus_version, origin)
                VALUES (?, ?, ?, 'Teoria de teste', 'Conceito de teste', 'Prática de teste',
                    'Peça para classificar [EXEMPLO_FICTICIO].', 'teste-1', 'CURADA')
                """, UUID.randomUUID(), tecnica, perfil);
        return tecnica;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RelogioTeste {
        @Bean
        @Primary
        Clock aprendizadoClock() {
            return Clock.fixed(AGORA, ZoneOffset.UTC);
        }
    }

    private String bearer(String empresa, String pessoa) {
        return bearer(empresa, pessoa, "COLLABORATOR");
    }

    private String bearerGlobal() {
        return bearer(null, "ADMIN-PLATAFORMA-TESTE", "PLATFORM_ADMIN");
    }

    private String bearer(String empresa, String pessoa, String papel) {
        var agora = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("https://qsoft.local").subject(pessoa)
                .issuedAt(agora).expiresAt(agora.plusSeconds(300))
                .claim("token_use", "access").claim("roles", List.of(papel));
        if (empresa != null) {
            claims.claim("company_id", empresa);
        }
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims.build())).getTokenValue();
    }
}
