package espm.qsoftaigovernance.gatewayia.infrastructure.persistence;

import espm.qsoftaigovernance.gatewayia.application.AlertaFinOpsInvalidoException;
import espm.qsoftaigovernance.gatewayia.application.AlertaFinOpsNaoEncontradoException;
import espm.qsoftaigovernance.gatewayia.application.AlertasFinOpsUseCase;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AlertasFinOpsJdbcService implements AlertasFinOpsUseCase {
    private static final String SELECT = """
            SELECT a.alert_id, a.company_id, a.department_id, a.user_id, a.policy_id, a.category, a.severity,
                   a.alert_status, a.rule_description, a.ai_tool_id, a.model_id, a.occurred_at,
                   p.effective_from, p.effective_until, a.acknowledged_at, a.acknowledged_by,
                   a.resolved_at, a.resolved_by, a.resolution_note
            FROM ai_governance_alerts a
            LEFT JOIN ai_governance_policies p
              ON p.company_id = a.company_id AND p.policy_id = a.policy_id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public AlertasFinOpsJdbcService(NamedParameterJdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Pagina listar(String empresaId, String departamentoId, Filtro filtro) {
        validar(filtro);
        var where = new StringBuilder(" WHERE a.company_id = :empresaId");
        var parametros = parametrosEscopo(empresaId, departamentoId);
        acrescentarEscopoDepartamento(where, departamentoId);
        if (filtro.inicio() != null) {
            where.append(" AND a.occurred_at >= :inicio");
            parametros.addValue("inicio", Timestamp.from(filtro.inicio()));
        }
        if (filtro.fim() != null) {
            where.append(" AND a.occurred_at <= :fim");
            parametros.addValue("fim", Timestamp.from(filtro.fim()));
        }
        if (filtro.categoria() != null) {
            where.append(" AND a.category = :categoria");
            parametros.addValue("categoria", filtro.categoria().name());
        }
        if (filtro.severidade() != null) {
            where.append(" AND a.severity = :severidade");
            parametros.addValue("severidade", filtro.severidade().name());
        }
        if (filtro.status() != null) {
            where.append(" AND a.alert_status = :status");
            parametros.addValue("status", filtro.status().name());
        }
        var total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ai_governance_alerts a" + where, parametros, Long.class);
        parametros.addValue("limite", filtro.tamanho())
                .addValue("deslocamento", (long) filtro.pagina() * filtro.tamanho());
        var itens = jdbc.query(SELECT + where
                        + " ORDER BY a.occurred_at DESC, a.alert_id ASC LIMIT :limite OFFSET :deslocamento",
                parametros, AlertasFinOpsJdbcService::mapear);
        var totalSeguro = total == null ? 0 : total;
        var paginas = totalSeguro == 0 ? 0 : (int) Math.ceil((double) totalSeguro / filtro.tamanho());
        return new Pagina(List.copyOf(itens), filtro.pagina(), filtro.tamanho(), totalSeguro, paginas);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Alerta> consultar(String empresaId, String departamentoId, UUID alertaId) {
        var where = new StringBuilder(" WHERE a.company_id = :empresaId AND a.alert_id = :alertaId");
        var parametros = parametrosEscopo(empresaId, departamentoId).addValue("alertaId", alertaId);
        acrescentarEscopoDepartamento(where, departamentoId);
        return jdbc.query(SELECT + where, parametros, AlertasFinOpsJdbcService::mapear)
                .stream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeBloqueioDeRiscoProprio(
            String empresaId, String usuarioId, Instant inicioInclusivo, Instant fimExclusivo
    ) {
        var parametros = new MapSqlParameterSource()
                .addValue("empresa", empresaId).addValue("usuario", usuarioId)
                .addValue("inicio", Timestamp.from(inicioInclusivo)).addValue("fim", Timestamp.from(fimExclusivo));
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM ai_governance_alerts
                    WHERE company_id = :empresa AND user_id = :usuario AND category = 'RISCO_BLOQUEADO'
                      AND occurred_at >= :inicio AND occurred_at < :fim
                )
                """, parametros, Boolean.class));
    }

    @Override
    @Transactional
    public Alerta alterarEstado(String empresaId, String departamentoId, UUID alertaId,
                                String usuarioId, AlteracaoEstado alteracao) {
        validarAlteracao(alteracao);
        var parametros = parametrosEscopo(empresaId, departamentoId).addValue("alertaId", alertaId);
        var atual = buscarStatusAtual(departamentoId, parametros);
        validarTransicao(atual, alteracao.status());
        if (atual == alteracao.status()) return consultarObrigatorio(empresaId, departamentoId, alertaId);

        parametros.addValue("usuarioId", usuarioId)
                .addValue("agora", Timestamp.from(clock.instant()))
                .addValue("observacao", normalizarObservacao(alteracao.observacao()));
        atualizarStatus(alteracao.status(), parametros);
        return consultarObrigatorio(empresaId, departamentoId, alertaId);
    }

    private static void validarAlteracao(AlteracaoEstado alteracao) {
        if (alteracao == null || alteracao.status() == null || alteracao.status() == Status.ABERTO) {
            throw new AlertaFinOpsInvalidoException("O novo status deve ser RECONHECIDO ou RESOLVIDO");
        }
        if (alteracao.observacao() != null && alteracao.observacao().length() > 500) {
            throw new AlertaFinOpsInvalidoException("A observação deve possuir no máximo 500 caracteres");
        }
    }

    private Status buscarStatusAtual(String departamentoId, MapSqlParameterSource parametros) {
        var where = new StringBuilder(" WHERE a.company_id = :empresaId AND a.alert_id = :alertaId");
        acrescentarEscopoDepartamento(where, departamentoId);
        var bloqueados = jdbc.query("SELECT a.alert_status FROM ai_governance_alerts a" + where + " FOR UPDATE",
                parametros, (resultado, linha) -> Status.valueOf(resultado.getString(1)));
        if (bloqueados.isEmpty()) {
            throw new AlertaFinOpsNaoEncontradoException();
        }
        return bloqueados.getFirst();
    }

    private static void validarTransicao(Status atual, Status solicitado) {
        if (atual == Status.RESOLVIDO && solicitado != Status.RESOLVIDO) {
            throw new AlertaFinOpsInvalidoException("Um alerta resolvido não pode retornar a um estado anterior");
        }
    }

    private void atualizarStatus(Status status, MapSqlParameterSource parametros) {
        if (status == Status.RECONHECIDO) {
            jdbc.update("""
                    UPDATE ai_governance_alerts
                    SET alert_status = 'RECONHECIDO', acknowledged_at = :agora, acknowledged_by = :usuarioId
                    WHERE company_id = :empresaId AND alert_id = :alertaId
                    """, parametros);
        } else {
            jdbc.update("""
                    UPDATE ai_governance_alerts
                    SET alert_status = 'RESOLVIDO', resolved_at = :agora, resolved_by = :usuarioId,
                        resolution_note = :observacao
                    WHERE company_id = :empresaId AND alert_id = :alertaId
                    """, parametros);
        }
    }

    private Alerta consultarObrigatorio(String empresaId, String departamentoId, UUID alertaId) {
        return consultar(empresaId, departamentoId, alertaId)
                .orElseThrow(AlertaFinOpsNaoEncontradoException::new);
    }

    private static MapSqlParameterSource parametrosEscopo(String empresaId, String departamentoId) {
        return new MapSqlParameterSource().addValue("empresaId", empresaId)
                .addValue("departamentoId", departamentoId);
    }

    private static void acrescentarEscopoDepartamento(StringBuilder where, String departamentoId) {
        if (departamentoId != null) {
            where.append(" AND a.department_id = :departamentoId");
        }
    }

    private static void validar(Filtro filtro) {
        var erros = new ArrayList<String>();
        if (filtro == null) erros.add("O filtro é obrigatório");
        else {
            if (filtro.pagina() < 0) erros.add("A página não pode ser negativa");
            if (filtro.tamanho() < 1 || filtro.tamanho() > 100)
                erros.add("O tamanho da página deve estar entre 1 e 100");
            if (filtro.inicio() != null && filtro.fim() != null && filtro.inicio().isAfter(filtro.fim()))
                erros.add("O início do período não pode ser posterior ao fim");
        }
        if (!erros.isEmpty()) throw new AlertaFinOpsInvalidoException(String.join("; ", erros));
    }

    private static String normalizarObservacao(String observacao) {
        if (observacao == null || observacao.isBlank()) return null;
        return observacao.trim();
    }

    private static Alerta mapear(ResultSet resultado, int linha) throws SQLException {
        return new Alerta(
                resultado.getObject("alert_id", UUID.class), resultado.getString("company_id"),
                resultado.getString("department_id"), resultado.getString("user_id"),
                resultado.getString("policy_id"),
                Categoria.valueOf(resultado.getString("category")),
                Severidade.valueOf(resultado.getString("severity")),
                Status.valueOf(resultado.getString("alert_status")),
                resultado.getString("rule_description"), resultado.getString("ai_tool_id"),
                resultado.getString("model_id"), instante(resultado, "occurred_at"),
                instante(resultado, "effective_from"), instante(resultado, "effective_until"),
                instante(resultado, "acknowledged_at"), resultado.getString("acknowledged_by"),
                instante(resultado, "resolved_at"), resultado.getString("resolved_by"),
                resultado.getString("resolution_note"));
    }

    private static Instant instante(ResultSet resultado, String coluna) throws SQLException {
        var valor = resultado.getTimestamp(coluna);
        return valor == null ? null : valor.toInstant();
    }
}
