package espm.qsoftaigovernance.metricas.application;

/** Pesos Likert fixos do MVP 1 para MET-03, MET-04 e MET-09. */
public record PesosRanking(int met03, int met04, int met09, boolean configurado) {
    public static final PesosRanking PADRAO = new PesosRanking(3, 3, 3, false);

    public PesosRanking {
        validar(met03);
        validar(met04);
        validar(met09);
    }

    public PesosRanking configurados() {
        return new PesosRanking(met03, met04, met09, true);
    }

    private static void validar(int peso) {
        if (peso < 1 || peso > 5) {
            throw new RankingInvalidoException("Os pesos do ranking devem estar entre 1 e 5.");
        }
    }
}
