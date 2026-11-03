package espm.qsoftaigovernance.gatewayia;

import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.internal.GerarRespostaIaService;
import espm.qsoftaigovernance.gatewayia.application.spi.MetadadoUsoIaRepository;
import espm.qsoftaigovernance.gatewayia.application.spi.ProvedorIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.CategoriaRisco;
import espm.qsoftaigovernance.gatewayia.domain.MetadadoUsoIa.Status;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.MotivoTermino;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.Resultado;
import espm.qsoftaigovernance.gatewayia.domain.RespostaIa.UsoTokens;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class MetadadoUsoIaPersistenceTests {

    private static final String TENANT = "META-C01";
    private static final String USUARIO = "META-E01";
    private static final String PROMPT_SIGILOSO = "PROMPT-INTEGRAL-NAO-PERSISTIR-7f71";
    private static final String PROMPT_ERRO_SIGILOSO = "PROMPT ERRO INTEGRAL NAO PERSISTIR 4e91";
    private static final String RESPOSTA_SIGILOSA = "RESPOSTA-INTEGRAL-NAO-PERSISTIR-4b20";
    private static final Instant AGORA = Instant.parse("2026-09-13T14:00:00Z");

    @Autowired
    private MetadadoUsoIaRepository metadados;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepararIdentidade() {
        jdbcTemplate.update("""
                INSERT INTO companies (
                    company_id, company_name, industry, company_size, employee_count
                ) VALUES (?, 'Empresa Metadados', 'Tecnologia', 'Pequena', 1)
                """, TENANT);
        jdbcTemplate.update("""
                INSERT INTO departments (
                    department_id, company_id, department_name, department_name_normalized
                ) VALUES ('META-D01', ?, 'Engenharia', 'engenharia')
                """, TENANT);
        jdbcTemplate.update("""
                INSERT INTO employees (
                    employee_id, company_id, department_id, job_role_id, seniority,
                    hire_date, cost_center, active
                ) VALUES (?, ?, 'META-D01', ?, 'Pleno', DATE '2026-01-01', 'CC-META', TRUE)
                """, USUARIO, TENANT, paraEmpresa(jdbcTemplate, TENANT));
        jdbcTemplate.update("""
                INSERT INTO auth_users (
                    user_id, company_id, email_normalized, password_hash, active, access_role
                ) VALUES (?, ?, 'metadata@example.com', 'hash-controlado', TRUE, 'COLLABORATOR')
                """, USUARIO, TENANT);
    }

    @Test
    void registraChamadaValidaBloqueadaEComErroSemEstimarCamposAusentes(CapturedOutput output) {
        var servico = novoServico();

        servico.gerar(
                new ContextoUsoIa(TENANT, USUARIO, CategoriaRisco.BAIXO),
                new SolicitacaoIa(null, PROMPT_SIGILOSO, 100)
        );
        servico.registrarBloqueio(
                new ContextoUsoIa(TENANT, USUARIO, CategoriaRisco.ALTO),
                "openai",
                "gpt-4o-mini"
        );
        assertThatThrownBy(() -> servico.gerar(
                new ContextoUsoIa(TENANT, USUARIO, null),
                new SolicitacaoIa(null, PROMPT_ERRO_SIGILOSO, 100)
        )).isInstanceOf(FalhaProvedorIaException.class);

        var concluida = registroPorStatus("CONCLUIDA");
        assertThat(concluida)
                .containsEntry("company_id", TENANT)
                .containsEntry("user_id", USUARIO)
                .containsEntry("provider", "openai")
                .containsEntry("model", "gpt-4o-mini")
                .containsEntry("input_tokens", 12L)
                .containsEntry("output_tokens", 8L)
                .containsEntry("risk_category", "BAIXO")
                .containsEntry("external_request_id", "resp_controlada");
        assertThat((BigDecimal) concluida.get("cost_usd")).isEqualByComparingTo("0.00042000");
        assertThat((BigDecimal) concluida.get("latency_ms")).isEqualByComparingTo("42.000");
        assertThat(concluida.get("occurred_at")).isNotNull();

        var bloqueada = registroPorStatus("BLOQUEADA");
        assertThat(bloqueada)
                .containsEntry("company_id", TENANT)
                .containsEntry("user_id", USUARIO)
                .containsEntry("provider", "openai")
                .containsEntry("model", "gpt-4o-mini")
                .containsEntry("risk_category", "ALTO");
        assertThat(bloqueada.get("input_tokens")).isNull();
        assertThat(bloqueada.get("output_tokens")).isNull();
        assertThat(bloqueada.get("cost_usd")).isNull();
        assertThat(bloqueada.get("latency_ms")).isNull();

        var erro = registroPorStatus("ERRO");
        assertThat(erro)
                .containsEntry("company_id", TENANT)
                .containsEntry("user_id", USUARIO)
                .containsEntry("provider", "openai")
                .containsEntry("model", "gpt-4o-mini")
                .containsEntry("error_type", "LIMITE")
                .containsEntry("error_code", "rate_limit_exceeded")
                .containsEntry("external_request_id", "req_erro_controlado");
        assertThat(erro.get("input_tokens")).isNull();
        assertThat(erro.get("cost_usd")).isNull();
        assertThat((BigDecimal) erro.get("latency_ms")).isGreaterThanOrEqualTo(BigDecimal.ZERO);

        var registrosPersistidos = jdbcTemplate.queryForList("SELECT * FROM ai_gateway_usage_metadata");
        assertThat(registrosPersistidos).hasSize(3);
        assertThat(registrosPersistidos.toString())
                .doesNotContain(PROMPT_SIGILOSO)
                .doesNotContain(PROMPT_ERRO_SIGILOSO)
                .doesNotContain(RESPOSTA_SIGILOSA);
        assertThat(output.getAll())
                .doesNotContain(PROMPT_SIGILOSO)
                .doesNotContain(PROMPT_ERRO_SIGILOSO)
                .doesNotContain(RESPOSTA_SIGILOSA);
    }

    @Test
    void mantemCustoAusenteQuandoOProvedorNaoInforma() {
        novoServico().gerar(
                new ContextoUsoIa(TENANT, USUARIO, null),
                new SolicitacaoIa(null, "SEM-CUSTO", 100)
        );

        assertThat(registroPorStatus("CONCLUIDA").get("cost_usd")).isNull();
    }

    @Test
    void persisteChamadaConcluidaComTokensIndisponiveis() {
        novoServico().gerar(
                new ContextoUsoIa(TENANT, USUARIO, null),
                new SolicitacaoIa(null, "SEM-TOKENS", 100)
        );

        var registro = registroPorStatus("CONCLUIDA");
        assertThat(registro.get("input_tokens")).isNull();
        assertThat(registro.get("output_tokens")).isNull();
        assertThat(registro.get("latency_ms")).isNotNull();
    }

    @Test
    void persisteSomenteOContadorDeTokensDisponivel() {
        novoServico().gerar(
                new ContextoUsoIa(TENANT, USUARIO, null),
                new SolicitacaoIa(null, "SOMENTE-TOKENS-ENTRADA", 100)
        );

        var registro = registroPorStatus("CONCLUIDA");
        assertThat(registro).containsEntry("input_tokens", 12L);
        assertThat(registro.get("output_tokens")).isNull();
    }

    @Test
    void descartaIdentificadoresExternosQueNaoSaoMetadadosSeguros() {
        var metadado = new MetadadoUsoIa(
                UUID.randomUUID(),
                AGORA,
                TENANT,
                USUARIO,
                "openai",
                "gpt-4o-mini",
                null,
                null,
                null,
                BigDecimal.ZERO,
                Status.ERRO,
                "LIMITE",
                "mensagem externa possivelmente sensível",
                null,
                "identificador externo possivelmente sensível"
        );

        assertThat(metadado.codigoErro()).isNull();
        assertThat(metadado.requisicaoExternaId()).isNull();
    }

    @Test
    void esquemaPersistenteNaoPossuiCamposDeConteudo() {
        var colunas = jdbcTemplate.queryForList("""
                SELECT column_name
                  FROM information_schema.columns
                 WHERE table_name = 'ai_gateway_usage_metadata'
                """, String.class);

        assertThat(colunas).doesNotContain(
                "prompt", "response", "content", "request_body", "response_body"
        );
    }

    private GerarRespostaIaService novoServico() {
        return new GerarRespostaIaService(
                new ProvedorControlado(),
                metadados,
                Clock.fixed(AGORA, ZoneOffset.UTC),
                (empresa, ferramenta, modeloId, provedor, modelo) -> { },
                (contexto, solicitacao) -> { }, (contexto, solicitacao) -> { },
                new espm.qsoftaigovernance.governanca.application.MetricasOperacionais(
                        new io.micrometer.core.instrument.simple.SimpleMeterRegistry())
        );
    }

    private Map<String, Object> registroPorStatus(String status) {
        return jdbcTemplate.queryForMap(
                "SELECT * FROM ai_gateway_usage_metadata WHERE status = ?",
                status
        );
    }

    private static final class ProvedorControlado implements ProvedorIa {

        @Override
        public Identificacao identificar(SolicitacaoIa solicitacao) {
            return new Identificacao("openai", "gpt-4o-mini");
        }

        @Override
        public RespostaIa gerar(SolicitacaoIa solicitacao) {
            if (PROMPT_ERRO_SIGILOSO.equals(solicitacao.entrada())) {
                throw new FalhaProvedorIaException(
                        FalhaProvedorIaException.Tipo.LIMITE,
                        true,
                        "rate_limit_exceeded",
                        "req_erro_controlado",
                        null
                );
            }
            UsoTokens usoTokens;
            if ("SEM-TOKENS".equals(solicitacao.entrada())) {
                usoTokens = null;
            } else if ("SOMENTE-TOKENS-ENTRADA".equals(solicitacao.entrada())) {
                usoTokens = new UsoTokens(12L, null, null);
            } else {
                usoTokens = new UsoTokens(12L, 8L, 20L);
            }
            return new RespostaIa(
                    "openai",
                    "resp_controlada",
                    "gpt-4o-mini",
                    Resultado.CONCLUIDA,
                    RESPOSTA_SIGILOSA,
                    MotivoTermino.NAO_APLICAVEL,
                    usoTokens,
                    "SEM-CUSTO".equals(solicitacao.entrada()) ? null : new BigDecimal("0.00042000"),
                    Duration.ofMillis(42)
            );
        }
    }
}
