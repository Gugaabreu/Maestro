package espm.qsoftaigovernance.ingestao.application.internal;

import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persiste o lote e a conclusão da tentativa na mesma transação. */
@Service
public class RegistrarTentativaImportacaoService {

    private final FluxoImportacaoUseCase fluxo;
    private final HistoricoImportacaoUseCase historico;

    public RegistrarTentativaImportacaoService(FluxoImportacaoUseCase fluxo, HistoricoImportacaoUseCase historico) {
        this.fluxo = fluxo;
        this.historico = historico;
    }

    @Transactional
    public FluxoImportacaoUseCase.Lote analisar(String tentativaId,
                                                FluxoImportacaoUseCase.AnalisarArquivoCommand comando) {
        historico.bloquearDuranteProcessamento(tentativaId);
        var lote = fluxo.analisar(comando);
        historico.concluir(tentativaId, lote);
        return lote;
    }
}
