package espm.qsoftaigovernance.metricas.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Resposta segura e pronta para consumo do ranking ponderado do MVP 1. */
public record ResultadoRanking(
        String formulaVersion,
        LocalDateTime inicioInclusivo,
        LocalDateTime fimExclusivo,
        PesosRanking pesos,
        int quantidadePosicoes,
        List<Colaborador> colaboradores
) {
    public ResultadoRanking {
        colaboradores = List.copyOf(colaboradores);
    }

    public record Colaborador(
            String funcionarioId,
            String nome,
            Integer posicao,
            boolean dentroDoTop,
            BigDecimal pontuacaoFinal,
            EstadoDados estadoDados,
            List<String> metricasInconclusivas
    ) {
        public Colaborador {
            metricasInconclusivas = List.copyOf(metricasInconclusivas);
        }
    }

    public enum EstadoDados { ELEGIVEL, INELEGIVEL_DADOS_INSUFICIENTES }
}
