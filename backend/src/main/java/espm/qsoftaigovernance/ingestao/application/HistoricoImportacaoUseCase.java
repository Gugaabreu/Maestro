package espm.qsoftaigovernance.ingestao.application;

import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Lote;

import java.time.Instant;
import java.util.List;

/** Rastreia tentativas de upload, inclusive as rejeitadas antes da criação de um lote. */
public interface HistoricoImportacaoUseCase {

    String iniciar(String empresaId, String usuarioId, String nomeArquivo);

    void acompanhar(String tentativaId);

    void pararAcompanhamento(String tentativaId);

    void identificarArquivo(String tentativaId, String nomeArquivo);

    void bloquearDuranteProcessamento(String tentativaId);

    void concluir(String tentativaId, Lote lote);

    void falhar(String tentativaId, String codigo);

    void atualizarLote(String empresaId, Lote lote);

    PaginaTentativas consultar(String empresaId, int pagina, int tamanho);

    Relatorio relatorio(String empresaId, Instant inicio, Instant fim);

    record Tentativa(
            String id, String empresaId, String usuarioId, String loteId, String nomeArquivo,
            boolean nomeArquivoVerificado,
            String sha256, String tipoArquivo, String versaoEsquema, Integer versaoProcessamento,
            String status, String codigoFalha, Instant iniciadaEm, Instant finalizadaEm,
            int total, int aceitos, int rejeitados, int corrigidos, int pendentes, int cancelados,
            boolean contagemCorrigidosCompleta
    ) {
    }

    record PaginaTentativas(List<Tentativa> itens, int pagina, int tamanho, long totalElementos, int totalPaginas) {
    }

    record Relatorio(
            String empresaId, Instant inicio, Instant fim, long tentativas,
            long total, long aceitos, long rejeitados, long corrigidos, long pendentes, long cancelados,
            long tentativasContagemCorrigidosIncompleta
    ) {
    }
}
