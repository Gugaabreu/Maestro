package espm.qsoftaigovernance.metricas.infrastructure.persistence;

import espm.qsoftaigovernance.metricas.application.ConsultarUsoRecorrente;
import espm.qsoftaigovernance.organizacao.application.NormalizarNomeOrganizacional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;

@Repository
public class UsoRecorrenteRepositoryJdbc implements ConsultarUsoRecorrente {

    private static final String CONSULTA = """
            SELECT u.project_id, u.application, SUM(u.request_count) AS chamadas, COUNT(*) AS registros
            FROM ai_usage_logs u
            JOIN approved_ai_tools a ON a.company_id = u.company_id AND a.ai_tool_id = u.ai_tool_id
            WHERE u.company_id = :empresa
              AND u.occurred_at >= :inicio AND u.occurred_at < :fim
              AND u.request_count > 0
              AND %s
              AND (%s) = 'PERMITIDO'
            GROUP BY u.project_id, u.application
            """.formatted(RegrasMetricasUsoSql.STATUS_SUCESSO, RegrasMetricasUsoSql.REGRA_POLITICA);

    private final JdbcClient jdbc;

    public UsoRecorrenteRepositoryJdbc(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Grupo> consultar(String empresaId, LocalDateTime inicioInclusivo, LocalDateTime fimExclusivo) {
        var gruposBrutos = jdbc.sql(CONSULTA).param("empresa", empresaId)
                .param("inicio", inicioInclusivo).param("fim", fimExclusivo)
                .query((rs, row) -> new Grupo(rs.getString("project_id"), normalizarAplicacao(rs.getString("application")),
                        rs.getLong("chamadas"), rs.getLong("registros")))
                .list();

        var grupos = new HashMap<Contexto, Grupo>();
        for (var grupo : gruposBrutos) {
            var contexto = new Contexto(grupo.projetoId(), grupo.aplicacao());
            grupos.merge(contexto, grupo, (anterior, atual) ->
                    new Grupo(contexto.projetoId(), contexto.aplicacao(), anterior.chamadas() + atual.chamadas(),
                            anterior.registros() + atual.registros()));
        }
        return List.copyOf(grupos.values());
    }

    private static String normalizarAplicacao(String valor) {
        var normalizada = NormalizarNomeOrganizacional.normalizar(valor);
        return normalizada.isEmpty() ? null : normalizada;
    }

    private record Contexto(String projetoId, String aplicacao) {}
}
