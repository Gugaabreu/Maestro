package espm.qsoftaigovernance.ingestao.infrastructure;

import espm.qsoftaigovernance.governanca.application.RegistrarConsumoIaCommand;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Linha;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.Lote;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.PaginaLotes;
import espm.qsoftaigovernance.ingestao.application.FluxoImportacaoUseCase.StatusLote;
import espm.qsoftaigovernance.ingestao.application.TipoArquivoCsv;
import espm.qsoftaigovernance.ingestao.application.spi.LoteImportacaoRepository;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Adaptador JDBC do staging; nenhuma linha é gravada em {@code ai_usage_logs} aqui. */
@Repository
public class LoteImportacaoJdbcRepository implements LoteImportacaoRepository {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;
    private final JsonMapper json;

    public LoteImportacaoJdbcRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.namedJdbc = new NamedParameterJdbcTemplate(jdbc);
        this.json = json;
    }

    @Override
    public void salvar(Lote lote, String usuarioId, List<Linha> linhas) {
        jdbc.update("""
                INSERT INTO import_batches (
                    batch_id, company_id, created_by_user_id, source_file_name, file_type, schema_version, source_sha256,
                    processing_version, previous_batch_id, duplicate_of_batch_id,
                    status, total_rows, valid_rows, invalid_rows, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, lote.id(), lote.empresaId(), usuarioId, lote.nomeArquivo(), lote.tipoArquivo().name(),
                lote.versaoEsquema(), lote.sha256(), lote.versaoProcessamento(), lote.loteAnteriorId(),
                lote.loteDuplicadoDeId(),
                lote.status().name(), lote.totalLinhas(), lote.linhasValidas(), lote.linhasInvalidas(),
                Timestamp.from(lote.criadoEm()));

        jdbc.batchUpdate("""
                INSERT INTO import_batch_rows (
                    batch_id, row_number, valid, error_message, usage_id, occurred_at, employee_id,
                    company_id, department_id, ai_tool_id, model_id, application, request_count,
                    input_tokens, output_tokens, latency_ms, request_status, project_id, cost_center, record_data,
                    record_key
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, linhas, 100, (statement, linha) -> {
            var dados = linha.consumoIa();
            statement.setString(1, lote.id());
            statement.setInt(2, linha.numero());
            statement.setBoolean(3, linha.valida());
            statement.setString(4, linha.erro());
            if (dados == null) {
                for (var indice = 5; indice <= 19; indice++) {
                    statement.setNull(indice, Types.NULL);
                }
            } else {
                statement.setString(5, dados.id());
                statement.setObject(6, dados.ocorridoEm());
                statement.setString(7, dados.colaboradorId());
                statement.setString(8, dados.empresaId());
                statement.setString(9, dados.departamentoId());
                statement.setString(10, dados.ferramentaId());
                statement.setString(11, dados.modeloId());
                statement.setString(12, dados.aplicacao());
                statement.setInt(13, dados.quantidadeRequisicoes());
                statement.setLong(14, dados.tokensEntrada());
                statement.setLong(15, dados.tokensSaida());
                statement.setObject(16, dados.latenciaMs());
                statement.setString(17, dados.status());
                statement.setString(18, dados.projetoId());
                statement.setString(19, dados.centroCusto());
            }
            statement.setString(20, linha.registro() == null ? null : json.writeValueAsString(linha.registro()));
            statement.setString(21, linha.chaveRegistro());
        });
    }

    @Override
    public Optional<Lote> buscar(String empresaId, String loteId) {
        return jdbc.query("""
                SELECT * FROM import_batches WHERE company_id = ? AND batch_id = ?
                """, LoteImportacaoJdbcRepository::mapearLote, empresaId, loteId).stream().findFirst();
    }

    @Override
    public Optional<Lote> buscarParaAtualizacao(String empresaId, String loteId) {
        return jdbc.query("""
                SELECT * FROM import_batches
                WHERE company_id = ? AND batch_id = ?
                FOR UPDATE
                """, LoteImportacaoJdbcRepository::mapearLote, empresaId, loteId).stream().findFirst();
    }

    @Override
    public Optional<Lote> buscarPorChaveIdempotencia(
            String empresaId,
            TipoArquivoCsv tipoArquivo,
            String versaoEsquema,
            String sha256
    ) {
        return jdbc.query("""
                SELECT lote.*
                FROM import_file_idempotency chave
                JOIN import_batches lote ON lote.batch_id = chave.canonical_batch_id
                WHERE chave.company_id = ? AND chave.file_type = ?
                  AND chave.schema_version = ? AND chave.source_sha256 = ?
                """, LoteImportacaoJdbcRepository::mapearLote,
                empresaId, tipoArquivo.name(), versaoEsquema, sha256).stream().findFirst();
    }

    @Override
    public boolean registrarChaveIdempotencia(Lote lote) {
        var parametros = new Object[]{
                lote.empresaId(), lote.tipoArquivo().name(), lote.versaoEsquema(), lote.sha256(),
                lote.id(), Timestamp.from(lote.criadoEm())
        };
        if (usaPostgreSql()) {
            return jdbc.update("""
                    INSERT INTO import_file_idempotency (
                        company_id, file_type, schema_version, source_sha256, canonical_batch_id, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?)
                    ON CONFLICT (company_id, file_type, schema_version, source_sha256) DO NOTHING
                    """, parametros) == 1;
        }
        return jdbc.update("""
                MERGE INTO import_file_idempotency AS destino
                USING (VALUES (?, ?, ?, ?, ?, ?)) AS origem (
                    company_id, file_type, schema_version, source_sha256, canonical_batch_id, created_at
                )
                ON destino.company_id = origem.company_id
                    AND destino.file_type = origem.file_type
                    AND destino.schema_version = origem.schema_version
                    AND destino.source_sha256 = origem.source_sha256
                WHEN NOT MATCHED THEN INSERT (
                    company_id, file_type, schema_version, source_sha256, canonical_batch_id, created_at
                ) VALUES (
                    origem.company_id, origem.file_type, origem.schema_version, origem.source_sha256,
                    origem.canonical_batch_id, origem.created_at
                )
                """, parametros) == 1;
    }

    @Override
    public boolean existeVersaoPosterior(String empresaId, String loteId) {
        var quantidade = jdbc.queryForObject("""
                SELECT COUNT(*) FROM import_batches
                WHERE company_id = ? AND previous_batch_id = ?
                """, Integer.class, empresaId, loteId);
        return quantidade != null && quantidade > 0;
    }

    @Override
    public void marcarComoDuplicado(String empresaId, String loteId, Lote loteCanonico) {
        jdbc.update("DELETE FROM import_batch_rows WHERE batch_id = ?", loteId);
        var alterados = jdbc.update("""
                UPDATE import_batches
                SET status = 'DUPLICADO', total_rows = 0, valid_rows = 0, invalid_rows = 0,
                    processing_version = ?, previous_batch_id = NULL, duplicate_of_batch_id = ?
                WHERE company_id = ? AND batch_id = ?
                """, loteCanonico.versaoProcessamento(), loteCanonico.id(), empresaId, loteId);
        if (alterados != 1) {
            throw new IllegalStateException("O lote concorrente não pôde ser marcado como duplicado.");
        }
    }

    @Override
    public List<Linha> buscarLinhas(String empresaId, String loteId, int pagina, int tamanho) {
        return jdbc.query("""
                SELECT linha.*, lote.file_type FROM import_batch_rows linha
                JOIN import_batches lote ON lote.batch_id = linha.batch_id
                WHERE lote.company_id = ? AND lote.batch_id = ?
                ORDER BY linha.row_number
                LIMIT ? OFFSET ?
                """, this::mapearLinha, empresaId, loteId, tamanho, pagina * tamanho);
    }

    @Override
    public List<RegistrarConsumoIaCommand> buscarLinhasValidas(String empresaId, String loteId) {
        return buscarLinhas(empresaId, loteId, 0, Integer.MAX_VALUE).stream()
                .filter(Linha::valida)
                .map(Linha::consumoIa)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Override
    public PaginaLotes buscarHistorico(String empresaId, int pagina, int tamanho) {
        var total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM import_batches WHERE company_id = ?", Long.class, empresaId
        );
        var itens = jdbc.query("""
                SELECT * FROM import_batches WHERE company_id = ?
                ORDER BY created_at DESC, batch_id
                LIMIT ? OFFSET ?
                """, LoteImportacaoJdbcRepository::mapearLote, empresaId, tamanho, pagina * tamanho);
        return new PaginaLotes(itens, pagina, tamanho, total, totalPaginas(total, tamanho));
    }

    @Override
    public Map<String, List<String>> validarReferencias(
            String empresaId,
            List<RegistrarConsumoIaCommand> comandos
    ) {
        var colaboradores = consultarIdsDoTenant(
                "SELECT employee_id FROM employees WHERE company_id = :empresaId AND employee_id IN (:ids)",
                empresaId, comandos.stream().map(RegistrarConsumoIaCommand::colaboradorId).toList(), "employee_id");
        var departamentos = consultarIdsDoTenant(
                "SELECT department_id FROM departments WHERE company_id = :empresaId AND department_id IN (:ids)",
                empresaId, comandos.stream().map(RegistrarConsumoIaCommand::departamentoId).toList(), "department_id");
        var projetosSolicitados = comandos.stream().map(RegistrarConsumoIaCommand::projetoId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        var projetos = projetosSolicitados.isEmpty() ? Set.<String>of() : consultarIdsDoTenant(
                "SELECT project_id FROM projects WHERE company_id = :empresaId AND project_id IN (:ids)",
                empresaId, projetosSolicitados, "project_id");
        var modelos = consultarModelos(comandos);
        var usosExistentes = consultarIds(
                "SELECT usage_id FROM ai_usage_logs WHERE usage_id IN (:ids)",
                comandos.stream().map(RegistrarConsumoIaCommand::id).toList(), "usage_id");

        var resultado = new LinkedHashMap<String, List<String>>();
        for (var comando : comandos) {
            var erros = new ArrayList<String>();
            if (!empresaId.equals(comando.empresaId())) {
                erros.add("company_id não corresponde ao tenant do lote.");
            }
            if (!colaboradores.contains(comando.colaboradorId())) {
                erros.add("employee_id não existe no tenant.");
            }
            if (!departamentos.contains(comando.departamentoId())) {
                erros.add("department_id não existe no tenant.");
            }
            if (!modelos.contains(new ModeloReferencia(comando.ferramentaId(), comando.modeloId()))) {
                erros.add("ai_tool_id/model_id não formam uma referência válida.");
            }
            if (comando.projetoId() != null && !projetos.contains(comando.projetoId())) {
                erros.add("project_id não existe no tenant.");
            }
            if (usosExistentes.contains(comando.id())) {
                erros.add("usage_id já foi importado.");
            }
            resultado.put(comando.id(), List.copyOf(erros));
        }
        return Map.copyOf(resultado);
    }

    @Override
    public boolean transicionar(
            String empresaId,
            String loteId,
            StatusLote origem,
            StatusLote destino,
            Instant instante
    ) {
        var colunaData = destino == StatusLote.CONFIRMADO ? "confirmed_at" : "cancelled_at";
        var alterados = jdbc.update("UPDATE import_batches SET status = ?, " + colunaData
                        + " = ? WHERE company_id = ? AND batch_id = ? AND status = ?",
                destino.name(), Timestamp.from(instante), empresaId, loteId, origem.name());
        return alterados == 1;
    }

    private Set<String> consultarIdsDoTenant(String sql, String empresaId, List<String> ids, String coluna) {
        var parametros = new MapSqlParameterSource("empresaId", empresaId).addValue("ids", ids.stream().distinct().toList());
        return new HashSet<>(namedJdbc.query(sql, parametros, (resultado, linha) -> resultado.getString(coluna)));
    }

    private Set<String> consultarIds(String sql, List<String> ids, String coluna) {
        var parametros = new MapSqlParameterSource("ids", ids.stream().distinct().toList());
        return new HashSet<>(namedJdbc.query(sql, parametros, (resultado, linha) -> resultado.getString(coluna)));
    }

    private Set<ModeloReferencia> consultarModelos(List<RegistrarConsumoIaCommand> comandos) {
        var parametros = new MapSqlParameterSource()
                .addValue("ferramentas", comandos.stream().map(RegistrarConsumoIaCommand::ferramentaId).distinct().toList())
                .addValue("modelos", comandos.stream().map(RegistrarConsumoIaCommand::modeloId).distinct().toList());
        return new HashSet<>(namedJdbc.query("""
                SELECT ai_tool_id, model_id FROM ai_models
                WHERE ai_tool_id IN (:ferramentas) AND model_id IN (:modelos)
                """, parametros, (resultado, linha) -> new ModeloReferencia(
                resultado.getString("ai_tool_id"), resultado.getString("model_id"))));
    }

    private static Lote mapearLote(java.sql.ResultSet resultado, int linha) throws java.sql.SQLException {
        return new Lote(
                resultado.getString("batch_id"),
                resultado.getString("company_id"),
                resultado.getString("source_file_name"),
                TipoArquivoCsv.valueOf(resultado.getString("file_type")),
                resultado.getString("schema_version"),
                resultado.getString("source_sha256"),
                resultado.getInt("processing_version"),
                resultado.getString("previous_batch_id"),
                resultado.getString("duplicate_of_batch_id"),
                StatusLote.valueOf(resultado.getString("status")),
                resultado.getInt("total_rows"),
                resultado.getInt("valid_rows"),
                resultado.getInt("invalid_rows"),
                resultado.getTimestamp("created_at").toInstant(),
                instante(resultado.getTimestamp("confirmed_at")),
                instante(resultado.getTimestamp("cancelled_at"))
        );
    }

    private Linha mapearLinha(java.sql.ResultSet resultado, int linha) throws java.sql.SQLException {
        var valida = resultado.getBoolean("valid");
        var tipo = TipoArquivoCsv.valueOf(resultado.getString("file_type"));
        RegistrarConsumoIaCommand dados = null;
        if (valida && tipo == TipoArquivoCsv.AI_USAGE_LOGS) {
            dados = new RegistrarConsumoIaCommand(
                    resultado.getString("usage_id"),
                    resultado.getObject("occurred_at", java.time.LocalDateTime.class),
                    resultado.getString("employee_id"),
                    resultado.getString("company_id"),
                    resultado.getString("department_id"),
                    resultado.getString("ai_tool_id"),
                    resultado.getString("model_id"),
                    resultado.getString("application"),
                    resultado.getInt("request_count"),
                    resultado.getLong("input_tokens"),
                    resultado.getLong("output_tokens"),
                    resultado.getBigDecimal("latency_ms"),
                    resultado.getString("request_status"),
                    resultado.getString("project_id"),
                    resultado.getString("cost_center")
            );
        }
        var registro = valida ? lerRegistro(resultado.getString("record_data"), tipo, dados) : null;
        return new Linha(resultado.getInt("row_number"), valida, resultado.getString("error_message"),
                registro, dados, resultado.getString("record_key"));
    }

    private Map<String, String> lerRegistro(
            String conteudo,
            TipoArquivoCsv tipo,
            RegistrarConsumoIaCommand consumo
    ) {
        if (conteudo == null) {
            return consumo == null ? Map.of() : registroLegado(consumo);
        }
        var no = json.readTree(conteudo);
        var registro = new LinkedHashMap<String, String>();
        for (var coluna : tipo.campos().keySet()) {
            var valor = no.get(coluna);
            registro.put(coluna, valor == null || valor.isNull() ? "" : valor.asString());
        }
        return Collections.unmodifiableMap(registro);
    }

    private static Map<String, String> registroLegado(RegistrarConsumoIaCommand consumo) {
        var registro = new LinkedHashMap<String, String>();
        registro.put("usage_id", consumo.id());
        registro.put("timestamp", consumo.ocorridoEm().toString());
        registro.put("employee_id", consumo.colaboradorId());
        registro.put("company_id", consumo.empresaId());
        registro.put("department_id", consumo.departamentoId());
        registro.put("ai_tool_id", consumo.ferramentaId());
        registro.put("model_id", consumo.modeloId());
        registro.put("application", consumo.aplicacao());
        registro.put("request_count", consumo.quantidadeRequisicoes().toString());
        registro.put("input_tokens", consumo.tokensEntrada().toString());
        registro.put("output_tokens", consumo.tokensSaida().toString());
        registro.put("latency_ms", consumo.latenciaMs() == null ? "" : consumo.latenciaMs().toPlainString());
        registro.put("request_status", consumo.status());
        registro.put("project_id", consumo.projetoId() == null ? "" : consumo.projetoId());
        registro.put("cost_center", consumo.centroCusto() == null ? "" : consumo.centroCusto());
        return Collections.unmodifiableMap(registro);
    }

    private static Instant instante(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private boolean usaPostgreSql() {
        return Boolean.TRUE.equals(jdbc.execute((ConnectionCallback<Boolean>) connection ->
                "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())));
    }

    private static int totalPaginas(long total, int tamanho) {
        return (int) ((total + tamanho - 1) / tamanho);
    }

    private record ModeloReferencia(String ferramentaId, String modeloId) {
    }
}
