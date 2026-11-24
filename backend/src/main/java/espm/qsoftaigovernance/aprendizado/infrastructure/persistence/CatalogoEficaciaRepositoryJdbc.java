package espm.qsoftaigovernance.aprendizado.infrastructure.persistence;

import espm.qsoftaigovernance.aprendizado.application.spi.CatalogoEficaciaRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public class CatalogoEficaciaRepositoryJdbc implements CatalogoEficaciaRepository {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public CatalogoEficaciaRepositoryJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<Observacao> consultar(String empresaId, String departamentoId, LocalDate inicio, LocalDate fim) {
        var dias = java.time.temporal.ChronoUnit.DAYS.between(inicio, fim);
        return jdbc.sql("""
                WITH escopo AS (
                  SELECT o.offer_id, o.company_id, o.employee_id, o.state, o.offered_at, o.indicator_snapshot,
                         l.lesson_id, l.role, l.origin, l.corpus_version, t.code, t.title,
                         f.usefulness_score,
                         (SELECT MIN(p.seen_at) FROM learning_progress p
                          WHERE p.offer_id = o.offer_id) started_at,
                         (SELECT MAX(r.evaluated_at) FROM learning_challenge_results r
                          WHERE r.offer_id = o.offer_id) completed_at
                  FROM learning_offers o
                  JOIN learning_lessons l ON l.lesson_id = o.lesson_id
                  JOIN learning_techniques t ON t.technique_id = l.technique_id
                  LEFT JOIN learning_feedback f ON f.offer_id = o.offer_id
                  WHERE o.company_id = :empresa
                ), ofertas AS (
                  SELECT * FROM escopo
                  WHERE ((offered_at >= :inicio AND offered_at < :fim)
                         AND (:departamento IS NULL OR EXISTS (
                           SELECT 1 FROM employee_membership_history h
                           WHERE h.company_id = escopo.company_id AND h.employee_id = escopo.employee_id
                             AND h.department_id = :departamento AND h.valid_from <= escopo.offered_at
                             AND (h.valid_to IS NULL OR escopo.offered_at < h.valid_to))))
                     OR ((started_at >= :inicio AND started_at < :fim)
                         AND (:departamento IS NULL OR EXISTS (
                           SELECT 1 FROM employee_membership_history h
                           WHERE h.company_id = escopo.company_id AND h.employee_id = escopo.employee_id
                             AND h.department_id = :departamento AND h.valid_from <= escopo.started_at
                             AND (h.valid_to IS NULL OR escopo.started_at < h.valid_to))))
                     OR ((state = 'CONCLUIDA' AND completed_at >= :inicio AND completed_at < :fim)
                         AND (:departamento IS NULL OR EXISTS (
                           SELECT 1 FROM employee_membership_history h
                           WHERE h.company_id = escopo.company_id AND h.employee_id = escopo.employee_id
                             AND h.department_id = :departamento AND h.valid_from <= escopo.completed_at
                             AND (h.valid_to IS NULL OR escopo.completed_at < h.valid_to))))
                )
                SELECT b.lesson_id, b.code, b.title, b.corpus_version, b.role, b.origin,
                  CASE WHEN b.offered_at >= :inicio AND b.offered_at < :fim
                    AND (:departamento IS NULL OR EXISTS (SELECT 1 FROM employee_membership_history h
                      WHERE h.company_id = b.company_id AND h.employee_id = b.employee_id AND h.department_id = :departamento
                        AND h.valid_from <= b.offered_at AND (h.valid_to IS NULL OR b.offered_at < h.valid_to))) THEN 1 ELSE 0 END offered,
                  CASE WHEN b.started_at >= :inicio AND b.started_at < :fim
                    AND (:departamento IS NULL OR EXISTS (SELECT 1 FROM employee_membership_history h
                      WHERE h.company_id = b.company_id AND h.employee_id = b.employee_id AND h.department_id = :departamento
                        AND h.valid_from <= b.started_at AND (h.valid_to IS NULL OR b.started_at < h.valid_to))) THEN 1 ELSE 0 END started,
                  CASE WHEN b.state = 'CONCLUIDA' AND b.completed_at >= :inicio AND b.completed_at < :fim
                    AND (:departamento IS NULL OR EXISTS (SELECT 1 FROM employee_membership_history h
                      WHERE h.company_id = b.company_id AND h.employee_id = b.employee_id AND h.department_id = :departamento
                        AND h.valid_from <= b.completed_at AND (h.valid_to IS NULL OR b.completed_at < h.valid_to))) THEN 1 ELSE 0 END completed,
                  b.usefulness_score,
                  (SELECT COUNT(*) FROM learning_challenge_results r WHERE r.offer_id = b.offer_id) attempts,
                  (SELECT COUNT(*) FROM learning_challenge_results r WHERE r.offer_id = b.offer_id AND r.result = 'APROVADO') approved,
                  b.indicator_snapshot,
                  (SELECT 100.0 * SUM(CASE WHEN LOWER(TRIM(u.request_status)) = 'success' THEN u.request_count ELSE 0 END)
                                  / NULLIF(SUM(u.request_count), 0)
                     FROM ai_usage_logs u WHERE u.company_id = b.company_id AND u.employee_id = b.employee_id
                      AND (:departamento IS NULL OR u.department_id = :departamento)
                      AND u.occurred_at >= :inicioAnterior AND u.occurred_at < :inicio) sucesso_antes,
                  (SELECT 100.0 * SUM(CASE WHEN LOWER(TRIM(u.request_status)) = 'success' THEN u.request_count ELSE 0 END)
                                  / NULLIF(SUM(u.request_count), 0)
                     FROM ai_usage_logs u WHERE u.company_id = b.company_id AND u.employee_id = b.employee_id
                      AND (:departamento IS NULL OR u.department_id = :departamento)
                      AND u.occurred_at >= :inicio AND u.occurred_at < :fim) sucesso_depois,
                  (SELECT CASE WHEN COUNT(*) FILTER (WHERE u.input_tokens IS NULL OR u.output_tokens IS NULL) > 0 THEN NULL
                               ELSE 1.0 * SUM(u.input_tokens + u.output_tokens) / NULLIF(SUM(u.request_count), 0) END
                     FROM ai_usage_logs u WHERE u.company_id = b.company_id AND u.employee_id = b.employee_id
                      AND (:departamento IS NULL OR u.department_id = :departamento)
                      AND u.occurred_at >= :inicioAnterior AND u.occurred_at < :inicio) tokens_antes,
                  (SELECT CASE WHEN COUNT(*) FILTER (WHERE u.input_tokens IS NULL OR u.output_tokens IS NULL) > 0 THEN NULL
                               ELSE 1.0 * SUM(u.input_tokens + u.output_tokens) / NULLIF(SUM(u.request_count), 0) END
                     FROM ai_usage_logs u WHERE u.company_id = b.company_id AND u.employee_id = b.employee_id
                      AND (:departamento IS NULL OR u.department_id = :departamento)
                      AND u.occurred_at >= :inicio AND u.occurred_at < :fim) tokens_depois
                FROM ofertas b
                ORDER BY b.code, b.corpus_version, b.role, b.origin, b.offered_at
                """).param("empresa", empresaId).param("departamento", departamentoId)
                .param("inicioAnterior", inicio.minusDays(dias).atStartOfDay())
                .param("inicio", inicio.atStartOfDay()).param("fim", fim.atStartOfDay())
                .query((rs, numero) -> {
                    JsonNode snapshot = rs.getString("indicator_snapshot") == null
                            ? null : json.readTree(rs.getString("indicator_snapshot"));
                    return new Observacao(rs.getObject("lesson_id", java.util.UUID.class), rs.getString("code"),
                            rs.getString("title"), rs.getString("corpus_version"), rs.getString("role"),
                            rs.getString("origin"), snapshot != null && snapshot.path("demo").asBoolean(false),
                            rs.getInt("offered") == 1, rs.getInt("started") == 1,
                            rs.getInt("completed") == 1,
                            (Integer) rs.getObject("usefulness_score"), rs.getInt("attempts"), rs.getInt("approved"),
                            valor(snapshot, "successRateBefore", rs.getBigDecimal("sucesso_antes")),
                            valor(snapshot, "successRateAfter", rs.getBigDecimal("sucesso_depois")),
                            valor(snapshot, "tokensPerCallBefore", rs.getBigDecimal("tokens_antes")),
                            valor(snapshot, "tokensPerCallAfter", rs.getBigDecimal("tokens_depois")));
                }).list();
    }

    private static BigDecimal valor(JsonNode node, String campo, BigDecimal calculado) {
        var valor = node == null ? null : node.get(campo);
        return valor == null || !valor.isNumber() ? calculado : valor.decimalValue();
    }
}
