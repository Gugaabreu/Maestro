package espm.qsoftaigovernance.aprendizado.application.spi;

import java.util.List;

/** Porta para adaptar um material curado a um perfil genérico. */
public interface GeradorLicao {

    Resultado gerar(String codigoTecnica, String perfil, LicaoMestra mestra);

    record LicaoMestra(
            String teoria,
            String conceito,
            String pratica,
            String desafio,
            List<String> marcadoresObrigatorios,
            List<String> termosChave
    ) {}

    record Resultado(
            String teoria,
            String conceito,
            String pratica,
            String desafio,
            String modelo,
            String traceId
    ) {}

    enum Motivo { RESPOSTA_INVALIDA, INDISPONIVEL }

    final class Falha extends RuntimeException {

        private final Motivo motivo;

        public Falha(Motivo motivo) {
            super(motivo.name());
            this.motivo = motivo;
        }

        public Motivo motivo() {
            return motivo;
        }
    }
}
