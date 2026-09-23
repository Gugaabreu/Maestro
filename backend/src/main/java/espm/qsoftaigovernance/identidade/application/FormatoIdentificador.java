package espm.qsoftaigovernance.identidade.application;

/** Regras sintáticas compartilhadas para identificadores recebidos pelas APIs. */
public final class FormatoIdentificador {

    private FormatoIdentificador() {
    }

    public static boolean valido(String valor, int tamanhoMaximo) {
        if (valor == null || valor.isBlank() || valor.length() > tamanhoMaximo) {
            return false;
        }
        for (var indice = 0; indice < valor.length(); indice++) {
            var atual = valor.charAt(indice);
            if (atual == '\0' || Character.isLowSurrogate(atual)) {
                return false;
            }
            if (Character.isHighSurrogate(atual)) {
                if (indice + 1 >= valor.length() || !Character.isLowSurrogate(valor.charAt(indice + 1))) {
                    return false;
                }
                indice++;
            }
        }
        return true;
    }
}
