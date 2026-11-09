package espm.qsoftaigovernance.metricas.application.spi;

import java.time.LocalDateTime;

public interface TokensForaPoliticaRepository {

    Resumo mensal(String empresaId, LocalDateTime inicio, LocalDateTime fim,
                  String departamentoId, String ferramentaId);

    record Resumo(long chamadas, long chamadasCobertas, long chamadasFora,
                  long tokensFora, long chamadasForaSemTokens) { }
}
