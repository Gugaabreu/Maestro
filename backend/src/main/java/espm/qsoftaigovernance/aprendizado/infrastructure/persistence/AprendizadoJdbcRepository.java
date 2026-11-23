package espm.qsoftaigovernance.aprendizado.infrastructure.persistence;

import espm.qsoftaigovernance.aprendizado.application.spi.AprendizadoRepository;
import espm.qsoftaigovernance.aprendizado.domain.Oferta;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AprendizadoJdbcRepository implements AprendizadoRepository {
    private static final String COLUNAS_LICAO = """
            l.lesson_id, t.technique_id, t.code, t.title, t.target_duration_seconds,
            l.theory, l.concept, l.practice, l.challenge_statement, l.origin, t.rubric
            """;
    private static final String OFERTAS = "SELECT o.offer_id, o.rule_id, o.state, o.offered_at, o.period, "
            + COLUNAS_LICAO + """
            FROM learning_offers o
              JOIN learning_lessons l ON l.lesson_id = o.lesson_id
              JOIN learning_techniques t ON t.technique_id = l.technique_id
            WHERE o.company_id = :empresa AND o.employee_id = :funcionario
            """;
    private static final String COLUNAS_REGRA = "rule_id, technique_id, trigger_type, active, window_days, conditions";
    private static final TypeReference<List<String>> LISTA_TEXTO = new TypeReference<>() { };
    private static final TypeReference<List<Condicao>> LISTA_CONDICAO = new TypeReference<>() { };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public AprendizadoJdbcRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<Licao> catalogo(String papel) {
        var publicadas = jdbc.sql("SELECT " + COLUNAS_LICAO + """
                , t.target_roles FROM learning_lessons l
                JOIN learning_techniques t ON t.technique_id = l.technique_id
                WHERE t.active = TRUE AND l.role = :papel
                  AND (t.lesson_type = 'PROMPTS' OR :papel <> 'COLLABORATOR')
                  AND l.corpus_version = t.corpus_version
                ORDER BY t.code, t.corpus_version DESC, CASE WHEN l.origin = 'GERADA' THEN 0 ELSE 1 END
                """).param("papel", papel)
                .query((rs, numero) -> new Variante(licao(rs), json.readValue(jsonOriginal(rs, "target_roles"), LISTA_TEXTO)))
                .list();
        var porTecnica = new LinkedHashMap<String, Licao>();
        for (var variante : publicadas) {
            var licao = variante.licao();
            if (variante.papeis().contains(papel) && licao.rubrica().compativelCom(licao.desafio())) {
                porTecnica.putIfAbsent(licao.codigo(), licao);
            }
        }
        return List.copyOf(porTecnica.values());
    }

    @Override
    public Optional<String> politica(UUID tecnicaId, String empresaId) {
        return jdbc.sql("""
                SELECT c.content FROM learning_corpus_entries c
                JOIN learning_techniques t ON t.technique_id = c.technique_id AND t.corpus_version = c.corpus_version
                WHERE c.technique_id = :tecnica AND c.entry_type = 'POLITICA'
                  AND (c.company_id = :empresa OR c.company_id IS NULL)
                ORDER BY CASE WHEN c.company_id IS NULL THEN 1 ELSE 0 END
                LIMIT 1
                """).param("tecnica", tecnicaId).param("empresa", empresaId).query(String.class).optional();
    }

    @Override
    public List<Regra> regras(String empresaId) {
        var configuradas = jdbc.sql("SELECT " + COLUNAS_REGRA + """
                , precedence FROM learning_trigger_rules WHERE company_id = :empresa OR company_id IS NULL
                ORDER BY CASE WHEN company_id IS NULL THEN 1 ELSE 0 END, precedence DESC, rule_id
                """).param("empresa", empresaId).query((rs, numero) -> regra(rs)).list();
        var porTecnica = new LinkedHashMap<UUID, Regra>();
        configuradas.forEach(regra -> porTecnica.putIfAbsent(regra.tecnicaId(), regra));
        return porTecnica.values().stream().filter(Regra::ativa).toList();
    }

    @Override
    public Optional<Regra> regraDaOferta(UUID regraId) {
        return jdbc.sql("SELECT " + COLUNAS_REGRA + """
                , precedence FROM learning_trigger_rules WHERE rule_id = :id
                """).param("id", regraId).query((rs, numero) -> regra(rs)).optional();
    }

    @Override
    public List<Publicacao> ofertas(Pessoa pessoa) {
        return escopo(jdbc.sql(OFERTAS + " ORDER BY o.offered_at DESC, o.offer_id"), pessoa)
                .query((rs, numero) -> publicacao(rs)).list();
    }

    @Override
    public Optional<Publicacao> buscar(Pessoa pessoa, UUID id) {
        return escopo(jdbc.sql(OFERTAS + " AND o.offer_id = :id"), pessoa).param("id", id)
                .query((rs, numero) -> publicacao(rs)).optional();
    }

    @Override
    public void bloquearLicao(UUID tecnicaId) {
        jdbc.sql("SELECT technique_id FROM learning_techniques WHERE technique_id = :id FOR UPDATE")
                .param("id", tecnicaId).query(UUID.class).single();
    }

    @Override
    public boolean bloquearOferta(Pessoa pessoa, UUID id) {
        return escopo(jdbc.sql("""
                SELECT offer_id FROM learning_offers WHERE company_id = :empresa AND employee_id = :funcionario
                  AND offer_id = :id FOR UPDATE
                """), pessoa).param("id", id).query(UUID.class).optional().isPresent();
    }

    @Override
    public void inserir(Pessoa pessoa, Oferta oferta) {
        escopo(jdbc.sql("""
                INSERT INTO learning_offers (offer_id, company_id, employee_id, lesson_id, rule_id, offered_at, state, period)
                VALUES (:id, :empresa, :funcionario, :licao, :regra, :instante, :estado, :periodo)
                """), pessoa).param("id", oferta.id()).param("licao", oferta.licaoId())
                .param("regra", oferta.regraId()).param("instante", Timestamp.from(oferta.oferecidaEm()))
                .param("estado", oferta.estado().name()).param("periodo", oferta.periodo()).update();
    }

    @Override
    public void atualizarEstado(Pessoa pessoa, UUID ofertaId, Oferta.Estado estado) {
        escopo(jdbc.sql("""
                UPDATE learning_offers SET state = :estado
                WHERE offer_id = :id AND company_id = :empresa AND employee_id = :funcionario
                """), pessoa).param("id", ofertaId).param("estado", estado.name()).update();
    }

    @Override
    public List<Oferta.Passo> passos(UUID ofertaId) {
        return jdbc.sql("SELECT step FROM learning_progress WHERE offer_id = :id").param("id", ofertaId)
                .query(String.class).list().stream().map(Oferta.Passo::valueOf).sorted().toList();
    }

    @Override
    public Instant ultimaInteracao(Oferta oferta) {
        var ultima = jdbc.sql("""
                SELECT MAX(interacao) FROM (
                    SELECT seen_at AS interacao FROM learning_progress WHERE offer_id = :id
                    UNION ALL SELECT evaluated_at FROM learning_challenge_results WHERE offer_id = :id
                ) interacoes
                """).param("id", oferta.id()).query(Timestamp.class).optional();
        return ultima.map(Timestamp::toInstant).orElse(oferta.oferecidaEm());
    }

    @Override
    public List<Tentativa> tentativas(UUID ofertaId) {
        return jdbc.sql("""
                SELECT attempt, idempotency_key, result, criteria_met, criteria_unmet, evaluated_at
                FROM learning_challenge_results WHERE offer_id = :id ORDER BY attempt
                """).param("id", ofertaId).query((rs, numero) -> new Tentativa(rs.getInt("attempt"),
                rs.getString("idempotency_key"), "APROVADO".equals(rs.getString("result")),
                json.readValue(jsonOriginal(rs, "criteria_met"), LISTA_TEXTO),
                json.readValue(jsonOriginal(rs, "criteria_unmet"), LISTA_TEXTO),
                rs.getTimestamp("evaluated_at").toInstant())).list();
    }

    @Override
    public void registrarPasso(UUID ofertaId, Oferta.Passo passo, Instant instante) {
        jdbc.sql("INSERT INTO learning_progress (offer_id, step, seen_at) VALUES (:id, :passo, :instante)")
                .param("id", ofertaId).param("passo", passo.name()).param("instante", Timestamp.from(instante)).update();
    }

    @Override
    public void registrarTentativa(UUID ofertaId, Tentativa tentativa) {
        jdbc.sql("""
                INSERT INTO learning_challenge_results
                    (offer_id, attempt, result, criteria_met, criteria_unmet, evaluated_at, idempotency_key)
                VALUES (:id, :numero, :resultado, CAST(:atendidos AS JSONB), CAST(:naoAtendidos AS JSONB), :instante, :chave)
                """).param("id", ofertaId).param("numero", tentativa.numero())
                .param("resultado", tentativa.aprovada() ? "APROVADO" : "NAO_APROVADO")
                .param("atendidos", json.writeValueAsString(tentativa.atendidos()))
                .param("naoAtendidos", json.writeValueAsString(tentativa.naoAtendidos()))
                .param("instante", Timestamp.from(tentativa.avaliadaEm())).param("chave", tentativa.chave()).update();
    }

    @Override
    public void registrarUtilidade(UUID ofertaId, int nota, Instant instante) {
        var atual = jdbc.sql("SELECT usefulness_score FROM learning_feedback WHERE offer_id = :id")
                .param("id", ofertaId).query(Integer.class).optional();
        if (atual.isEmpty()) {
            jdbc.sql("""
                    INSERT INTO learning_feedback (offer_id, usefulness_score, recorded_at) VALUES (:id, :nota, :instante)
                    """).param("id", ofertaId).param("nota", nota).param("instante", Timestamp.from(instante)).update();
        } else if (atual.get() != nota) {
            jdbc.sql("""
                    UPDATE learning_feedback SET usefulness_score = :nota, recorded_at = :instante WHERE offer_id = :id
                    """).param("id", ofertaId).param("nota", nota).param("instante", Timestamp.from(instante)).update();
        }
    }

    @Override
    public void registrarSnapshot(UUID ofertaId, Map<String, BigDecimal> valores) {
        jdbc.sql("""
                UPDATE learning_offers SET indicator_snapshot = CAST(:valores AS JSONB)
                WHERE offer_id = :id AND indicator_snapshot IS NULL
                """).param("id", ofertaId).param("valores", json.writeValueAsString(valores)).update();
    }

    private Regra regra(ResultSet rs) throws SQLException {
        return new Regra(id(rs, "rule_id"), id(rs, "technique_id"), rs.getString("trigger_type"),
                rs.getBoolean("active"), rs.getInt("precedence"), rs.getObject("window_days", Integer.class),
                json.readValue(jsonOriginal(rs, "conditions"), LISTA_CONDICAO));
    }

    private Publicacao publicacao(ResultSet rs) throws SQLException {
        var oferta = new Oferta(id(rs, "offer_id"), id(rs, "lesson_id"), id(rs, "rule_id"),
                Oferta.Estado.valueOf(rs.getString("state")), rs.getTimestamp("offered_at").toInstant(),
                rs.getString("period"));
        return new Publicacao(oferta, licao(rs));
    }

    private Licao licao(ResultSet rs) throws SQLException {
        return new Licao(id(rs, "lesson_id"), id(rs, "technique_id"), rs.getString("code"), rs.getString("title"),
                rs.getInt("target_duration_seconds"), rs.getString("theory"), rs.getString("concept"),
                rs.getString("practice"), rs.getString("challenge_statement"), rs.getString("origin"),
                json.readValue(jsonOriginal(rs, "rubric"), Rubrica.class));
    }

    private String jsonOriginal(ResultSet rs, String coluna) throws SQLException {
        String bruto = rs.getString(coluna);
        var estrutura = json.readTree(bruto);
        // H2 representa JSON escrito a partir de VARCHAR como uma string JSON.
        return estrutura.isString() ? estrutura.asString() : bruto;
    }

    private static UUID id(ResultSet rs, String coluna) throws SQLException {
        return rs.getObject(coluna, UUID.class);
    }

    private static JdbcClient.StatementSpec escopo(JdbcClient.StatementSpec consulta, Pessoa pessoa) {
        return consulta.param("empresa", pessoa.empresaId()).param("funcionario", pessoa.funcionarioId());
    }

    private record Variante(Licao licao, List<String> papeis) { }
}
