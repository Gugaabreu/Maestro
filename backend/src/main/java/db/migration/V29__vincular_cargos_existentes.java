package db.migration;

import espm.qsoftaigovernance.organizacao.domain.NormalizacaoNomeOrganizacional;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Vincula os cargos legados ao catálogo, preservando o texto original para conferência. */
public class V29__vincular_cargos_existentes extends BaseJavaMigration {
    private record Colaborador(String id, String empresa, String cargo) {}

    @Override
    public void migrate(Context context) throws SQLException {
        Connection db = context.getConnection();
        List<Colaborador> colaboradores = new ArrayList<>();
        try (var query = db.prepareStatement("SELECT employee_id, company_id, job_role FROM employees WHERE job_role_id IS NULL ORDER BY company_id, employee_id");
             var rows = query.executeQuery()) {
            while (rows.next()) {
                var nome = rows.getString(3);
                if (nome == null || NormalizacaoNomeOrganizacional.normalizar(nome).isEmpty()) {
                    throw new SQLException("Colaborador sem cargo válido: " + rows.getString(1));
                }
                colaboradores.add(new Colaborador(rows.getString(1), rows.getString(2), nome));
            }
        }

        try (var consultar = db.prepareStatement("SELECT job_role_id FROM job_roles WHERE company_id = ? AND job_role_name_normalized = ?");
             var inserir = db.prepareStatement("INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES (?, ?, ?, ?)");
             var vincular = db.prepareStatement("UPDATE employees SET job_role_id = ? WHERE company_id = ? AND employee_id = ? AND job_role_id IS NULL")) {
            for (var colaborador : colaboradores) {
                var normalizado = NormalizacaoNomeOrganizacional.normalizar(colaborador.cargo());
                consultar.setString(1, colaborador.empresa());
                consultar.setString(2, normalizado);
                String cargoId;
                try (var result = consultar.executeQuery()) {
                    cargoId = result.next() ? result.getString(1) : null;
                }
                if (cargoId == null) {
                    cargoId = UUID.randomUUID().toString();
                    inserir.setString(1, cargoId);
                    inserir.setString(2, colaborador.empresa());
                    inserir.setString(3, NormalizacaoNomeOrganizacional.removerEspacosDeBorda(colaborador.cargo()));
                    inserir.setString(4, normalizado);
                    inserir.executeUpdate();
                }
                vincular.setString(1, cargoId);
                vincular.setString(2, colaborador.empresa());
                vincular.setString(3, colaborador.id());
                if (vincular.executeUpdate() != 1) throw new SQLException("Não foi possível vincular o colaborador " + colaborador.id());
            }
        }
    }
}
