package espm.qsoftaigovernance.governanca;

import espm.qsoftaigovernance.gatewayia.application.ContextoUsoIa;
import espm.qsoftaigovernance.governanca.application.PaginaConsumoIa;
import espm.qsoftaigovernance.governanca.application.spi.PaginaRegistroConsumoIa;
import espm.qsoftaigovernance.governanca.application.ConsumoIaDetalhe;
import espm.qsoftaigovernance.governanca.domain.RegistroConsumoIa;
import espm.qsoftaigovernance.identidade.application.GerenciarMeuPerfilUseCase.Perfil;
import espm.qsoftaigovernance.identidade.application.PapelAcesso;
import espm.qsoftaigovernance.identidade.infrastructure.security.JwtProperties;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResidualValueObjectBranchTests {

    private static final String SEGREDO = "12345678901234567890123456789012";

    @Test
    void paginaDeAplicacaoValidaZeroELimitesERejeitaMetadadosIncoerentes() {
        assertThat(new PaginaConsumoIa(List.of(), 0, 20, 0, 0).totalPaginas()).isZero();

        assertThatThrownBy(() -> new PaginaConsumoIa(null, 0, 1, 0, 0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PaginaConsumoIa(List.of(), -1, 1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaConsumoIa(List.of(), 0, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaConsumoIa(List.of(), 0, 1, -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaConsumoIa(List.of(), 0, 2, 3, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaConsumoIa(
                List.of(org.mockito.Mockito.mock(ConsumoIaDetalhe.class),
                        org.mockito.Mockito.mock(ConsumoIaDetalhe.class)), 0, 1, 2, 2
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void paginaDePersistenciaValidaZeroELimitesERejeitaMetadadosIncoerentes() {
        assertThat(new PaginaRegistroConsumoIa(List.of(), 0, 20, 0, 0).totalPaginas()).isZero();

        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(null, 0, 1, 0, 0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(List.of(), -1, 1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(List.of(), 0, 0, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(List.of(), 0, 1, -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(List.of(), 0, 2, 3, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaRegistroConsumoIa(
                List.of(org.mockito.Mockito.mock(RegistroConsumoIa.class),
                        org.mockito.Mockito.mock(RegistroConsumoIa.class)), 0, 1, 2, 2
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void contextoDeUsoNormalizaIdentificadoresERejeitaEntradasInvalidas() {
        var contexto = new ContextoUsoIa(" empresa ", " usuario ", null);
        assertThat(contexto.tenantId()).isEqualTo("empresa");
        assertThat(contexto.usuarioId()).isEqualTo("usuario");

        assertThatThrownBy(() -> new ContextoUsoIa(null, "usuario", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContextoUsoIa("empresa", " ", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContextoUsoIa("x".repeat(65), "usuario", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContextoUsoIa("empresa", "usu\0ario", null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void perfilEscolheNomeCompletoQuandoPreferenciaAusente() {
        assertThat(perfil(null).nomeExibicao()).isEqualTo("Nome Completo");
        assertThat(perfil(" ").nomeExibicao()).isEqualTo("Nome Completo");
        assertThat(perfil("Nome Preferido").nomeExibicao()).isEqualTo("Nome Preferido");
    }

    @Test
    void propriedadesJwtAceitamDuracoesPositivasERejeitamCadaLimite() {
        var valido = new JwtProperties(SEGREDO, "maestro", Duration.ofMinutes(5), Duration.ofDays(1));
        assertThat(valido.issuer()).isEqualTo("maestro");

        assertThatThrownBy(() -> new JwtProperties(null, "maestro", Duration.ofMinutes(1), Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties("curto", "maestro", Duration.ofMinutes(1), Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, null, Duration.ofMinutes(1), Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, " ", Duration.ofMinutes(1), Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, "maestro", null, Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, "maestro", Duration.ZERO, Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, "maestro", Duration.ofSeconds(-1), Duration.ofDays(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtProperties(SEGREDO, "maestro", Duration.ofMinutes(1), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Perfil perfil(String nomePreferencia) {
        return new Perfil(
                "usuario", "Nome Completo", nomePreferencia, null, "pessoa@example.com",
                "empresa", "Empresa", "departamento", "Departamento", "Cargo", "Pleno",
                LocalDate.of(2025, 1, 1), "CC-1", "Gerente", PapelAcesso.COLLABORATOR,
                true, Instant.parse("2026-01-01T00:00:00Z")
        );
    }
}
