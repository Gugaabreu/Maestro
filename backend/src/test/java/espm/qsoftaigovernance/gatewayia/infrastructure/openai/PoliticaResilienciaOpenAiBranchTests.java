package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException;
import espm.qsoftaigovernance.gatewayia.application.FalhaProvedorIaException.Tipo;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class PoliticaResilienciaOpenAiBranchTests {

    @Test
    void repeteFalhaTemporariaElegivelEAceitaSucessoPosterior() {
        var tentativas = new AtomicInteger();
        var politica = new PoliticaResilienciaOpenAi(configuracao(3, 5, Duration.ofSeconds(1)));

        var resultado = politica.executar(() -> {
            if (tentativas.incrementAndGet() == 1) {
                throw falha(Tipo.TEMPO_ESGOTADO, true);
            }
            return "ok";
        });

        assertThat(resultado).isEqualTo("ok");
        assertThat(tentativas).hasValue(2);
    }

    @Test
    void naoRepeteFalhaDefinitivaOuTipoTemporarioNaoElegivel() {
        var definitiva = new AtomicInteger();
        var tipoNaoElegivel = new AtomicInteger();
        var politica = new PoliticaResilienciaOpenAi(configuracao(3, 5, Duration.ofSeconds(1)));

        assertThatThrownBy(() -> politica.executar(() -> {
            definitiva.incrementAndGet();
            throw falha(Tipo.INDISPONIVEL, false);
        })).isInstanceOfSatisfying(FalhaProvedorIaException.class,
                erro -> assertThat(erro.tipo()).isEqualTo(Tipo.INDISPONIVEL));

        assertThatThrownBy(() -> politica.executar(() -> {
            tipoNaoElegivel.incrementAndGet();
            throw falha(Tipo.RESPOSTA_INVALIDA, true);
        })).isInstanceOfSatisfying(FalhaProvedorIaException.class,
                erro -> assertThat(erro.tipo()).isEqualTo(Tipo.RESPOSTA_INVALIDA));

        assertThat(definitiva).hasValue(1);
        assertThat(tipoNaoElegivel).hasValue(1);
    }

    @Test
    void encerraAoEsgotarTentativasESemExecutarUmaTentativaExtra() {
        var chamadas = new AtomicInteger();
        var politica = new PoliticaResilienciaOpenAi(configuracao(2, 5, Duration.ofSeconds(1)));

        assertThatThrownBy(() -> politica.executar(() -> {
            chamadas.incrementAndGet();
            throw falha(Tipo.LIMITE, true);
        })).isInstanceOf(FalhaProvedorIaException.class);

        assertThat(chamadas).hasValue(2);
    }

    @Test
    void abreCircuitoNoLimiarEBloqueiaNovaOperacao() {
        var chamadas = new AtomicInteger();
        var politica = new PoliticaResilienciaOpenAi(configuracao(3, 1, Duration.ofSeconds(30)));

        assertThatThrownBy(() -> politica.executar(() -> {
            chamadas.incrementAndGet();
            throw falha(Tipo.INDISPONIVEL, true);
        })).isInstanceOf(FalhaProvedorIaException.class);
        assertThatThrownBy(() -> politica.executar(() -> {
            chamadas.incrementAndGet();
            return "não deve executar";
        })).isInstanceOfSatisfying(FalhaProvedorIaException.class,
                erro -> assertThat(erro.tipo()).isEqualTo(Tipo.CIRCUITO_ABERTO));

        assertThat(chamadas).hasValue(1);
    }

    @Test
    void fechaCircuitoAposSondaDeRecuperacaoBemSucedida() {
        var politica = new PoliticaResilienciaOpenAi(configuracao(1, 1, Duration.ofNanos(1)));

        assertThatThrownBy(() -> politica.executar(() -> {
            throw falha(Tipo.INDISPONIVEL, true);
        })).isInstanceOf(FalhaProvedorIaException.class);

        aguardarAberturaExpirar();
        assertThat(politica.executar(() -> "recuperado")).isEqualTo("recuperado");
        assertThat(politica.executar(() -> "fechado")).isEqualTo("fechado");
    }

    @Test
    void reabreCircuitoQuandoSondaDeRecuperacaoFalha() {
        var politica = new PoliticaResilienciaOpenAi(configuracao(1, 1, Duration.ofMillis(50)));

        assertThatThrownBy(() -> politica.executar(() -> {
            throw falha(Tipo.TEMPO_ESGOTADO, true);
        })).isInstanceOf(FalhaProvedorIaException.class);

        aguardarAberturaExpirar(Duration.ofMillis(60));
        assertThatThrownBy(() -> politica.executar(() -> {
            throw falha(Tipo.TEMPO_ESGOTADO, true);
        })).isInstanceOf(FalhaProvedorIaException.class);
        assertThatThrownBy(() -> politica.executar(() -> "não deve executar"))
                .isInstanceOfSatisfying(FalhaProvedorIaException.class,
                        erro -> assertThat(erro.tipo()).isEqualTo(Tipo.CIRCUITO_ABERTO));
    }

    @Test
    void normalizaRuntimeExceptionEConverteInterrupcaoDoBackoff() {
        var politica = new PoliticaResilienciaOpenAi(configuracao(2, 5, Duration.ofSeconds(1)));

        assertThatThrownBy(() -> politica.executar(() -> {
            throw new IllegalStateException("detalhe interno");
        })).isInstanceOfSatisfying(FalhaProvedorIaException.class, erro -> {
            assertThat(erro.tipo()).isEqualTo(Tipo.INDISPONIVEL);
            assertThat(erro.getCause()).isInstanceOf(IllegalStateException.class);
        });

        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(() -> politica.executar(() -> {
                throw falha(Tipo.TEMPO_ESGOTADO, true);
            })).isInstanceOfSatisfying(FalhaProvedorIaException.class,
                    erro -> assertThat(erro.tipo()).isEqualTo(Tipo.PROCESSAMENTO_CANCELADO));
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    private static OpenAiProperties configuracao(int tentativas, int limiar, Duration circuitoAberto) {
        return new OpenAiProperties(
                URI.create("https://api.openai.test/v1"),
                "chave-teste",
                "modelo-teste",
                Duration.ofSeconds(1),
                1_000,
                100,
                tentativas,
                Duration.ofNanos(1),
                limiar,
                circuitoAberto
        );
    }

    private static FalhaProvedorIaException falha(Tipo tipo, boolean temporaria) {
        return new FalhaProvedorIaException(tipo, temporaria, null);
    }

    private static void aguardarAberturaExpirar() {
        aguardarAberturaExpirar(Duration.ofMillis(2));
    }

    private static void aguardarAberturaExpirar(Duration espera) {
        try {
            Thread.sleep(espera);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("A interrupção não era esperada neste teste", exception);
        }
    }
}
