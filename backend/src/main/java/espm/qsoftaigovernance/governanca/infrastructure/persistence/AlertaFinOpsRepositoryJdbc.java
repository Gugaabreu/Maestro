package espm.qsoftaigovernance.governanca.infrastructure.persistence;

import espm.qsoftaigovernance.governanca.application.AlertaFinOps;
import espm.qsoftaigovernance.governanca.application.CategoriaAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.ConsultaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.PaginaAlertasFinOps;
import espm.qsoftaigovernance.governanca.application.SeveridadeAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.StatusAlertaFinOps;
import espm.qsoftaigovernance.governanca.application.spi.AlertaFinOpsRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AlertaFinOpsRepositoryJdbc implements AlertaFinOpsRepository {
    private final JdbcTemplate jdbc;

    public AlertaFinOpsRepositoryJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PaginaAlertasFinOps listar(String empresaId, ConsultaAlertasFinOps consulta) {
        var filtro = filtro(empresaId, consulta, true);
        var total = jdbc.queryForObject("SELECT COUNT(*) FROM finops_alerts " + filtro.sql(),
                Long.class, filtro.args().toArray());
        var args = new ArrayList<>(filtro.args());
        args.add(consulta.tamanho());
        args.add((long) consulta.pagina() * consulta.tamanho());
        var ids = jdbc.query("""
                SELECT alert_id FROM finops_alerts %s
                ORDER BY updated_at DESC, alert_id ASC LIMIT ? OFFSET ?
                """.formatted(filtro.sql()), (rs, row) -> rs.getString(1), args.toArray());
        var itens = ids.stream().map(id -> consultar(empresaId, id).orElseThrow()).toList();

        var filtroTotais = filtro(empresaId, consulta, false);
        var totais = jdbc.query("""
                SELECT alert_status, COUNT(*) AS total FROM finops_alerts %s GROUP BY alert_status
                """.formatted(filtroTotais.sql()), rs -> {
            long ativos = 0, resolvidos = 0;
            while (rs.next()) {
                if ("ATIVO".equals(rs.getString("alert_status"))) ativos = rs.getLong("total");
                else if ("RESOLVIDO".equals(rs.getString("alert_status"))) resolvidos = rs.getLong("total");
            }
            return new PaginaAlertasFinOps.TotaisPorStatus(ativos, resolvidos);
        }, filtroTotais.args().toArray());
        var totalSeguro = total == null ? 0 : total;
        var paginasLong = totalSeguro == 0 ? 0 : (totalSeguro + consulta.tamanho() - 1) / consulta.tamanho();
        return new PaginaAlertasFinOps(itens, consulta.pagina(), consulta.tamanho(), totalSeguro,
                (int) Math.min(Integer.MAX_VALUE, paginasLong), totais);
    }

    @Override
    public Optional<AlertaFinOps> consultar(String empresaId, String alertaId) {
        return jdbc.query("SELECT * FROM finops_alerts WHERE company_id = ? AND alert_id = ?",
                rs -> rs.next() ? Optional.of(mapear(rs)) : Optional.empty(), empresaId, alertaId);
    }

    @Override
    public Optional<AlertaFinOps> resolver(String empresaId, String alertaId, Instant instante) {
        var atual = consultar(empresaId, alertaId);
        if (atual.isEmpty() || atual.get().status() == StatusAlertaFinOps.RESOLVIDO) return atual;
        var afetados = jdbc.update("""
                UPDATE finops_alerts SET alert_status = 'RESOLVIDO', resolved_at = ?, updated_at = ?
                WHERE company_id = ? AND alert_id = ? AND alert_status = 'ATIVO'
                """, instante.atOffset(ZoneOffset.UTC), instante.atOffset(ZoneOffset.UTC), empresaId, alertaId);
        if (afetados == 1) historico(alertaId, "RESOLVIDO", atual.get().severidade(), instante);
        return consultar(empresaId, alertaId);
    }

    @Override
    public AlertaFinOps registrar(Condicao condicao, Instant instante) {
        var existente = consultarPorOrigem(condicao);
        if (existente.isPresent()) {
            var atual = existente.get();
            if (atual.status() == StatusAlertaFinOps.RESOLVIDO) return atual;
            jdbc.update("""
                    UPDATE finops_alerts SET alert_period = ?, severity = ?, title = ?, cause = ?,
                        recommended_action = ?, updated_at = ? WHERE alert_id = ?
                    """, condicao.periodo(), condicao.severidade().name(), condicao.titulo(), condicao.causa(),
                    condicao.acaoRecomendada(), instante.atOffset(ZoneOffset.UTC), atual.id());
            substituirEvidencias(atual.id(), condicao.evidencias());
            if (atual.severidade() != condicao.severidade()) {
                historico(atual.id(), "SEVERIDADE_ALTERADA", condicao.severidade(), instante);
            }
            return consultar(condicao.empresaId(), atual.id()).orElseThrow();
        }

        var id = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    INSERT INTO finops_alerts (
                        alert_id, company_id, alert_period, category, severity, alert_status,
                        title, cause, recommended_action, source_reference, created_at, updated_at, resolved_at
                    ) VALUES (?, ?, ?, ?, ?, 'ATIVO', ?, ?, ?, ?, ?, ?, NULL)
                    """, id, condicao.empresaId(), condicao.periodo(), condicao.categoria().name(),
                    condicao.severidade().name(), condicao.titulo(), condicao.causa(), condicao.acaoRecomendada(),
                    condicao.referenciaOrigem(), instante.atOffset(ZoneOffset.UTC), instante.atOffset(ZoneOffset.UTC));
        } catch (DuplicateKeyException concorrente) {
            return consultarPorOrigem(condicao).orElseThrow(() -> concorrente);
        }
        substituirEvidencias(id, condicao.evidencias());
        historico(id, "CRIADO", condicao.severidade(), instante);
        return consultar(condicao.empresaId(), id).orElseThrow();
    }

    private Optional<AlertaFinOps> consultarPorOrigem(Condicao condicao) {
        return jdbc.query("""
                SELECT * FROM finops_alerts WHERE company_id = ? AND category = ? AND source_reference = ?
                """, rs -> rs.next() ? Optional.of(mapear(rs)) : Optional.empty(),
                condicao.empresaId(), condicao.categoria().name(), condicao.referenciaOrigem());
    }

    private AlertaFinOps mapear(ResultSet rs) throws SQLException {
        var id = rs.getString("alert_id");
        var evidencias = jdbc.query("""
                SELECT evidence_key, label, evidence_value, unit FROM finops_alert_evidence
                WHERE alert_id = ? ORDER BY display_order
                """, (evidence, row) -> new AlertaFinOps.Evidencia(
                evidence.getString("evidence_key"), evidence.getString("label"),
                evidence.getString("evidence_value"), evidence.getString("unit")), id);
        return new AlertaFinOps(
                id, rs.getString("alert_period"), CategoriaAlertaFinOps.valueOf(rs.getString("category")),
                SeveridadeAlertaFinOps.valueOf(rs.getString("severity")),
                StatusAlertaFinOps.valueOf(rs.getString("alert_status")), rs.getString("title"),
                rs.getString("cause"), evidencias, rs.getString("recommended_action"),
                rs.getString("source_reference"), instante(rs, "created_at"), instante(rs, "updated_at"),
                rs.getObject("resolved_at") == null ? null : instante(rs, "resolved_at")
        );
    }

    private void substituirEvidencias(String alertaId, List<AlertaFinOps.Evidencia> evidencias) {
        jdbc.update("DELETE FROM finops_alert_evidence WHERE alert_id = ?", alertaId);
        for (var indice = 0; indice < evidencias.size(); indice++) {
            var evidencia = evidencias.get(indice);
            jdbc.update("""
                    INSERT INTO finops_alert_evidence
                        (alert_id, display_order, evidence_key, label, evidence_value, unit)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, alertaId, indice, evidencia.chave(), evidencia.rotulo(), evidencia.valor(), evidencia.unidade());
        }
    }

    private void historico(String id, String evento, SeveridadeAlertaFinOps severidade, Instant instante) {
        jdbc.update("""
                INSERT INTO finops_alert_history (alert_id, event_type, severity, occurred_at)
                VALUES (?, ?, ?, ?)
                """, id, evento, severidade.name(), instante.atOffset(ZoneOffset.UTC));
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        return rs.getObject(coluna, OffsetDateTime.class).toInstant();
    }

    private static FiltroSql filtro(String empresaId, ConsultaAlertasFinOps consulta, boolean incluirStatus) {
        var sql = new StringBuilder("WHERE company_id = ?");
        var args = new ArrayList<Object>();
        args.add(empresaId);
        if (incluirStatus && consulta.status() != null) {
            sql.append(" AND alert_status = ?"); args.add(consulta.status().name());
        }
        adicionarLista(sql, args, "category", consulta.categorias().stream().map(Enum::name).toList());
        adicionarLista(sql, args, "severity", consulta.severidades().stream().map(Enum::name).toList());
        if (consulta.periodoInicio() != null) {
            sql.append(" AND alert_period >= ? AND alert_period <= ?");
            args.add(consulta.periodoInicio().toString()); args.add(consulta.periodoFim().toString());
        }
        return new FiltroSql(sql.toString(), args);
    }

    private static void adicionarLista(StringBuilder sql, List<Object> args, String coluna, List<String> valores) {
        if (valores.isEmpty()) return;
        sql.append(" AND ").append(coluna).append(" IN (")
                .append(String.join(",", java.util.Collections.nCopies(valores.size(), "?"))).append(')');
        args.addAll(valores);
    }

    private record FiltroSql(String sql, List<Object> args) {}
}
