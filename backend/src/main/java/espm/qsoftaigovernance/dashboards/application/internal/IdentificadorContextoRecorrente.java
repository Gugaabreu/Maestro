package espm.qsoftaigovernance.dashboards.application.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Optional;

@Component
class IdentificadorContextoRecorrente {

    private static final String ALGORITMO = "HmacSHA256";
    private final SecretKeySpec chave;

    IdentificadorContextoRecorrente(@Value("${OPORTUNIDADES_RECORRENCIA_HMAC_KEY:}") String configuracao) {
        chave = configuracao.matches("[0-9a-fA-F]{64}")
                ? new SecretKeySpec(HexFormat.of().parseHex(configuracao), ALGORITMO)
                : null;
    }

    Optional<Mac> iniciar() {
        if (chave == null) {
            return Optional.empty();
        }
        try {
            var mac = Mac.getInstance(ALGORITMO);
            mac.init(chave);
            return Optional.of(mac);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Falha na identificação de contextos recorrentes.", exception);
        }
    }

    String identificar(Mac mac, String versao, String empresaId, String projetoId, String aplicacao) {
        for (var campo : new String[]{versao, empresaId, projetoId, aplicacao}) {
            var bytes = campo.getBytes(StandardCharsets.UTF_8);
            mac.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
            mac.update(bytes);
        }
        return HexFormat.of().formatHex(mac.doFinal());
    }
}
