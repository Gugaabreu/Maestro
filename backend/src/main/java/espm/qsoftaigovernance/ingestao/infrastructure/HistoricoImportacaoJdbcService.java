package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.ingestao.application.HistoricoImportacaoUseCase;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Lote;
import espm.qsoftaigovernance.ingestao.application.ImportacaoException;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static espm.qsoftaigovernance.ingestao.application.ImportacaoException.Tipo.REQUISICAO_INVALIDA;

/** Escritas independentes da transação da carga: falhas de validação não apagam a tentativa. */
@Service
public class HistoricoImportacaoJdbcService implements HistoricoImportacaoUseCase {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Set<String> tentativasAtivas = ConcurrentHashMap.newKeySet();
    private final Object monitorAtividade = new Object();

    public HistoricoImportacaoJdbcService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String iniciar(String empresaId, String usuarioId, String nomeArquivo) {
        var id = UUID.randomUUID().toString();
        var agora = Timestamp.from(clock.instant());
        jdbc.update("""
                INSERT INTO import_attempt_history (
                    attempt_id, company_id, user_id, source_file_name, status, started_at, last_activity_at
                ) VALUES (?, ?, ?, ?, 'EM_PROCESSAMENTO', ?, ?)
                """, id, empresaId, usuarioId, nomeSeguro(nomeArquivo), agora, agora);
        return id;
    }

    @Override
    public void acompanhar(String tentativaId) {
        synchronized (monitorAtividade) {
            tentativasAtivas.add(tentativaId);
        }
    }

    @Override
    public void pararAcompanhamento(String tentativaId) {
        synchronized (monitorAtividade) {
            tentativasAtivas.remove(tentativaId);
        }
    }

    @Scheduled(fixedDelayString = "${import.history.heartbeat-ms:60000}",
            initialDelayString = "${import.history.heartbeat-ms:60000}")
    public void atualizarAtividade() {
        synchronized (monitorAtividade) {
            if (tentativasAtivas.isEmpty()) {
                return;
            }
            var agora = Timestamp.from(clock.instant());
            for (var tentativaId : tentativasAtivas) {
                jdbc.update("""
                        UPDATE import_attempt_history SET last_activity_at = ?
                        WHERE attempt_id = ? AND status = 'EM_PROCESSAMENTO'
                        """, agora, tentativaId);
            }
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void identificarArquivo(String tentativaId, String nomeArquivo) {
        var nomeLido = nomeNormalizado(nomeArquivo);
        var seguro = nomeLido == null ? "[sem-nome]" : nomeLido;
        var tipo = TipoArquivoCsv.identificar(seguro).orElse(null);
        jdbc.update("""
                UPDATE import_attempt_history SET source_file_name = ?, file_name_verified = ?,
                    file_type = ?, schema_version = ?
                WHERE attempt_id = ? AND status = 'EM_PROCESSAMENTO'
                """, seguro, nomeLido != null, tipo == null ? null : tipo.name(),
                tipo == null ? null : TipoArquivoCsv.VERSAO_ATUAL, tentativaId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void bloquearDuranteProcessamento(String tentativaId) {
        var bloqueados = jdbc.query("""
                SELECT attempt_id FROM import_attempt_history
                WHERE attempt_id = ? AND status = 'EM_PROCESSAMENTO' FOR UPDATE
                """, (resultado, linha) -> resultado.getString(1), tentativaId);
        if (bloqueados.size() != 1) {
            throw new IllegalStateException("A tentativa de importação não está disponível para processamento.");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void concluir(String tentativaId, Lote lote) {
        var corrigidosEfetivos = contarCorrigidos(lote.empresaId(), lote.id());
        var confirmado = lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CONFIRMADO;
        var atualizados = jdbc.update("""
                UPDATE import_attempt_history SET batch_id = ?, source_file_name = ?, file_name_verified = TRUE,
                    source_sha256 = ?, file_type = ?,
                    schema_version = ?, processing_version = ?, status = ?, finished_at = ?,
                    total_rows = ?, accepted_rows = ?, rejected_rows = ?, corrected_rows = ?, pending_rows = ?,
                    cancelled_rows = ?, correction_count_complete = ?
                WHERE attempt_id = ? AND status = 'EM_PROCESSAMENTO'
                """, lote.id(), lote.nomeArquivo(), lote.sha256(), lote.tipoArquivo().name(), lote.versaoEsquema(),
                lote.versaoProcessamento(), lote.status().name(), Timestamp.from(clock.instant()),
                lote.totalLinhas(), confirmado ? lote.linhasValidas() - corrigidosEfetivos : 0,
                lote.linhasInvalidas(), confirmado ? corrigidosEfetivos : 0,
                lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.PRONTO
                        || lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.COM_ERROS
                        ? lote.linhasValidas() : 0,
                lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CANCELADO
                        ? lote.linhasValidas() : 0,
                contagemCorrigidosCompleta(lote.empresaId(), lote.loteAnteriorId()), tentativaId);
        if (atualizados != 1) {
            throw new IllegalStateException("A tentativa de importação não pôde ser concluída.");
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void falhar(String tentativaId, String codigo) {
        jdbc.update("""
                UPDATE import_attempt_history SET status = 'FALHOU', failure_code = ?, finished_at = ?
                WHERE attempt_id = ? AND status = 'EM_PROCESSAMENTO'
                """, codigo, Timestamp.from(clock.instant()), tentativaId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void atualizarLote(String empresaId, Lote lote) {
        var corrigidosEfetivos = contarCorrigidos(empresaId, lote.id());
        var confirmado = lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CONFIRMADO;
        var atualizados = jdbc.update("""
                UPDATE import_attempt_history SET status = ?,
                    accepted_rows = ?, corrected_rows = ?, pending_rows = ?, cancelled_rows = ?, finished_at = ?
                WHERE company_id = ? AND batch_id = ?
                """, lote.status().name(), confirmado ? lote.linhasValidas() - corrigidosEfetivos : 0,
                confirmado ? corrigidosEfetivos : 0,
                confirmado ? 0 : lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CANCELADO
                        ? 0 : lote.linhasValidas(),
                lote.status() == espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote.CANCELADO
                        ? lote.linhasValidas() : 0,
                Timestamp.from(clock.instant()), empresaId, lote.id());
        if (atualizados != 1) {
            throw new IllegalStateException("O histórico do lote não pôde ser atualizado.");
        }
    }

    @Override
    @Transactional
    public PaginaTentativas consultar(String empresaId, int pagina, int tamanho) {
        validarPaginacao(pagina, tamanho);
        recuperarInterrompidas(empresaId);
        var total = jdbc.queryForObject("SELECT COUNT(*) FROM import_attempt_history WHERE company_id = ?",
                Long.class, empresaId);
        var itens = jdbc.query("""
                SELECT * FROM import_attempt_history WHERE company_id = ?
                ORDER BY started_at DESC, attempt_id
                LIMIT ? OFFSET ?
                """, HistoricoImportacaoJdbcService::mapear, empresaId, tamanho, pagina * tamanho);
        var quantidade = total == null ? 0 : total;
        return new PaginaTentativas(itens, pagina, tamanho, quantidade,
                (int) ((quantidade + tamanho - 1) / tamanho));
    }

    @Override
    @Transactional
    public Relatorio relatorio(String empresaId, Instant inicio, Instant fim) {
        if (inicio == null || fim == null || !inicio.isBefore(fim)) {
            throw new ImportacaoException(REQUISICAO_INVALIDA, "O período do relatório é inválido.");
        }
        recuperarInterrompidas(empresaId);
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS tentativas, COALESCE(SUM(total_rows), 0) AS total,
                       COALESCE(SUM(accepted_rows), 0) AS aceitos,
                       COALESCE(SUM(rejected_rows), 0) AS rejeitados,
                       COALESCE(SUM(corrected_rows), 0) AS corrigidos,
                       COALESCE(SUM(pending_rows), 0) AS pendentes,
                       COALESCE(SUM(cancelled_rows), 0) AS cancelados,
                       COALESCE(SUM(CASE WHEN correction_count_complete = FALSE THEN 1 ELSE 0 END), 0)
                           AS contagem_incompleta
                FROM import_attempt_history
                WHERE company_id = ? AND started_at >= ? AND started_at < ?
                """, (resultado, linha) -> new Relatorio(empresaId, inicio, fim,
                resultado.getLong("tentativas"), resultado.getLong("total"),
                resultado.getLong("aceitos"), resultado.getLong("rejeitados"),
                resultado.getLong("corrigidos"), resultado.getLong("pendentes"),
                resultado.getLong("cancelados"), resultado.getLong("contagem_incompleta")),
                empresaId, Timestamp.from(inicio), Timestamp.from(fim));
    }

    private static Tentativa mapear(ResultSet resultado, int linha) throws SQLException {
        var versao = resultado.getObject("processing_version");
        return new Tentativa(
                resultado.getString("attempt_id"), resultado.getString("company_id"),
                resultado.getString("user_id"), resultado.getString("batch_id"),
                resultado.getString("source_file_name"), resultado.getBoolean("file_name_verified"),
                resultado.getString("source_sha256"),
                resultado.getString("file_type"), resultado.getString("schema_version"),
                versao == null ? null : resultado.getInt("processing_version"),
                resultado.getString("status"), resultado.getString("failure_code"),
                resultado.getTimestamp("started_at").toInstant(),
                instante(resultado.getTimestamp("finished_at")), resultado.getInt("total_rows"),
                resultado.getInt("accepted_rows"), resultado.getInt("rejected_rows"),
                resultado.getInt("corrected_rows"), resultado.getInt("pending_rows"),
                resultado.getInt("cancelled_rows"), resultado.getBoolean("correction_count_complete")
        );
    }

    private void recuperarInterrompidas(String empresaId) {
        var agora = clock.instant();
        jdbc.update("""
                UPDATE import_attempt_history
                SET status = 'FALHOU', failure_code = 'PROCESSAMENTO_INTERROMPIDO', finished_at = ?
                WHERE company_id = ? AND status = 'EM_PROCESSAMENTO'
                  AND batch_id IS NULL AND last_activity_at < ?
                """, Timestamp.from(agora), empresaId, Timestamp.from(agora.minus(Duration.ofMinutes(15))));
    }

    private int contarCorrigidos(String empresaId, String loteId) {
        var quantidade = jdbc.queryForObject("""
                SELECT COUNT(*) FROM import_batch_rows atual
                JOIN import_batches lote ON lote.batch_id = atual.batch_id
                WHERE lote.company_id = ? AND atual.batch_id = ?
                  AND atual.valid = TRUE AND atual.record_key IS NOT NULL
                  AND EXISTS (
                      SELECT 1 FROM import_batch_rows anterior
                      JOIN import_batches lote_anterior ON lote_anterior.batch_id = anterior.batch_id
                      WHERE lote_anterior.company_id = lote.company_id
                        AND anterior.batch_id = lote.previous_batch_id
                        AND anterior.record_key = atual.record_key AND anterior.valid = FALSE
                  )
                """, Integer.class, empresaId, loteId);
        return quantidade == null ? 0 : quantidade;
    }

    private boolean contagemCorrigidosCompleta(String empresaId, String loteAnteriorId) {
        if (loteAnteriorId == null) {
            return true;
        }
        var semChave = jdbc.queryForObject("""
                SELECT COUNT(*) FROM import_batch_rows linha
                JOIN import_batches lote ON lote.batch_id = linha.batch_id
                WHERE lote.company_id = ? AND linha.batch_id = ?
                  AND linha.valid = FALSE AND linha.record_key IS NULL
                """, Integer.class, empresaId, loteAnteriorId);
        return semChave == null || semChave == 0;
    }

    private static Instant instante(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static String nomeSeguro(String nome) {
        var normalizado = nomeNormalizado(nome);
        return normalizado == null ? "[sem-nome]" : normalizado;
    }

    private static String nomeNormalizado(String nome) {
        if (nome == null || nome.isBlank()) {
            return null;
        }
        var partes = nome.replace('\\', '/');
        var finalNome = partes.substring(partes.lastIndexOf('/') + 1)
                .replaceAll("[\\p{Cntrl}]", "").trim();
        return finalNome.isEmpty() ? null : finalNome.substring(0, Math.min(255, finalNome.length()));
    }

    private static void validarPaginacao(int pagina, int tamanho) {
        if (pagina < 0 || pagina > 1_000_000 || tamanho < 1 || tamanho > 100) {
            throw new ImportacaoException(REQUISICAO_INVALIDA,
                    "A página deve estar entre 0 e 1000000 e o tamanho entre 1 e 100.");
        }
    }
}
