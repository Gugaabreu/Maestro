package espm.qsoftaigovernance.metricas.application.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface DetalhesUsoGerenteRepository {

    List<HoraUso> consultarPorHora(String empresaId, String departamentoId, LocalDateTime inicio, LocalDateTime fim);

    List<UsoModelo> consultarModelos(String empresaId, String departamentoId, LocalDateTime inicio, LocalDateTime fim);

    List<MesChamadas> consultarChamadasMensais(String empresaId, String departamentoId,
                                               LocalDateTime inicio, LocalDateTime fim);

    record HoraUso(LocalDate dia, int hora, Long tokens, long registrosSemTokens) {}

    record UsoModelo(String ferramentaId, String ferramentaNome, String modeloId, String modeloNome, long chamadas) {}

    record MesChamadas(String mes, long chamadas) {}
}
