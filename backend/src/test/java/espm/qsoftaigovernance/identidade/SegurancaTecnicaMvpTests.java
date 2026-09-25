package espm.qsoftaigovernance.identidade;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_sui340_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "server.address=127.0.0.1",
        "auth.bootstrap-admin.email=admin.sui340@example.com",
        "auth.bootstrap-admin.password=Senha-SUI340-nao-persistir"
})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class SegurancaTecnicaMvpTests {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final String EMAIL = "admin.sui340@example.com";
    private static final String SENHA = "Senha-SUI340-nao-persistir";
    private static final String TOKEN_SENTINELA = "eyJ-token-completo-proibido-SUI340";
    private static final String CHAVE_SENTINELA = "sk-chave-proibida-SUI340";
    private static final String PROMPT_SENTINELA = "prompt-integral-proibido-SUI340";
    private static final String RESPOSTA_SENTINELA = "resposta-integral-proibida-SUI340";

    @Value("${local.server.port}")
    private int porta;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JsonMapper json;

    @Test
    void senhaPersistidaUsaBcryptENaoPodeSerRecuperadaEmTextoClaro() {
        var hash = jdbc.queryForObject(
                "SELECT password_hash FROM auth_users WHERE email_normalized = ?",
                String.class, EMAIL
        );

        assertThat(hash)
                .isNotBlank()
                .startsWith("$2")
                .doesNotContain(SENHA);
        assertThat(passwordEncoder.matches(SENHA, hash)).isTrue();
        assertThat(passwordEncoder.matches("senha-incorreta", hash)).isFalse();
    }

    @Test
    void falhaDeAutenticacaoNaoVazaSegredosEmLogAuditoriaOuResposta(CapturedOutput output) throws Exception {
        var payloadMalformado = json.createObjectNode()
                .put("email", EMAIL)
                .put("password", SENHA + "-incorreta")
                .put("token", TOKEN_SENTINELA)
                .put("apiKey", CHAVE_SENTINELA)
                .put("prompt", PROMPT_SENTINELA)
                .put("response", RESPOSTA_SENTINELA);

        var rejeicaoEstrutural = post("/api/login", payloadMalformado);
        var falhaAutenticacao = post("/api/login", json.createObjectNode()
                .put("email", EMAIL)
                .put("password", SENHA + "-incorreta"));

        assertThat(rejeicaoEstrutural.statusCode()).isEqualTo(400);
        assertThat(falhaAutenticacao.statusCode()).isEqualTo(401);
        assertThat(rejeicaoEstrutural.body() + falhaAutenticacao.body())
                .doesNotContain(SENHA, TOKEN_SENTINELA, CHAVE_SENTINELA, PROMPT_SENTINELA, RESPOSTA_SENTINELA)
                .doesNotContain("java.lang.", "stackTrace");
        assertThat(output.getAll())
                .doesNotContain(SENHA, TOKEN_SENTINELA, CHAVE_SENTINELA, PROMPT_SENTINELA, RESPOSTA_SENTINELA);

        var eventos = jdbc.queryForList("""
                SELECT user_id, company_id, email_normalized, event_type, result, origin
                FROM authentication_login_events
                WHERE email_normalized = ?
                """, EMAIL);
        assertThat(eventos).isNotEmpty();
        assertThat(eventos.toString())
                .doesNotContain(SENHA, TOKEN_SENTINELA, CHAVE_SENTINELA, PROMPT_SENTINELA, RESPOSTA_SENTINELA);
    }

    @Test
    void estruturasDeAuditoriaNaoPossuemCamposParaConteudoSensivelIntegral() {
        var tabelasAuditadas = Set.of(
                "authentication_login_events",
                "ai_gateway_usage_metadata",
                "ai_governance_alerts",
                "import_attempt_history"
        );
        var camposProibidosExatos = Set.of(
                "password", "password_hash", "access_token", "refresh_token",
                "api_key", "prompt", "response", "request_body", "response_body",
                "authorization", "authorization_header", "client_secret"
        );

        var colunas = jdbc.queryForList("""
                SELECT LOWER(table_name) || '.' || LOWER(column_name) AS identifier
                FROM information_schema.columns
                """, String.class);
        var tabelasEncontradas = colunas.stream()
                .map(coluna -> coluna.substring(0, coluna.indexOf('.')))
                .collect(Collectors.toSet());
        assertThat(tabelasEncontradas).containsAll(tabelasAuditadas);

        assertThat(colunas)
                .filteredOn(coluna -> tabelasAuditadas.stream().anyMatch(
                        tabela -> coluna.startsWith(tabela + ".")
                ))
                .noneMatch(coluna -> campoSensivel(coluna.substring(coluna.indexOf('.') + 1),
                        camposProibidosExatos));
    }

    private boolean campoSensivel(String coluna, Set<String> camposProibidosExatos) {
        return camposProibidosExatos.contains(coluna)
                || coluna.contains("password")
                || coluna.contains("api_key")
                || coluna.contains("authorization")
                || coluna.contains("secret")
                || coluna.startsWith("raw_prompt")
                || coluna.startsWith("prompt_")
                || coluna.startsWith("full_response")
                || coluna.startsWith("response_body")
                || coluna.startsWith("response_content");
    }

    private HttpResponse<String> post(String caminho, JsonNode payload) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
