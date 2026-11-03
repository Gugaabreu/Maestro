package espm.qsoftaigovernance.organizacao.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

@Entity
@Table(
        name = "employees",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_employees_tenant_id",
                columnNames = {"company_id", "employee_id"}
        )
)
public class ColaboradorJpaEntity {

    @Id
    @Column(name = "employee_id", nullable = false, updatable = false, length = 64)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private EmpresaJpaEntity empresa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private DepartamentoJpaEntity departamento;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_role_id", nullable = false)
    private CargoJpaEntity cargoReferencia;

    @Column(name = "seniority", nullable = false, length = 50)
    private String senioridade;

    @Column(name = "hire_date", nullable = false)
    private LocalDate dataContratacao;

    @Column(name = "cost_center", length = 100)
    private String centroCusto;

    @Column(name = "active", nullable = false)
    private boolean ativo;

    protected ColaboradorJpaEntity() {
    }

    public ColaboradorJpaEntity(
            String id,
            EmpresaJpaEntity empresa,
            DepartamentoJpaEntity departamento,
            CargoJpaEntity cargo,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
        this.id = id;
        this.empresa = empresa;
        this.departamento = departamento;
        this.cargoReferencia = cargo;
        this.senioridade = senioridade;
        this.dataContratacao = dataContratacao;
        this.centroCusto = centroCusto;
        this.ativo = ativo;
    }

    public String getId() {
        return id;
    }

    public EmpresaJpaEntity getEmpresa() {
        return empresa;
    }

    public DepartamentoJpaEntity getDepartamento() {
        return departamento;
    }

    public CargoJpaEntity getCargoReferencia() {
        return cargoReferencia;
    }

    public String getSenioridade() {
        return senioridade;
    }

    public LocalDate getDataContratacao() {
        return dataContratacao;
    }

    public String getCentroCusto() {
        return centroCusto;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void atualizar(
            DepartamentoJpaEntity departamento,
            CargoJpaEntity cargo,
            String senioridade,
            LocalDate dataContratacao,
            String centroCusto,
            boolean ativo
    ) {
        this.departamento = departamento;
        this.cargoReferencia = cargo;
        this.senioridade = senioridade;
        this.dataContratacao = dataContratacao;
        this.centroCusto = centroCusto;
        this.ativo = ativo;
    }
}
