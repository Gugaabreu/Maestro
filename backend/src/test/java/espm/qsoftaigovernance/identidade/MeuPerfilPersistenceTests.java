package espm.qsoftaigovernance.identidade;

import espm.qsoftaigovernance.identidade.application.AdministrarUsuarioUseCase;
import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.application.SenhaAtualIncorretaException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:qsoft_profile_test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "auth.bootstrap-admin.email=admin.profile@example.com",
        "auth.bootstrap-admin.password=senha-global-segura"
})
@ActiveProfiles("test")
class MeuPerfilPersistenceTests {

    private static final String AVATAR = "data:image/png;base64,iVBORw0KGgo=";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private AdministrarUsuarioUseCase usuarios;
    @Autowired private GerenciarMeuPerfilUseCase perfil;
    private String sufixo;

    @BeforeEach
    void preparar() {
        sufixo = UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("INSERT INTO companies (company_id, company_name, industry, company_size, employee_count) VALUES (?, ?, ?, ?, ?)", empresaId(), "Empresa Perfil", "Tecnologia", "Média", 1);
        jdbc.update("INSERT INTO departments (department_id, company_id, department_name, department_name_normalized) VALUES (?, ?, ?, ?)", departamentoId(), empresaId(), "Produto", "produto");
        jdbc.update("INSERT INTO job_roles (job_role_id, company_id, job_role_name, job_role_name_normalized) VALUES (?, ?, ?, ?)", cargoId(), empresaId(), "Analista", "analista");
        usuarios.cadastrar(new AdministrarUsuarioUseCase.CadastrarUsuario(
                usuarioId(), empresaId(), departamentoId(), cargoId(), "Pleno", LocalDate.of(2025, 3, 10),
                "CC-PROD", "Nome Oficial", email(), "senha-atual-segura", PapelAcesso.COLLABORATOR, true
        ));
    }

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM refresh_tokens WHERE user_id = ?", usuarioId());
        jdbc.update("DELETE FROM auth_users WHERE user_id = ?", usuarioId());
        jdbc.update("DELETE FROM employees WHERE employee_id = ?", usuarioId());
        jdbc.update("DELETE FROM job_roles WHERE job_role_id = ?", cargoId());
        jdbc.update("DELETE FROM departments WHERE department_id = ?", departamentoId());
        jdbc.update("DELETE FROM companies WHERE company_id = ?", empresaId());
    }

    @Test
    void consultaAtualizaApresentacaoETrocaSenhaComDadosPersistidos() {
        jdbc.update("UPDATE job_roles SET job_role_name = ?, job_role_name_normalized = ? WHERE job_role_id = ?",
                "Analista Atualizada", "analista atualizada", cargoId());
        var inicial = perfil.consultar(usuarioId());
        assertThat(inicial.nomeCompleto()).isEqualTo("Nome Oficial");
        assertThat(inicial.empresaNome()).isEqualTo("Empresa Perfil");
        assertThat(inicial.departamentoNome()).isEqualTo("Produto");
        assertThat(inicial.cargo()).isEqualTo("Analista Atualizada");
        assertThat(inicial.senioridade()).isEqualTo("Pleno");
        assertThat(inicial.centroCusto()).isEqualTo("CC-PROD");

        var atualizado = perfil.atualizarApresentacao(
                usuarioId(), new GerenciarMeuPerfilUseCase.AtualizarApresentacao("Nome Preferido", AVATAR)
        );
        assertThat(atualizado.nomePreferencia()).isEqualTo("Nome Preferido");
        assertThat(atualizado.avatarDataUrl()).isEqualTo(AVATAR);

        var semPersonalizacao = perfil.atualizarApresentacao(
                usuarioId(), new GerenciarMeuPerfilUseCase.AtualizarApresentacao(null, null)
        );
        assertThat(semPersonalizacao.nomePreferencia()).isNull();
        assertThat(semPersonalizacao.avatarDataUrl()).isNull();

        var tokenId = UUID.randomUUID();
        jdbc.update("INSERT INTO refresh_tokens (refresh_token_id, user_id, token_hash, created_at, expires_at) VALUES (?, ?, ?, ?, ?)",
                tokenId, usuarioId(), UUID.randomUUID().toString().replace("-", ""),
                OffsetDateTime.now(), OffsetDateTime.now().plusDays(1));
        var hashAnterior = jdbc.queryForObject("SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId());

        perfil.alterarSenha(usuarioId(), new GerenciarMeuPerfilUseCase.AlterarSenha(
                "senha-atual-segura", "nova-senha-bem-segura"
        ));

        assertThat(jdbc.queryForObject("SELECT password_hash FROM auth_users WHERE user_id = ?", String.class, usuarioId()))
                .isNotEqualTo(hashAnterior).startsWith("$2");
        assertThat(jdbc.queryForObject("SELECT revoked_at FROM refresh_tokens WHERE refresh_token_id = ?", OffsetDateTime.class, tokenId))
                .isNotNull();
    }

    @Test
    void rejeitaSenhaAtualIncorreta() {
        assertThatThrownBy(() -> perfil.alterarSenha(usuarioId(), new GerenciarMeuPerfilUseCase.AlterarSenha(
                "senha-atual-errada", "nova-senha-bem-segura"
        ))).isInstanceOf(SenhaAtualIncorretaException.class);
    }

    private String empresaId() { return "EMP-" + sufixo; }
    private String departamentoId() { return "DEP-" + sufixo; }
    private String cargoId() { return "CAR-" + sufixo; }
    private String usuarioId() { return "USR-" + sufixo; }
    private String email() { return "perfil." + sufixo + "@example.com"; }
}
