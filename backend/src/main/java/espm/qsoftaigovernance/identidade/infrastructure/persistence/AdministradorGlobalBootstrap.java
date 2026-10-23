package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Provisiona uma única conta administrativa global quando as variáveis de bootstrap são fornecidas. */
@Component
public class AdministradorGlobalBootstrap implements ApplicationRunner {

    private static final int MIN_SENHA_BYTES = 12;
    private static final int MAX_SENHA_BYTES = 72;
    private static final String ID_PADRAO = "PLATFORM-BOOTSTRAP";

    private final UsuarioAutenticacaoSpringDataRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;
    private final String emailConfigurado;
    private final String senhaConfigurada;
    private final String idConfigurado;

    public AdministradorGlobalBootstrap(
            UsuarioAutenticacaoSpringDataRepository usuarios,
            PasswordEncoder passwordEncoder,
            Validator validator,
            @Value("${auth.bootstrap-admin.email:}") String emailConfigurado,
            @Value("${auth.bootstrap-admin.password:}") String senhaConfigurada,
            @Value("${auth.bootstrap-admin.id:" + ID_PADRAO + "}") String idConfigurado
    ) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
        this.emailConfigurado = emailConfigurado;
        this.senhaConfigurada = senhaConfigurada;
        this.idConfigurado = idConfigurado;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (emailConfigurado.isBlank() && senhaConfigurada.isBlank()) {
            return;
        }

        var email = emailConfigurado.strip().toLowerCase(Locale.ROOT);
        var entrada = new EntradaBootstrap(email, senhaConfigurada);
        var senhaBytes = senhaConfigurada.getBytes(StandardCharsets.UTF_8).length;
        if (!validator.validate(entrada).isEmpty()
                || senhaBytes < MIN_SENHA_BYTES || senhaBytes > MAX_SENHA_BYTES) {
            throw new IllegalStateException(
                    "Credenciais do administrador global inválidas; use e-mail válido e senha entre 12 e 72 bytes"
            );
        }

        usuarios.findByEmailNormalizado(email).ifPresentOrElse(usuario -> {
            if (usuario.getPapel() != PapelAcesso.PLATFORM_ADMIN || usuario.getEmpresaId() != null) {
                throw new IllegalStateException("O e-mail de bootstrap já pertence a uma conta não global");
            }
        }, () -> usuarios.save(new UsuarioAutenticacaoJpaEntity(
                idConfigurado,
                null,
                "Administrador global",
                email,
                passwordEncoder.encode(senhaConfigurada),
                true,
                PapelAcesso.PLATFORM_ADMIN
        )));
    }

    private record EntradaBootstrap(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank String senha
    ) {
    }
}
