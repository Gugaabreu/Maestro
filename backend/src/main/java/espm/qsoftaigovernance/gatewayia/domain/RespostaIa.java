package espm.qsoftaigovernance.gatewayia.domain;

import java.math.BigDecimal;
import java.time.Duration;

/** Saída normalizada do gateway, sem expor objetos específicos do provedor. */
public record RespostaIa(
        String provedor,
        String requisicaoId,
        String modelo,
        Resultado resultado,
        String texto,
        MotivoTermino motivoTermino,
        UsoTokens usoTokens,
        BigDecimal custoUsd,
        Duration latencia
) {

    public RespostaIa {
        exigirTexto(provedor, "O provedor é obrigatório");
        exigirTexto(requisicaoId, "O identificador da requisição é obrigatório");
        exigirTexto(modelo, "O modelo é obrigatório");
        validarResultado(resultado, motivoTermino, texto);
        validarLatencia(latencia);
        validarCusto(custoUsd);
    }

    private static void validarResultado(Resultado resultado, MotivoTermino motivoTermino, String texto) {
        if (resultado == null || motivoTermino == null) {
            throw new IllegalArgumentException("O resultado e o motivo de término são obrigatórios");
        }
        if (resultado == Resultado.CONCLUIDA) {
            validarConcluida(texto, motivoTermino);
        } else if (resultado == Resultado.RECUSADA) {
            validarRecusada(texto, motivoTermino);
        } else if (motivoTermino == MotivoTermino.NAO_APLICAVEL) {
            throw new IllegalArgumentException("A resposta incompleta deve indicar o motivo de término");
        }
    }

    private static void validarConcluida(String texto, MotivoTermino motivoTermino) {
        exigirTexto(texto, "O texto da resposta concluída é obrigatório");
        if (motivoTermino != MotivoTermino.NAO_APLICAVEL) {
            throw new IllegalArgumentException("A resposta concluída não pode possuir motivo de interrupção");
        }
    }

    private static void validarRecusada(String texto, MotivoTermino motivoTermino) {
        if (motivoTermino != MotivoTermino.RECUSA_DO_PROVEDOR || texto != null) {
            throw new IllegalArgumentException("A resposta recusada deve indicar a recusa sem expor texto externo");
        }
    }

    private static void validarLatencia(Duration latencia) {
        if (latencia == null || latencia.isNegative()) {
            throw new IllegalArgumentException("A latência não pode ser nula ou negativa");
        }
    }

    private static void validarCusto(BigDecimal custoUsd) {
        if (custoUsd == null) return;
        var custoNormalizado = custoUsd.stripTrailingZeros();
        var digitosInteiros = custoNormalizado.precision() - custoNormalizado.scale();
        if (custoUsd.signum() < 0 || custoNormalizado.scale() > 8 || digitosInteiros > 11) {
            throw new IllegalArgumentException("O custo em USD é inválido");
        }
    }

    private static void exigirTexto(String valor, String mensagem) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException(mensagem);
        }
    }

    public enum Resultado {
        CONCLUIDA,
        RECUSADA,
        INCOMPLETA
    }

    public enum MotivoTermino {
        NAO_APLICAVEL,
        RECUSA_DO_PROVEDOR,
        LIMITE_TOKENS_SAIDA,
        FILTRO_DE_CONTEUDO,
        OUTRO
    }

    /** Contadores no contrato interno do gateway. */
    public record UsoTokens(Long entrada, Long saida, Long total) {

        public UsoTokens {
            validarNaoNegativos(entrada, saida, total);
            validarTotal(entrada, saida, total);
        }

        private static void validarNaoNegativos(Long entrada, Long saida, Long total) {
            if (negativo(entrada) || negativo(saida) || negativo(total)) {
                throw new IllegalArgumentException("Os contadores de tokens não podem ser negativos");
            }
        }

        private static boolean negativo(Long valor) {
            return valor != null && valor < 0;
        }

        private static void validarTotal(Long entrada, Long saida, Long total) {
            if (total == null) return;
            if (entrada != null && total < entrada) {
                throw new IllegalArgumentException("O total de tokens não pode ser menor que a entrada");
            }
            if (saida != null && total < saida) {
                throw new IllegalArgumentException("O total de tokens não pode ser menor que a saída");
            }
            if (entrada != null && saida != null && total < entrada + saida) {
                throw new IllegalArgumentException("O total de tokens não pode ser menor que entrada e saída");
            }
        }
    }
}
