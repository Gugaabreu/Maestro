package espm.qsoftaigovernance.metricas.application;

public interface RankingMetricasUseCase {
    PesosRanking consultarPesos(String empresaId);

    PesosRanking salvarPesos(String empresaId, PesosRanking pesos);

    ResultadoRanking consultarRanking(String empresaId, ConsultaRanking consulta);

    boolean colaboradorEstaNoTop(String empresaId, String funcionarioId, ConsultaRanking consulta);
}
