package espm.qsoftaigovernance.identidade.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@ConfigurationProperties("auth.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        Duration accessTokenTtl,
        Duration refreshTokenTtl
) {

    public JwtProperties {
        validarSecret(secret);
        validarIssuer(issuer);
        validarDuracao(accessTokenTtl, "A expiração do access token deve ser positiva");
        validarDuracao(refreshTokenTtl, "A expiração do refresh token deve ser positiva");
    }

    private static void validarSecret(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("AUTH_JWT_SECRET deve possuir ao menos 32 bytes");
        }
    }

    private static void validarIssuer(String issuer) {
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("O emissor JWT é obrigatório");
        }
    }

    private static void validarDuracao(Duration duracao, String mensagem) {
        if (duracao == null || duracao.isNegative() || duracao.isZero()) {
            throw new IllegalArgumentException(mensagem);
        }
    }
}
