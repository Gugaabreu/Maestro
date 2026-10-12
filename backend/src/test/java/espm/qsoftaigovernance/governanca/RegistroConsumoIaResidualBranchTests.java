package espm.qsoftaigovernance.governanca;

import espm.qsoftaigovernance.governanca.domain.RegistroConsumoIa;
import espm.qsoftaigovernance.governanca.domain.RegistroConsumoIaId;
import espm.qsoftaigovernance.governanca.domain.StatusConsumoIa;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegistroConsumoIaResidualBranchTests {

    @Test
    void rejeitaIdentificadorDataAnoEStatusAusentesOuForaDoContrato() {
        assertThatThrownBy(() -> registro(null, data(), "colaborador", 1, 1L, 1L, StatusConsumoIa.SUCESSO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), null, "colaborador", 1, 1L, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), LocalDateTime.of(0, 1, 1, 0, 0),
                "colaborador", 1, 1L, 1L, StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), LocalDateTime.of(10000, 1, 1, 0, 0),
                "colaborador", 1, 1L, 1L, StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), "colaborador", 1, 1L, 1L, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejeitaCamposObrigatoriosEContadoresNulos() {
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), null, 1, 1L, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), " ", 1, 1L, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), "x".repeat(65), 1, 1L, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), "colaborador", null, 1L, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), "colaborador", 1, null, 1L,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> registro(new RegistroConsumoIaId("id"), data(), "colaborador", 1, 1L, null,
                StatusConsumoIa.SUCESSO)).isInstanceOf(IllegalArgumentException.class);
    }

    private static RegistroConsumoIa registro(
            RegistroConsumoIaId id, LocalDateTime ocorridoEm, String colaborador,
            Integer requisicoes, Long entrada, Long saida, StatusConsumoIa status
    ) {
        return new RegistroConsumoIa(
                id, ocorridoEm, colaborador, "empresa", "departamento", "ferramenta", "modelo",
                "aplicacao", requisicoes, entrada, saida, BigDecimal.ZERO, status, null, null
        );
    }

    private static LocalDateTime data() {
        return LocalDateTime.of(2026, 10, 12, 12, 0);
    }
}
