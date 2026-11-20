package espm.qsoftaigovernance.aprendizado.application;

public final class AprendizadoException extends RuntimeException {
    public enum Tipo { INVALIDO, NAO_ENCONTRADO, SUBMISSAO_NAO_PERMITIDA }

    private final Tipo tipo;

    public AprendizadoException(Tipo tipo) {
        super(tipo.name());
        this.tipo = tipo;
    }

    public Tipo tipo() {
        return tipo;
    }
}
