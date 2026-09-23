package espm.qsoftaigovernance.gatewayia.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PoliticasIaUseCase {

    Politica criar(String empresaId, Entrada entrada);

    Politica atualizar(String empresaId, String politicaId, Entrada entrada);

    List<Politica> listar(String empresaId);

    Optional<Politica> consultar(String empresaId, String politicaId);

    enum TipoRegra { LIMITE_TOKENS_SAIDA, LIMITE_CUSTO_ESTIMADO_USD, CATEGORIA_RISCO_BLOQUEADA }
    enum Status { ATIVA, INATIVA }
    enum CategoriaRiscoPolitica { BAIXO, MEDIO, ALTO, CRITICO }

    record Entrada(
            String nome, TipoRegra tipoRegra, String ferramentaId, String modeloId,
            Integer maximoTokensSaida, BigDecimal maximoCustoEstimadoUsd,
            CategoriaRiscoPolitica categoriaRiscoBloqueada, Instant inicioVigencia,
            Instant fimVigencia, Status status) { }

    record Politica(
            String id, String empresaId, String nome, TipoRegra tipoRegra,
            String ferramentaId, String modeloId, Integer maximoTokensSaida,
            BigDecimal maximoCustoEstimadoUsd, CategoriaRiscoPolitica categoriaRiscoBloqueada,
            Instant inicioVigencia, Instant fimVigencia, Status status, Instant atualizadoEm) { }
}
