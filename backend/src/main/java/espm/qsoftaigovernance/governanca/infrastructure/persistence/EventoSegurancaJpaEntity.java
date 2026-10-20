package espm.qsoftaigovernance.governanca.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;

@Entity
@Table(name = "security_events")
public class EventoSegurancaJpaEntity {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false, length = 64)
    private String id;

    @Column(name = "company_id", nullable = false, updatable = false, length = 64)
    private String empresaId;

    @Column(name = "employee_id", nullable = false, updatable = false, length = 64)
    private String colaboradorId;

    @Column(name = "department_id", updatable = false, length = 64)
    private String departamentoId;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime ocorridoEm;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ai_tool_id", nullable = false, updatable = false)
    private FerramentaIaJpaEntity ferramenta;

    @Column(name = "event_type", nullable = false, length = 200)
    private String tipo;

    @Column(name = "severity", nullable = false, length = 50)
    private String severidade;

    @Column(name = "policy_id", nullable = false, length = 100)
    private String politicaId;

    @Column(name = "action_taken", nullable = false, length = 100)
    private String acaoRealizada;

    protected EventoSegurancaJpaEntity() {
    }

    public EventoSegurancaJpaEntity(
            String id,
            String empresaId,
            String colaboradorId,
            String departamentoId,
            LocalDateTime ocorridoEm,
            FerramentaIaJpaEntity ferramenta,
            String tipo,
            String severidade,
            String politicaId,
            String acaoRealizada
    ) {
        this.id = id;
        this.empresaId = empresaId;
        this.colaboradorId = colaboradorId;
        this.departamentoId = Objects.requireNonNull(departamentoId, "departamentoId");
        this.ocorridoEm = ocorridoEm;
        this.ferramenta = ferramenta;
        this.tipo = tipo;
        this.severidade = severidade;
        this.politicaId = politicaId;
        this.acaoRealizada = acaoRealizada;
    }

    public String getId() {
        return id;
    }

    public String getEmpresaId() {
        return empresaId;
    }

    public String getColaboradorId() {
        return colaboradorId;
    }

    public String getDepartamentoId() {
        return departamentoId;
    }

    public LocalDateTime getOcorridoEm() {
        return ocorridoEm;
    }

    public FerramentaIaJpaEntity getFerramenta() {
        return ferramenta;
    }

    public String getTipo() {
        return tipo;
    }

    public String getSeveridade() {
        return severidade;
    }

    public String getPoliticaId() {
        return politicaId;
    }

    public String getAcaoRealizada() {
        return acaoRealizada;
    }
}
