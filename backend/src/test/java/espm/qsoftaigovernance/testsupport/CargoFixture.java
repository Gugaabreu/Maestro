package espm.qsoftaigovernance.testsupport;

import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Cria ou reutiliza um cargo de teste pertencente à empresa informada. */
public final class CargoFixture {
    private CargoFixture() {}

    public static String paraEmpresa(JdbcTemplate jdbc, String empresaId) {
        var id = UUID.nameUUIDFromBytes(("cargo-fixture:" + empresaId).getBytes(StandardCharsets.UTF_8)).toString();
        var existente = jdbc.queryForObject("SELECT COUNT(*) FROM job_roles WHERE job_role_id = ?", Integer.class, id);
        if (existente == null || existente == 0) {
            var nome = "Cargo de teste " + id;
            jdbc.update("INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES (?, ?, ?, ?)",
                    id, empresaId, nome, nome.toLowerCase(java.util.Locale.ROOT));
        }
        return id;
    }
}
