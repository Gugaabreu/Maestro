package espm.qsoftaigovernance.gatewayia;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.GerarRespostaIaUseCase;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.gatewayia.infrastructure.openai.OpenAiProperties;
import espm.qsoftaigovernance.governanca.application.TraceContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;

/** Demonstração explícita do provedor real. Requer banco descartável e uma chave autorizada. */
@EnabledIfEnvironmentVariable(named = "SUI386_DEMONSTRAR_OPENAI", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "gateway.ia.openai.base-url=https://api.openai.com/v1",
        "gateway.ia.openai.modelo=gpt-4o-mini",
        "gateway.ia.openai.timeout=PT30S",
        "gateway.ia.openai.maximo-tentativas=1"
})
@ActiveProfiles("dev")
@ContextConfiguration(initializers = Sui386OpenAiDemonstracaoIT.BancoIsolado.class)
class Sui386OpenAiDemonstracaoIT {

    private static final String EMPRESA = "SUI386-C01";
    private static final String USUARIO = "SUI386-E01";
    private static final String FERRAMENTA = "SUI386-OPENAI";
    private static final String MODELO = "SUI386-MINI";
    private static final int LIMITE_SAIDA = 16;

    @Autowired private JdbcTemplate jdbc;
    @Autowired private GerarRespostaIaUseCase gateway;
    @Autowired private OpenAiProperties configuracao;
    @Autowired private MeterRegistry metricas;
    @Autowired private JsonMapper json;

    @Test
    void rastreiaUmaChamadaRealAteOPostgreSqlEAsMetricasOperacionais() {
        assertThat(jdbc.queryForObject("SELECT current_database()", String.class)).isEqualTo("maestro_sui386");
        assertThat(configuracao.apiKey() != null && !configuracao.apiKey().isBlank())
                .as("Credencial autorizada configurada").isTrue();
        prepararIdentidadeECatalogo();
        var trace = UUID.randomUUID().toString();
        var sucessoAntes = chamadas("success");
        var erroAntes = chamadas("error");

        try (var escopo = MDC.putCloseable(TraceContext.MDC_KEY, trace)) {
            var solicitacao = new SolicitacaoIa(FERRAMENTA, MODELO, null, "Reply with just OK.", LIMITE_SAIDA);
            try {
                var resposta = gateway.gerar(new ContextoUsoIa(EMPRESA, USUARIO, CategoriaRisco.BAIXO), solicitacao);
                var registro = registro();
                var uso = resposta.usoTokens();
                assertThat(registro)
                        .containsEntry("provider", resposta.provedor())
                        .containsEntry("model", resposta.modelo())
                        .containsEntry("status", resposta.resultado().name())
                        .containsEntry("external_request_id", resposta.requisicaoId())
                        .containsEntry("input_tokens", uso == null ? null : uso.entrada())
                        .containsEntry("output_tokens", uso == null ? null : uso.saida())
                        .containsEntry("cost_usd", resposta.custoUsd());
                assertThat(chamadas("success") - sucessoAntes).isEqualTo(1);
                assertThat(chamadasConsolidadas()).isZero();
                registrarEvidencia(trace, registro, "RESPOSTA_DO_PROVEDOR", "success", sucessoAntes);
                assertThat(resposta.resultado()).isEqualTo(Resultado.CONCLUIDA);
            } catch (FalhaProvedorIaException falha) {
                var registro = registro();
                assertThat(registro).containsEntry("status", "ERRO").containsEntry("error_type", falha.tipo().name());
                assertThat(chamadas("error") - erroAntes).isEqualTo(1);
                assertThat(chamadasConsolidadas()).isZero();
                registrarEvidencia(trace, registro, "FALHA_NORMALIZADA", "error", erroAntes);
                throw new AssertionError("Chamada real sem resposta de geração. Tipo: " + falha.tipo().name());
            }
        }
    }

    private Map<String, Object> registro() {
        return jdbc.queryForMap("""
                SELECT usage_metadata_id, occurred_at, company_id, user_id, provider, model,
                       input_tokens, output_tokens, cost_usd, latency_ms, status,
                       error_type, error_code, risk_category, external_request_id
                FROM ai_gateway_usage_metadata
                WHERE company_id = ? AND user_id = ?
                """, EMPRESA, USUARIO);
    }

    private void registrarEvidencia(String trace, Map<String, Object> registro, String resultado,
                                     String tag, double contadorAntes) {
        var evidencia = new LinkedHashMap<String, Object>();
        evidencia.put("traceId", trace);
        evidencia.put("resultado", resultado);
        evidencia.put("modeloSolicitado", configuracao.modelo());
        evidencia.put("timeout", configuracao.timeout().toString());
        evidencia.put("tentativasMaximas", configuracao.maximoTentativas());
        evidencia.put("maxOutputTokens", LIMITE_SAIDA);
        evidencia.put("metadado", registro);
        evidencia.put("deltaChamadasOperacionais", chamadas(tag) - contadorAntes);
        evidencia.put("registrosNoHistoricoConsolidado", chamadasConsolidadas());
        System.out.println("SUI386_EVIDENCIA " + json.writeValueAsString(evidencia));
    }

    private double chamadas(String resultado) {
        var contador = metricas.find("qsoft.gateway.chamadas").tag("resultado", resultado).counter();
        return contador == null ? 0 : contador.count();
    }

    private long chamadasConsolidadas() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ai_usage_logs WHERE company_id = ?", Long.class, EMPRESA);
    }

    private void prepararIdentidadeECatalogo() {
        jdbc.update("INSERT INTO companies VALUES (?, 'Demonstração SUI-386', 'Tecnologia', 'Pequena', 1)", EMPRESA);
        jdbc.update("""
                INSERT INTO departments (department_id, company_id, department_name, department_name_normalized)
                VALUES ('SUI386-D01', ?, 'Engenharia', 'engenharia')
                """, EMPRESA);
        jdbc.update("""
                INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, active)
                VALUES (?, ?, 'SUI386-D01', ?, 'Pleno', DATE '2026-01-01', TRUE)
                """, USUARIO, EMPRESA, paraEmpresa(jdbc, EMPRESA));
        jdbc.update("""
                INSERT INTO auth_users (user_id, company_id, email_normalized, password_hash, active, access_role)
                VALUES (?, ?, 'sui386@example.com', 'hash-controlado', TRUE, 'COLLABORATOR')
                """, USUARIO, EMPRESA);
        jdbc.update("INSERT INTO ai_tools VALUES (?, 'OpenAI SUI-386', 'openai', 'IA', 'Teste')", FERRAMENTA);
        jdbc.update("INSERT INTO ai_models VALUES (?, ?, 'gpt-4o-mini', 'GPT-4o', NULL, NULL)", MODELO, FERRAMENTA);
        jdbc.update("INSERT INTO authorized_ai_models VALUES (?, ?, ?, 'AUTORIZADO', CURRENT_TIMESTAMP)",
                EMPRESA, FERRAMENTA, MODELO);
    }

    static final class BancoIsolado implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext contexto) {
            var ambiente = contexto.getEnvironment();
            var url = ambiente.getProperty("spring.datasource.url", "");
            if (!url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1|\\[::1\\])(:[0-9]+)?/maestro_sui386")
                    || diverge(ambiente.getProperty("spring.datasource.hikari.jdbc-url"), url)
                    || diverge(ambiente.getProperty("spring.flyway.url"), url)) {
                throw new IllegalStateException("Use um PostgreSQL local com banco maestro_sui386 para a demonstração.");
            }
        }

        private static boolean diverge(String configurada, String esperada) {
            return configurada != null && !configurada.isBlank() && !configurada.equals(esperada);
        }
    }
}
