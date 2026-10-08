package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class OpenAiPropertiesTests {
    private OpenAiProperties config(URI url, String key, Duration timeout, int entrada, int saida,
                                    int tentativas, Duration backoff, int limiar, Duration aberto) {
        return new OpenAiProperties(url, key, " modelo-teste ", timeout, entrada, saida, tentativas, backoff, limiar, aberto);
    }
    private OpenAiProperties config(URI url, String key) {
        return config(url, key, Duration.ofSeconds(1), 10, 10, 1, Duration.ofMillis(1), 1, Duration.ofSeconds(1));
    }
    static Stream<URI> urlsInvalidas() {
        return Stream.of(null, URI.create("/v1"), URI.create("https:/v1"), URI.create("https://example.com?x=1"),
                URI.create("https://example.com#x"), URI.create("https://user@example.com"),
                URI.create("http://example.com"), URI.create("ftp://localhost"));
    }
    @ParameterizedTest @MethodSource("urlsInvalidas")
    void rejeitaUrlsInsegurasOuAmbiguas(URI url) {
        assertThatThrownBy(() -> config(url, "secret")).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(strings={"https://example.com/v1/", "http://localhost/v1/", "http://127.0.0.1/v1/"})
    void montaEndpointENaoExpoeCredencial(String url) {
        var p = config(URI.create(url), " secret ");
        assertThat(p.responsesEndpoint().toString()).isEqualTo(url + "responses");
        assertThat(p.possuiCredencial()).isTrue();
        assertThat(p.apiKey()).isEqualTo("secret");
        assertThat(p.modelo()).isEqualTo("modelo-teste");
        assertThat(p.toString()).contains("<redacted>").doesNotContain("secret");
    }
    @Test void chaveAusenteNaoImpedeInicializacaoMasSinalizaIndisponibilidade() {
        assertThat(config(URI.create("https://example.com"), null).possuiCredencial()).isFalse();
        assertThat(config(URI.create("https://example.com"), "  ").possuiCredencial()).isFalse();
    }
    static Stream<Duration> duracoesInvalidas() { return Stream.of(null, Duration.ZERO, Duration.ofMillis(-1)); }
    @ParameterizedTest @MethodSource("duracoesInvalidas")
    void rejeitaDuracoesInvalidas(Duration d) {
        var u = URI.create("https://example.com"); var ok = Duration.ofSeconds(1);
        assertThatThrownBy(() -> config(u,"",d,1,1,1,ok,1,ok)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config(u,"",ok,1,1,1,d,1,ok)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config(u,"",ok,1,1,1,ok,1,d)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(ints={0,-1})
    void rejeitaLimitesNaoPositivos(int n) {
        var u=URI.create("https://example.com"); var d=Duration.ofSeconds(1);
        assertThatThrownBy(() -> config(u,"",d,n,1,1,d,1,d)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config(u,"",d,1,n,1,d,1,d)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config(u,"",d,1,1,1,d,n,d)).isInstanceOf(IllegalArgumentException.class);
    }
    @ParameterizedTest @ValueSource(ints={0,11})
    void rejeitaTentativasForaDoIntervalo(int n) {
        var d=Duration.ofSeconds(1);
        assertThatThrownBy(() -> config(URI.create("https://example.com"),"",d,1,1,n,d,1,d)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void aceitaLimiteSuperiorDeTentativas() {
        var d=Duration.ofSeconds(1);
        assertThat(config(URI.create("https://example.com"),"",d,1,1,10,d,1,d).maximoTentativas()).isEqualTo(10);
    }
}
