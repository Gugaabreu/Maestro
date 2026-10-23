package espm.qsoftaigovernance.ingestao.application;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Processo administrativo controlado para a carga sintética inicial. */
public interface CargaInicialDatasetUseCase {

    Resultado executar(Comando comando);

    record Comando(Path diretorio, String empresaId, String atorId) {
    }

    record Arquivo(
            String nome, String tipo, String sha256, String status,
            long lidas, long validas, long inseridas, long atualizadas,
            long existentes, long rejeitadas, long outrosTenants, String erro
    ) {
    }

    record Resultado(
            UUID execucaoId, String empresaId, String atorId, String manifestoSha256,
            String status, Instant inicio, Instant fim, List<Arquivo> arquivos, String erro
    ) {
    }
}
