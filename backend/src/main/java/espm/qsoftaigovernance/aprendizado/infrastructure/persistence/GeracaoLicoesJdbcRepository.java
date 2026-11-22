package espm.qsoftaigovernance.aprendizado.infrastructure.persistence;

import espm.qsoftaigovernance.aprendizado.application.GerarLicoesUseCase.Par;
import espm.qsoftaigovernance.aprendizado.application.spi.GeracaoLicoesRepository;
import espm.qsoftaigovernance.aprendizado.application.spi.GeradorLicao;
import espm.qsoftaigovernance.aprendizado.domain.Rubrica;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
public class GeracaoLicoesJdbcRepository implements GeracaoLicoesRepository {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    public GeracaoLicoesJdbcRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public Optional<Fonte> buscarFonte(Par par) {
        return jdbc.sql("""
                SELECT c.lesson_id, c.technique_id, c.corpus_version,
                       c.theory, c.concept, c.practice, c.challenge_statement, t.rubric,
                       EXISTS (SELECT 1 FROM learning_lessons g
                               WHERE g.technique_id = c.technique_id AND g.corpus_version = c.corpus_version
                                 AND g.role = c.role AND g.origin = 'GERADA') AS tem_variante
                FROM learning_lessons c
                JOIN learning_techniques t ON t.technique_id = c.technique_id AND t.corpus_version = c.corpus_version
                WHERE t.code = :codigo AND t.active = TRUE AND c.role = :perfil AND c.origin = 'CURADA'
                """).param("codigo", par.codigoTecnica()).param("perfil", par.perfil())
                .query((rs, numero) -> fonte(rs, par)).optional();
    }

    @Override
    @Transactional
    public Publicacao publicar(Fonte fonte, GeradorLicao.Resultado variante, Instant geradaEm) {
        boolean ativa = jdbc.sql("""
                SELECT technique_id FROM learning_techniques
                WHERE technique_id = :id AND corpus_version = :versao AND active = TRUE
                FOR UPDATE
                """).param("id", fonte.tecnicaId()).param("versao", fonte.versao()).query(UUID.class)
                .optional().isPresent();
        if (!ativa) {
            return Publicacao.FONTE_INDISPONIVEL;
        }
        var atual = buscarFonte(fonte.par()).filter(candidata -> candidata.licaoId().equals(fonte.licaoId()));
        if (atual.isEmpty()) {
            return Publicacao.FONTE_INDISPONIVEL;
        }
        if (atual.orElseThrow().temVariante()) {
            return Publicacao.JA_PUBLICADA;
        }
        inserirVariante(fonte, variante, geradaEm);
        return Publicacao.INSERIDA;
    }

    private void inserirVariante(Fonte fonte, GeradorLicao.Resultado variante, Instant geradaEm) {
        jdbc.sql("""
                INSERT INTO learning_lessons
                    (lesson_id, technique_id, role, theory, concept, practice, challenge_statement, corpus_version,
                     origin, model, trace_id, generated_at)
                VALUES (:id, :tecnica, :perfil, :teoria, :conceito, :pratica, :desafio, :versao,
                        'GERADA', :modelo, :trace, :instante)
                """).param("id", UUID.randomUUID()).param("tecnica", fonte.tecnicaId())
                .param("perfil", fonte.par().perfil()).param("versao", fonte.versao())
                .param("teoria", variante.teoria()).param("conceito", variante.conceito())
                .param("pratica", variante.pratica()).param("desafio", variante.desafio())
                .param("modelo", variante.modelo()).param("trace", variante.traceId())
                .param("instante", OffsetDateTime.ofInstant(geradaEm, ZoneOffset.UTC)).update();
    }

    private Fonte fonte(ResultSet rs, Par par) throws SQLException {
        var serializada = json.readTree(rs.getString("rubric"));
        var rubrica = json.treeToValue(serializada.isString() ? json.readTree(serializada.asString()) : serializada,
                Rubrica.class);
        var mestra = new GeradorLicao.LicaoMestra(rs.getString("theory"), rs.getString("concept"),
                rs.getString("practice"), rs.getString("challenge_statement"),
                rubrica.marcadoresObrigatorios(), rubrica.termosChave());
        return new Fonte(rs.getObject("lesson_id", UUID.class), rs.getObject("technique_id", UUID.class),
                rs.getString("corpus_version"), par, mestra, rubrica, rs.getBoolean("tem_variante"));
    }
}
