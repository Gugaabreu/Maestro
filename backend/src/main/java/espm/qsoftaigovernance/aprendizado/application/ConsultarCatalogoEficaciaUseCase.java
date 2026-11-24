package espm.qsoftaigovernance.aprendizado.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ConsultarCatalogoEficaciaUseCase {
    Catalogo consultar(String empresaId, LocalDate inicio, LocalDate fim);

    record Catalogo(LocalDate inicio, LocalDate fim, String escopo, String escopoId,
                    int amostraMinima, String ressalvaCausalidade, List<Item> licoes) { }
    record Item(String licaoId, String codigo, String titulo, String versao, String papel, String origem,
                boolean demonstracao,
                String classificacao,
                Alcance alcance, Medida utilidade, Medida desafio,
                Variacao taxaSucesso, Variacao tokensPorChamada, String evidencia, String recomendacao) { }
    record Alcance(Integer oferecidas, Integer iniciadas, Integer concluidas, Integer denominador,
                   boolean suprimida) { }
    record Medida(BigDecimal valor, Integer denominador, boolean suprimida, String significado) { }
    record Variacao(BigDecimal valorAnterior, BigDecimal valorPosterior, BigDecimal variacaoPercentual,
                    Integer denominador, boolean suprimida, String significado) { }
}
