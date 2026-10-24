package espm.qsoftaigovernance.identidade.infrastructure.persistence;

import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AdministradorGlobalBootstrapBranchTests {

    @Test
    void ignoraBootstrapQuandoAsDuasCredenciaisEstaoAusentes() {
        var repository = mock(UsuarioAutenticacaoSpringDataRepository.class);
        service(repository, mock(Validator.class), "", "").run(mock(ApplicationArguments.class));
        verifyNoInteractions(repository);
    }

    @Test
    void rejeitaValidacaoSenhaCurtaELonga() {
        var repository = mock(UsuarioAutenticacaoSpringDataRepository.class);
        var validator = mock(Validator.class);
        when(validator.validate(any())).thenReturn(Collections.emptySet());
        assertThatThrownBy(() -> service(repository, validator, "admin@example.com", "curta")
                .run(mock(ApplicationArguments.class))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service(repository, validator, "admin@example.com", "x".repeat(73))
                .run(mock(ApplicationArguments.class))).isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void rejeitaCredencialComViolacaoBeanValidation() {
        var repository = mock(UsuarioAutenticacaoSpringDataRepository.class);
        var validator = mock(Validator.class);
        when(validator.validate(any())).thenReturn((Set) Set.of(mock(ConstraintViolation.class)));
        assertThatThrownBy(() -> service(repository, validator, "invalido", "senha-segura-123")
                .run(mock(ApplicationArguments.class))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void preservaAdministradorGlobalExistenteERejeitaContaTenant() {
        var repository = mock(UsuarioAutenticacaoSpringDataRepository.class);
        var validator = mock(Validator.class);
        when(validator.validate(any())).thenReturn(Collections.emptySet());
        when(repository.findByEmailNormalizado("admin@example.com"))
                .thenReturn(Optional.of(usuario(null, PapelAcesso.PLATFORM_ADMIN)));
        service(repository, validator, " ADMIN@example.com ", "senha-segura-123")
                .run(mock(ApplicationArguments.class));
        verify(repository, never()).save(any());

        when(repository.findByEmailNormalizado("admin@example.com"))
                .thenReturn(Optional.of(usuario("empresa", PapelAcesso.TENANT_ADMIN)));
        assertThatThrownBy(() -> service(repository, validator, "admin@example.com", "senha-segura-123")
                .run(mock(ApplicationArguments.class))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void criaAdministradorGlobalQuandoEmailAindaNaoExiste() {
        var repository = mock(UsuarioAutenticacaoSpringDataRepository.class);
        var validator = mock(Validator.class);
        when(validator.validate(any())).thenReturn(Collections.emptySet());
        when(repository.findByEmailNormalizado("admin@example.com")).thenReturn(Optional.empty());
        service(repository, validator, "admin@example.com", "senha-segura-123")
                .run(mock(ApplicationArguments.class));
        verify(repository).save(any(UsuarioAutenticacaoJpaEntity.class));
    }

    private static AdministradorGlobalBootstrap service(
            UsuarioAutenticacaoSpringDataRepository repository, Validator validator,
            String email, String senha
    ) {
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode(any())).thenReturn("hash");
        return new AdministradorGlobalBootstrap(repository, encoder, validator, email, senha, "PLATFORM-BOOTSTRAP");
    }

    private static UsuarioAutenticacaoJpaEntity usuario(String empresaId, PapelAcesso papel) {
        return new UsuarioAutenticacaoJpaEntity(
                "usuario", empresaId, "Administrador", "admin@example.com", "hash", true, papel
        );
    }
}
