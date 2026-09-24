package espm.qsoftaigovernance.gatewayia.infrastructure.persistence;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.RegistradorAlertaGovernanca;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais;
import espm.qsoftaigovernance.governanca.application.MetricasOperacionais.CategoriaAlerta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

@Service
public class AlertaGovernancaJdbcService implements RegistradorAlertaGovernanca {
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final MetricasOperacionais metricas;

    @Autowired
    public AlertaGovernancaJdbcService(JdbcTemplate jdbc, Clock clock, MetricasOperacionais metricas) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.metricas = metricas;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarModeloNaoAutorizado(ContextoUsoIa contexto, SolicitacaoIa solicitacao) {
        registrar(contexto, null, "MODELO_NAO_AUTORIZADO",
                "O modelo ou a ferramenta não está autorizado para o tenant", solicitacao);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarPolitica(ContextoUsoIa contexto, String politicaId, String categoria,
                                  String regra, SolicitacaoIa solicitacao) {
        registrar(contexto, politicaId, categoria, regra, solicitacao);
    }

    private void registrar(ContextoUsoIa contexto, String politicaId, String categoria, String regra,
                           SolicitacaoIa solicitacao) {
        var inseridos = jdbc.update("""
                INSERT INTO ai_governance_alerts (alert_id, company_id, department_id, user_id, policy_id,
                    occurred_at, category, severity, alert_status, rule_description, ai_tool_id, model_id)
                SELECT ?, ?, e.department_id, ?, ?, ?, ?, ?, 'ABERTO', ?, ?, ?
                FROM employees e WHERE e.company_id = ? AND e.employee_id = ?
                """, UUID.randomUUID(), contexto.tenantId(), contexto.usuarioId(), politicaId,
                Timestamp.from(clock.instant()), categoria, severidade(categoria), regra,
                solicitacao.ferramentaId(), solicitacao.modeloId(), contexto.tenantId(), contexto.usuarioId());
        if (inseridos > 0) {
            metricas.registrarAlerta(CategoriaAlerta.valueOf(categoria));
        }
    }

    private static String severidade(String categoria) {
        return switch (categoria) {
            case "LIMITE_TOKENS" -> "MEDIA";
            case "LIMITE_CUSTO", "MODELO_NAO_AUTORIZADO" -> "ALTA";
            case "RISCO_BLOQUEADO" -> "CRITICA";
            default -> throw new IllegalArgumentException("Categoria de alerta desconhecida");
        };
    }
}
