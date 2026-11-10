package espm.qsoftaigovernance.governanca.application.internal;

import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInelegivelException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeInvalidaException;
import espm.qsoftaigovernance.governanca.application.AvaliacaoUtilidadeNaoEncontradaException;
import espm.qsoftaigovernance.governanca.application.RegistrarUtilidadeConsumoIaUseCase;
import espm.qsoftaigovernance.governanca.application.spi.AvaliacaoUtilidadeRepository;
import espm.qsoftaigovernance.identidade.application.EscopoEmpresaUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class RegistrarUtilidadeConsumoIaService implements RegistrarUtilidadeConsumoIaUseCase {
    private final AvaliacaoUtilidadeRepository repository;
    private final EscopoEmpresaUseCase escopo;
    private final Clock clock;

    public RegistrarUtilidadeConsumoIaService(
            AvaliacaoUtilidadeRepository repository, EscopoEmpresaUseCase escopo, Clock clock
    ) {
        this.repository = repository;
        this.escopo = escopo;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AvaliacaoUtilidade registrar(String usageId, int nota) {
        if (usageId == null || usageId.isBlank() || usageId.length() > 64 || nota < 1 || nota > 5) {
            throw new AvaliacaoUtilidadeInvalidaException();
        }
        var contexto = escopo.exigirAvaliacaoUtilidade();
        switch (repository.consultarSituacao(usageId, contexto.empresaId(), contexto.colaboradorId())) {
            case NAO_ENCONTRADO -> throw new AvaliacaoUtilidadeNaoEncontradaException();
            case INELEGIVEL -> throw new AvaliacaoUtilidadeInelegivelException();
            case ELEGIVEL -> { return repository.inserir(usageId, nota, LocalDateTime.now(clock)); }
        }
        throw new IllegalStateException("Situação de avaliação desconhecida.");
    }
}
