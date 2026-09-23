package espm.qsoftaigovernance.gatewayia.infrastructure.persistence;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.gatewayia.application.RegistradorAlertaGovernanca;
import espm.qsoftaigovernance.gatewayia.domain.SolicitacaoIa;
import org.springframework.jdbc.core.JdbcTemplate;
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

    public AlertaGovernancaJdbcService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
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
        jdbc.update("""
                INSERT INTO ai_governance_alerts (alert_id, company_id, user_id, policy_id,
                    occurred_at, category, rule_description, ai_tool_id, model_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), contexto.tenantId(), contexto.usuarioId(), politicaId,
                Timestamp.from(clock.instant()), categoria, regra,
                solicitacao.ferramentaId(), solicitacao.modeloId());
    }
}
