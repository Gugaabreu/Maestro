package espm.qsoftaigovernance.gatewayia.application;

public class PoliticaVioladaException extends RuntimeException {
    private final String politicaId;
    private final String categoria;

    public PoliticaVioladaException(String politicaId, String categoria, String regra) {
        super(regra);
        this.politicaId = politicaId;
        this.categoria = categoria;
    }

    public String politicaId() { return politicaId; }
    public String categoria() { return categoria; }
}
