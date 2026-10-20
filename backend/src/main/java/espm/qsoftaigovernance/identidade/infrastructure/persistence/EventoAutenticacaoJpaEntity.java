package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.ResultadoEvento;
import espm.qsoftaigovernance.identidade.application.ConsultarAuditoriaAutenticacaoUseCase.TipoEvento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Evento técnico de autenticação, sem senhas, tokens ou segredos. */
@Entity
@Table(name = "authentication_login_events")
public class EventoAutenticacaoJpaEntity {

    @Id
    @Column(name = "login_event_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", updatable = false, length = 64)
    private String usuarioId;

    @Column(name = "company_id", updatable = false, length = 64)
    private String tenantId;

    @Column(name = "target_company_id", updatable = false, length = 64)
    private String empresaAlvoId;

    @Column(name = "email_normalized", updatable = false, length = 320)
    private String emailNormalizado;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false, length = 32)
    private TipoEvento tipo;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, updatable = false, length = 16)
    private ResultadoEvento resultado;

    @Column(name = "origin", nullable = false, updatable = false, length = 128)
    private String origem;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant ocorridoEm;

    protected EventoAutenticacaoJpaEntity() {
    }

    public EventoAutenticacaoJpaEntity(
            UUID id,
            String usuarioId,
            String tenantId,
            String empresaAlvoId,
            String emailNormalizado,
            TipoEvento tipo,
            ResultadoEvento resultado,
            String origem,
            Instant ocorridoEm
    ) {
        this.id = id;
        this.usuarioId = usuarioId;
        this.tenantId = tenantId;
        this.empresaAlvoId = empresaAlvoId;
        this.emailNormalizado = emailNormalizado;
        this.tipo = tipo;
        this.resultado = resultado;
        this.origem = origem;
        this.ocorridoEm = ocorridoEm;
    }

    public UUID getId() {
        return id;
    }

    public String getUsuarioId() {
        return usuarioId;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getEmpresaAlvoId() {
        return empresaAlvoId;
    }

    public String getEmailNormalizado() {
        return emailNormalizado;
    }

    public TipoEvento getTipo() {
        return tipo;
    }

    public ResultadoEvento getResultado() {
        return resultado;
    }

    public String getOrigem() {
        return origem;
    }

    public Instant getOcorridoEm() {
        return ocorridoEm;
    }
}
