package espm.qsoftaigovernance.aprendizado.application.spi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface CatalogoEficaciaRepository {
    List<Observacao> consultar(String empresaId, String departamentoId, LocalDate inicio, LocalDate fim);

    record Observacao(UUID licaoId, String codigo, String titulo, String versao, String papel, String origem,
                      boolean demonstracao, boolean oferecida, boolean iniciada, boolean concluida,
                      Integer utilidade, int tentativas, int aprovadas,
                      BigDecimal sucessoAntes, BigDecimal sucessoDepois,
                      BigDecimal tokensAntes, BigDecimal tokensDepois) { }
}
