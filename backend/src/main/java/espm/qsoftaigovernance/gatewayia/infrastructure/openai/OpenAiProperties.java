package espm.qsoftaigovernance.gatewayia.infrastructure.openai;

import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/** Configuração externa do primeiro provedor real do gateway. */
@ConfigurationProperties("gateway.ia.openai")
public record OpenAiProperties(
        URI baseUrl,
        String apiKey,
        String modelo,
        Duration timeout,
        int maximoCaracteresEntrada,
        int maximoTokensSaida,
        int maximoTentativas,
        Duration backoffInicial,
        int limiarFalhasCircuito,
        Duration duracaoCircuitoAberto
) {

    public OpenAiProperties {
        validarBaseUrl(baseUrl);
        apiKey = apiKey == null ? "" : apiKey.strip();
        modelo = SolicitacaoIa.normalizarModeloObrigatorio(modelo);
        validarTimeout(timeout);
        validarLimites(maximoCaracteresEntrada, maximoTokensSaida);
        validarRetentativas(maximoTentativas, backoffInicial);
        validarCircuito(limiarFalhasCircuito, duracaoCircuitoAberto);
    }

    private static void validarTimeout(Duration timeout) {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("O timeout da OpenAI deve ser positivo");
        }
    }

    private static void validarLimites(int maximoCaracteresEntrada, int maximoTokensSaida) {
        if (maximoCaracteresEntrada <= 0 || maximoTokensSaida <= 0) {
            throw new IllegalArgumentException("Os limites de entrada e saída da OpenAI devem ser positivos");
        }
    }

    private static void validarRetentativas(int maximoTentativas, Duration backoffInicial) {
        if (maximoTentativas < 1 || maximoTentativas > 10) {
            throw new IllegalArgumentException("O máximo de tentativas da OpenAI deve estar entre 1 e 10");
        }
        if (backoffInicial == null || backoffInicial.isZero() || backoffInicial.isNegative()) {
            throw new IllegalArgumentException("O backoff inicial da OpenAI deve ser positivo");
        }
    }

    private static void validarCircuito(int limiarFalhasCircuito, Duration duracaoCircuitoAberto) {
        if (limiarFalhasCircuito < 1) {
            throw new IllegalArgumentException("O limiar de falhas do circuito da OpenAI deve ser positivo");
        }
        if (duracaoCircuitoAberto == null || duracaoCircuitoAberto.isZero() || duracaoCircuitoAberto.isNegative()) {
            throw new IllegalArgumentException("A duração do circuito aberto da OpenAI deve ser positiva");
        }
    }

    URI responsesEndpoint() {
        var base = baseUrl.toString().replaceFirst("/+$", "");
        return URI.create(base + "/responses");
    }

    boolean possuiCredencial() {
        return !apiKey.isBlank();
    }

    @Override
    public String toString() {
        return "OpenAiProperties[baseUrl=" + baseUrl
                + ", apiKey=<redacted>, modelo=" + modelo
                + ", timeout=" + timeout
                + ", maximoCaracteresEntrada=" + maximoCaracteresEntrada
                + ", maximoTokensSaida=" + maximoTokensSaida
                + ", maximoTentativas=" + maximoTentativas
                + ", backoffInicial=" + backoffInicial
                + ", limiarFalhasCircuito=" + limiarFalhasCircuito
                + ", duracaoCircuitoAberto=" + duracaoCircuitoAberto + "]";
    }

    private static void validarBaseUrl(URI baseUrl) {
        if (!estruturaUrlValida(baseUrl)) {
            throw new IllegalArgumentException("A URL base da OpenAI é inválida");
        }

        if (!protocoloPermitido(baseUrl)) {
            throw new IllegalArgumentException("A URL base da OpenAI deve usar HTTPS");
        }
    }

    private static boolean estruturaUrlValida(URI baseUrl) {
        return baseUrl != null
                && baseUrl.isAbsolute()
                && baseUrl.getHost() != null
                && baseUrl.getRawQuery() == null
                && baseUrl.getRawFragment() == null
                && baseUrl.getUserInfo() == null;
    }

    private static boolean protocoloPermitido(URI baseUrl) {
        return "https".equalsIgnoreCase(baseUrl.getScheme()) || loopbackHttp(baseUrl);
    }

    private static boolean loopbackHttp(URI baseUrl) {
        return "http".equalsIgnoreCase(baseUrl.getScheme())
                && ("127.0.0.1".equals(baseUrl.getHost())
                || "localhost".equalsIgnoreCase(baseUrl.getHost()));
    }
}
