package espm.qsoftaigovernance.gatewayia;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Sui386BancoIsoladoTests {

    private static final String URL_LOCAL = "jdbc:postgresql://127.0.0.1:5433/maestro_sui386";
    private final Sui386OpenAiDemonstracaoIT.BancoIsolado inicializador =
            new Sui386OpenAiDemonstracaoIT.BancoIsolado();

    @Test
    void aceitaPostgreSqlLocalNoBancoDaDemonstracao() {
        validar(new MockEnvironment().withProperty("spring.datasource.url", URL_LOCAL));
    }

    @Test
    void recusaOutraBaseOuServidorAntesDaInicializacao() {
        for (var url : new String[]{
                "jdbc:postgresql://127.0.0.1:5433/qsoft_ai_governance",
                "jdbc:postgresql://banco.example:5433/maestro_sui386"
        }) {
            assertThatThrownBy(() -> validar(new MockEnvironment().withProperty("spring.datasource.url", url)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("PostgreSQL local");
        }
    }

    @Test
    void recusaConfiguracaoQueRedirecionaHikariOuFlywayParaOutroBanco() {
        for (var propriedade : new String[]{"spring.datasource.hikari.jdbc-url", "spring.flyway.url"}) {
            var ambiente = new MockEnvironment().withProperty("spring.datasource.url", URL_LOCAL)
                    .withProperty(propriedade, "jdbc:postgresql://banco.example/maestro_sui386");
            assertThatThrownBy(() -> validar(ambiente))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("PostgreSQL local");
        }
    }

    private void validar(MockEnvironment ambiente) {
        try (var contexto = new GenericApplicationContext()) {
            contexto.setEnvironment(ambiente);
            inicializador.initialize(contexto);
        }
    }
}
