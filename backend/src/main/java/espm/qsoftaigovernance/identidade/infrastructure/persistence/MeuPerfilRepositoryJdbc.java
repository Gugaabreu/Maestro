package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.UsuarioNaoEncontradoException;
import espm.qsoftaigovernance.identidade.application.spi.MeuPerfilRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class MeuPerfilRepositoryJdbc implements MeuPerfilRepository {

    private static final String CONSULTA = """
            SELECT u.user_id, u.full_name, u.preferred_name, u.avatar_data_url,
                   u.email_normalized, u.company_id, c.company_name,
                   e.department_id, d.department_name,
                   j.job_role_name AS job_role,
                   e.seniority, e.hire_date, e.cost_center,
                   COALESCE(NULLIF(m.preferred_name, ''), m.full_name) AS manager_name,
                   u.access_role, u.active, u.password_hash,
                   (SELECT MAX(a.occurred_at)
                      FROM authentication_login_events a
                     WHERE a.user_id = u.user_id
                       AND a.event_type = 'LOGIN' AND a.result = 'SUCCESS') AS last_access
              FROM auth_users u
              LEFT JOIN companies c ON c.company_id = u.company_id
              LEFT JOIN employees e ON e.employee_id = u.user_id AND e.company_id = u.company_id
              LEFT JOIN departments d ON d.department_id = e.department_id AND d.company_id = e.company_id
              LEFT JOIN job_roles j ON j.job_role_id = e.job_role_id AND j.company_id = e.company_id
              LEFT JOIN auth_users m ON m.user_id = d.manager_user_id AND m.company_id = d.company_id
             WHERE u.user_id = :usuarioId
            """;

    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;

    public MeuPerfilRepositoryJdbc(JdbcClient jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public Optional<PerfilPersistido> consultar(String usuarioId) {
        return jdbc.sql(CONSULTA).param("usuarioId", usuarioId)
                .query(MeuPerfilRepositoryJdbc::mapear).optional();
    }

    @Override
    public GerenciarMeuPerfilUseCase.Perfil atualizarApresentacao(
            String usuarioId, String nomePreferencia, String avatarDataUrl
    ) {
        var alterados = jdbc.sql("""
                UPDATE auth_users
                   SET preferred_name = :nomePreferencia, avatar_data_url = :avatarDataUrl
                 WHERE user_id = :usuarioId
                """)
                .param("nomePreferencia", nomePreferencia)
                .param("avatarDataUrl", avatarDataUrl)
                .param("usuarioId", usuarioId)
                .update();
        if (alterados == 0) throw new UsuarioNaoEncontradoException();
        return consultar(usuarioId).orElseThrow(UsuarioNaoEncontradoException::new).perfil();
    }

    @Override
    public void alterarSenha(String usuarioId, String novaSenha, Instant revogadoEm) {
        var alterados = jdbc.sql("UPDATE auth_users SET password_hash = :hash WHERE user_id = :usuarioId")
                .param("hash", passwordEncoder.encode(novaSenha))
                .param("usuarioId", usuarioId)
                .update();
        if (alterados == 0) throw new UsuarioNaoEncontradoException();
        jdbc.sql("""
                UPDATE refresh_tokens SET revoked_at = :revogadoEm
                 WHERE user_id = :usuarioId AND revoked_at IS NULL
                """)
                .param("revogadoEm", Timestamp.from(revogadoEm))
                .param("usuarioId", usuarioId)
                .update();
    }

    private static PerfilPersistido mapear(ResultSet rs, int linha) throws SQLException {
        var ultimoAcesso = rs.getTimestamp("last_access");
        var perfil = new GerenciarMeuPerfilUseCase.Perfil(
                rs.getString("user_id"), rs.getString("full_name"), rs.getString("preferred_name"),
                rs.getString("avatar_data_url"), rs.getString("email_normalized"),
                rs.getString("company_id"), rs.getString("company_name"),
                rs.getString("department_id"), rs.getString("department_name"),
                rs.getString("job_role"), rs.getString("seniority"), rs.getObject("hire_date", java.time.LocalDate.class),
                rs.getString("cost_center"), rs.getString("manager_name"),
                PapelAcesso.valueOf(rs.getString("access_role")), rs.getBoolean("active"),
                ultimoAcesso == null ? null : ultimoAcesso.toInstant()
        );
        return new PerfilPersistido(perfil, rs.getString("password_hash"));
    }
}
