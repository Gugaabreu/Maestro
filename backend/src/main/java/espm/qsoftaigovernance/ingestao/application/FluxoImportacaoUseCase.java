package espm.qsoftaigovernance.ingestao.application;

import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** API pública do fluxo de upload, preview e confirmação de lotes do MVP. */
public interface FluxoImportacaoUseCase {

    Lote analisar(AnalisarArquivoCommand comando);

    Preview consultarPreview(String empresaId, String loteId, int pagina, int tamanho);

    Lote confirmar(String empresaId, String loteId);

    Lote cancelar(String empresaId, String loteId);

    Lote consultar(String empresaId, String loteId);

    PaginaLotes consultarHistorico(String empresaId, int pagina, int tamanho);

    record AnalisarArquivoCommand(
            String empresaId,
            String usuarioId,
            String nomeArquivo,
            byte[] conteudo,
            String loteAnteriorId
    ) {
    }

    enum StatusLote {
        PRONTO,
        COM_ERROS,
        CONFIRMADO,
        CANCELADO,
        DUPLICADO
    }

    record Lote(
            String id,
            String empresaId,
            String nomeArquivo,
            TipoArquivoCsv tipoArquivo,
            String versaoEsquema,
            String sha256,
            int versaoProcessamento,
            String loteAnteriorId,
            String loteDuplicadoDeId,
            StatusLote status,
            int totalLinhas,
            int linhasValidas,
            int linhasInvalidas,
            Instant criadoEm,
            Instant confirmadoEm,
            Instant canceladoEm
    ) {
    }

    record Linha(
            int numero,
            boolean valida,
            String erro,
            Map<String, String> registro,
            RegistrarConsumoIaCommand consumoIa,
            String chaveRegistro
    ) {
    }

    record Preview(
            String loteId,
            StatusLote status,
            List<Linha> linhas,
            int pagina,
            int tamanho,
            long totalElementos,
            int totalPaginas
    ) {
    }

    record PaginaLotes(
            List<Lote> itens,
            int pagina,
            int tamanho,
            long totalElementos,
            int totalPaginas
    ) {
    }
}
