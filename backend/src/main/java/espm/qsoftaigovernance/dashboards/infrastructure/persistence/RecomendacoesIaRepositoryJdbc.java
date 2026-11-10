package espm.qsoftaigovernance.dashboards.infrastructure.persistence;

import espm.qsoftaigovernance.dashboards.application.ConsultarPerfisIaUseCase;
import espm.qsoftaigovernance.dashboards.application.spi.RecomendacoesIaRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class RecomendacoesIaRepositoryJdbc implements RecomendacoesIaRepository {
    private static final String ULTIMA = """
            FROM ai_recommendation_batches WHERE company_id = :empresa AND period = :periodo
            ORDER BY publication_id DESC LIMIT 1
            """;
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public RecomendacoesIaRepositoryJdbc(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public boolean bloquearTenantDemo(String empresa) {
        return jdbc.sql("SELECT company_id FROM demo_tenants WHERE company_id = :empresa FOR UPDATE")
                .param("empresa", empresa).query(String.class).optional().isPresent();
    }

    @Override
    public List<Alvo> colaboradores(String empresa, LocalDate periodo) {
        return jdbc.sql("""
                SELECT e.employee_id, e.department_id
                FROM ai_usage_profile_snapshots p
                JOIN employees e ON e.company_id = p.company_id AND e.employee_id = p.employee_id
                WHERE p.company_id = :empresa AND p.period = :periodo AND p.model_version = :versao
                  AND e.active = TRUE
                ORDER BY e.employee_id
                """).param("empresa", empresa).param("periodo", periodo)
                .param("versao", ConsultarPerfisIaUseCase.MODEL_VERSION)
                .query((rs, linha) -> new Alvo(rs.getString(1), rs.getString(2))).list();
    }

    @Override
    public List<String> departamentos(String empresa) {
        return jdbc.sql("SELECT department_id FROM departments WHERE company_id = :empresa ORDER BY department_id")
                .param("empresa", empresa).query(String.class).list();
    }

    @Override
    public boolean catalogoAprovado(String empresa, String departamento, LocalDate hoje) {
        var consulta = """
                SELECT EXISTS (
                    SELECT 1 FROM approved_ai_tools a
                    JOIN approved_ai_tool_departments d
                      ON d.company_id = a.company_id AND d.approved_ai_tool_id = a.approved_ai_tool_id
                    WHERE a.company_id = :empresa AND LOWER(TRIM(a.approval_status)) = 'aprovado'
                      AND a.approval_date <= :hoje
                """;
        var sql = jdbc.sql(consulta + (departamento == null ? "" : " AND d.department_id = :departamento") + ")")
                .param("empresa", empresa).param("hoje", hoje);
        if (departamento != null) sql = sql.param("departamento", departamento);
        return sql.query(Boolean.class).single();
    }

    @Override
    public Optional<Snapshot> consultar(String empresa, LocalDate periodo, Escopo escopo, String id) {
        return porPeriodo("""
                SELECT payload FROM ai_recommendation_snapshots
                WHERE scope_type = :escopo AND scope_id = :id AND publication_id = (SELECT publication_id
                """ + ULTIMA + ")", empresa, periodo).param("escopo", escopo.name()).param("id", id)
                .query(String.class).optional().map(payload -> json.readValue(payload, Snapshot.class));
    }

    @Override
    public int publicar(String empresa, LocalDate periodo, Instant instante, List<Item> itens) {
        var hash = sha256(json.writeValueAsString(itens));
        if (porPeriodo("SELECT content_sha256 " + ULTIMA, empresa, periodo)
                .query(String.class).optional().filter(hash::equals).isPresent()) return 0;

        var chave = new GeneratedKeyHolder();
        porPeriodo("""
                INSERT INTO ai_recommendation_batches (company_id, period, content_sha256, published_at)
                VALUES (:empresa, :periodo, :hash, :agora)
                """, empresa, periodo).param("hash", hash).param("agora", instante.atOffset(ZoneOffset.UTC))
                .update(chave, "publication_id");
        var id = chave.getKey();
        for (var item : itens) {
            jdbc.sql("""
                    INSERT INTO ai_recommendation_snapshots (publication_id, scope_type, scope_id, payload)
                    VALUES (:lote, :escopo, :id, :payload)
                    """).param("lote", id).param("escopo", item.escopo().name()).param("id", item.id())
                    .param("payload", json.writeValueAsString(item.snapshot())).update();
        }
        return itens.size();
    }

    private JdbcClient.StatementSpec porPeriodo(String sql, String empresa, LocalDate periodo) {
        return jdbc.sql(sql).param("empresa", empresa).param("periodo", periodo);
    }

    private static String sha256(String conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(conteudo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
