package espm.qsoftaigovernance.ingestao.application.spi;

import espm.qsoftaigovernance.ingestao.application.CargaInicialDatasetUseCase.Arquivo;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Porta de persistência e auditoria da carga inicial. */
public interface CargaInicialDatasetPort {

    void validarAtorGlobal(String atorId);

    String localizarAtorGlobalPorEmail(String email);

    void iniciar(UUID execucaoId, String empresaId, String atorId, Path diretorio,
                 String manifestoSha256, Instant inicio);

    void concluir(UUID execucaoId, Instant fim);

    void falhar(UUID execucaoId, String arquivo, String mensagem, Instant fim);

    boolean arquivoJaCarregado(String empresaId, String tipo, String sha256);

    Arquivo registrarDuplicado(UUID execucaoId, Path arquivo, String tipo, String sha256);

    void registrarFalha(UUID execucaoId, Arquivo resultado);

    CargaInicialEscopo prepararEscopo(Path diretorio, String empresaId);

    Arquivo carregar(UUID execucaoId, Path arquivo, String tipo, String sha256,
                     String empresaId, CargaInicialEscopo escopo);

    void provisionarPessoasSinteticas(String empresaId);

    /** ExpÃµe somente a reconciliaÃ§Ã£o sanitizada de uma transaÃ§Ã£o de arquivo revertida. */
    interface FalhaArquivoAuditavel {
        Arquivo resultado();
    }

    record CargaInicialEscopo(
            java.util.Map<String, String> empresasPorProjeto,
            java.util.Map<String, String> empresasPorColaborador,
            java.util.Set<String> ferramentasReferenciadas,
            java.util.Set<String> modelosReferenciados
    ) {
    }
}
