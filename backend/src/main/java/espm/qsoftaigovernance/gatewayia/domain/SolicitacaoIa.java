package espm.qsoftaigovernance.gatewayia.domain;

/** Entrada independente do formato de qualquer provedor de IA. */
public record SolicitacaoIa(
        String ferramentaId,
        String modeloId,
        String modelo,
        String entrada,
        int maximoTokensSaida
) {

    public SolicitacaoIa(String modelo, String entrada, int maximoTokensSaida) {
        this(null, null, modelo, entrada, maximoTokensSaida);
    }

    public SolicitacaoIa {
        ferramentaId = identificadorOpcional(ferramentaId);
        modeloId = identificadorOpcional(modeloId);
        modelo = modelo == null || modelo.isBlank() ? null : modelo.strip();
        if (entrada == null || entrada.isBlank()) {
            throw new IllegalArgumentException("A entrada da solicitação de IA é obrigatória");
        }
        if (maximoTokensSaida <= 0) {
            throw new IllegalArgumentException("O máximo de tokens de saída deve ser positivo");
        }
    }

    private static String identificadorOpcional(String valor) {
        if (valor == null || valor.isBlank()) return null;
        var normalizado = valor.strip();
        if (normalizado.length() > 64 || normalizado.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("O identificador do catálogo é inválido");
        }
        return normalizado;
    }
}
