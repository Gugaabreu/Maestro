package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Arquivo;
import espm.qsoftaigovernance.ingestao.application.spi.CargaInicialDatasetPort.FalhaArquivoAuditavel;

/** Falha controlada que provoca rollback integral do arquivo corrente. */
final class CargaInicialException extends RuntimeException implements FalhaArquivoAuditavel {
    private final Arquivo resultado;

    CargaInicialException(String mensagem) {
        super(mensagem);
        this.resultado = null;
    }

    CargaInicialException(String mensagem, Throwable causa) {
        super(mensagem, causa);
        this.resultado = null;
    }

    CargaInicialException(String mensagem, Throwable causa, Arquivo resultado) {
        super(mensagem, causa);
        this.resultado = resultado;
    }

    @Override
    public Arquivo resultado() {
        return resultado;
    }
}
