package espm.qsoftaigovernance.metricas;

import espm.qsoftaigovernance.metricas.infrastructure.persistence.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import static espm.qsoftaigovernance.testsupport.CargoFixture.paraEmpresa;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Transactional
class MetricasJpaPersistenceTests {
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    private static final LocalDate DIA = LocalDate.of(2026, 9, 1);
    private static final LocalDateTime DATA = DIA.atTime(12, 30);

    @BeforeEach
    void preparar() {
        jdbc.update("INSERT INTO companies VALUES ('MET-C', 'Metricas', 'TI', 'Pequena', 1)");
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES ('MET-D', 'MET-C', 'TI', 'ti')");
        jdbc.update("INSERT INTO employees (employee_id, company_id, department_id, job_role_id, seniority, hire_date, cost_center, active) VALUES ('MET-E', 'MET-C', 'MET-D', ?, 'Pleno', ?, 'CC', true)", paraEmpresa(jdbc, "MET-C"), DIA);
        jdbc.update("INSERT INTO projects VALUES ('MET-P', 'MET-C', 'Maestro', 'Software', ?, 'ATIVO')", DIA);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void persisteERecarregaTodasAsMetricasComOpcionais(boolean concluido) {
        var build = new BuildJpaEntity("MET-B", "MET-C", "MET-P", DATA, concluido ? "SUCCESS" : "FAILURE", 42, 10, concluido ? 0 : 2);
        var deploy = new DeploymentJpaEntity("MET-DEP", "MET-C", "MET-P", DATA, "HOMOLOG", "SUCCESS");
        var issue = new IssueJpaEntity("MET-I", "MET-C", "MET-P", "MET-E", "BUG", "ALTA", DATA, concluido ? DATA.plusDays(1) : null, concluido ? "CLOSED" : "OPEN");
        var pr = new PullRequestJpaEntity("MET-PR", "MET-C", "MET-P", "MET-E", DATA, concluido ? DATA.plusHours(2) : null, concluido ? "MERGED" : "OPEN", 4, 20, 3, new BigDecimal("2.50"));
        var treino = new TreinamentoJpaEntity("MET-T", "MET-E", "MET-C", "IA segura", "Governanca", DIA, concluido ? DIA.plusDays(2) : null, concluido ? "DONE" : "IN_PROGRESS", concluido ? new BigDecimal("85.25") : null, new BigDecimal("4.50"));
        for (Object entidade : new Object[]{build, deploy, issue, pr, treino}) em.persist(entidade);
        em.flush();
        em.clear();
        assertThat(em.find(BuildJpaEntity.class, "MET-B")).usingRecursiveComparison().isEqualTo(build);
        assertThat(em.find(DeploymentJpaEntity.class, "MET-DEP")).usingRecursiveComparison().isEqualTo(deploy);
        assertThat(em.find(IssueJpaEntity.class, "MET-I")).usingRecursiveComparison().isEqualTo(issue);
        assertThat(em.find(PullRequestJpaEntity.class, "MET-PR")).usingRecursiveComparison().isEqualTo(pr);
        assertThat(em.find(TreinamentoJpaEntity.class, "MET-T")).usingRecursiveComparison().isEqualTo(treino);
        // Validate the public read contract against the reloaded database values.
        assertThat(em.find(BuildJpaEntity.class, "MET-B")).extracting("id", "empresaId", "projetoId", "ocorridoEm", "status", "duracaoSegundos", "testesExecutados", "testesComFalha")
                .containsExactly("MET-B", "MET-C", "MET-P", DATA, build.getStatus(), 42, 10, concluido ? 0 : 2);
        assertThat(em.find(DeploymentJpaEntity.class, "MET-DEP")).extracting("id", "empresaId", "projetoId", "ocorridoEm", "ambiente", "status")
                .containsExactly("MET-DEP", "MET-C", "MET-P", DATA, "HOMOLOG", "SUCCESS");
        assertThat(em.find(IssueJpaEntity.class, "MET-I")).extracting("id", "empresaId", "projetoId", "colaboradorId", "tipo", "prioridade", "criadaEm", "fechadaEm", "status")
                .containsExactly("MET-I", "MET-C", "MET-P", "MET-E", "BUG", "ALTA", DATA, concluido ? DATA.plusDays(1) : null, concluido ? "CLOSED" : "OPEN");
        assertThat(em.find(PullRequestJpaEntity.class, "MET-PR")).extracting("id", "empresaId", "projetoId", "colaboradorId", "criadaEm", "integradaEm", "status", "arquivosAlterados", "adicoes", "remocoes", "quantidadeRevisoes")
                .containsExactly("MET-PR", "MET-C", "MET-P", "MET-E", DATA, concluido ? DATA.plusHours(2) : null, concluido ? "MERGED" : "OPEN", 4, 20, 3, new BigDecimal("2.50"));
        assertThat(em.find(TreinamentoJpaEntity.class, "MET-T")).extracting("id", "colaboradorId", "empresaId", "nomeCurso", "categoriaCurso", "dataInscricao", "dataConclusao", "statusConclusao", "nota", "duracaoHoras")
                .containsExactly("MET-T", "MET-E", "MET-C", "IA segura", "Governanca", DIA, concluido ? DIA.plusDays(2) : null, concluido ? "DONE" : "IN_PROGRESS", concluido ? new BigDecimal("85.25") : null, new BigDecimal("4.50"));
    }
}
