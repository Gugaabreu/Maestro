package espm.qsoftaigovernance.gatewayia.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CatalogoModelosUseCase extends AutorizadorModeloIa {

    ModeloAutorizado cadastrar(String empresaId, String ferramentaId, String modeloId, Status status);

    ModeloAutorizado atualizar(String empresaId, String ferramentaId, String modeloId, Status status);

    List<ModeloAutorizado> listar(String empresaId);

    Optional<ModeloAutorizado> consultar(String empresaId, String ferramentaId, String modeloId);

    enum Status { AUTORIZADO, BLOQUEADO, INATIVO }

    record ModeloAutorizado(
            String empresaId,
            String ferramentaId,
            String ferramenta,
            String provedor,
            String modeloId,
            String modelo,
            String familia,
            Status status,
            BigDecimal precoEntradaUsdPorMilTokens,
            BigDecimal precoSaidaUsdPorMilTokens,
            String unidadeCusto,
            boolean precoEntradaDisponivel,
            boolean precoSaidaDisponivel,
            boolean orientacaoCustoDisponivel,
            Instant atualizadoEm
    ) { }
}
